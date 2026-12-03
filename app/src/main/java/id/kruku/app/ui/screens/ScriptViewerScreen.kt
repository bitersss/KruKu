package id.kruku.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kruku.app.data.model.ScriptBlock
import id.kruku.app.data.model.ScriptDoc
import id.kruku.app.data.model.ScriptVersionMeta
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.StatusWaiting
import kotlinx.coroutines.launch

/**
 * Full script viewer (blueprint §A): document and per-segment modes,
 * version history with changed-segment highlighting against the current
 * version, in-script search, share/export as Markdown, per-block
 * revision requests, and two-way linking with the segment map (blocks
 * open Segment Detail; Segment Detail can deep-link back to a block).
 */
@Composable
fun ScriptViewerScreen(
    projectRepository: ProjectRepository,
    projectId: String,
    initialSegment: Int,
    onOpenSegment: (projectId: String, index: Int) -> Unit
) {
    val projects by projectRepository.observeProjects()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val project = projects.firstOrNull { it.id == projectId }
    val current by projectRepository.observeScript(projectId)
        .collectAsStateWithLifecycle(initialValue = null)

    var versions by remember { mutableStateOf<List<ScriptVersionMeta>>(emptyList()) }
    var selectedVersion by remember { mutableStateOf<Int?>(null) }
    var olderDoc by remember { mutableStateOf<ScriptDoc?>(null) }
    var perSegment by remember { mutableStateOf(initialSegment > 0) }
    var query by remember { mutableStateOf("") }
    var revisionFor by remember { mutableStateOf<ScriptBlock?>(null) }
    var revisionNote by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val listState = rememberLazyListState()

    LaunchedEffect(current?.version) {
        versions = projectRepository.fetchScriptVersions(projectId)
    }
    LaunchedEffect(selectedVersion, current?.version) {
        olderDoc = if (selectedVersion != null && selectedVersion != current?.version) {
            projectRepository.fetchScriptVersion(projectId, selectedVersion!!)
        } else {
            null
        }
    }

    val displayed: ScriptDoc? =
        if (selectedVersion == null || selectedVersion == current?.version) current else olderDoc

    val changedIdx: Set<Int> = remember(displayed, current) {
        val d = displayed
        val c = current
        if (d == null || c == null || d.version == c.version) {
            emptySet()
        } else {
            val cur = c.blocks.associateBy { it.index }
            d.blocks.filter { b ->
                val o = cur[b.index]
                o == null || o.narration != b.narration ||
                    o.visual != b.visual || o.onScreenText != b.onScreenText
            }.map { it.index }.toSet()
        }
    }

    val timecodes = remember(project) {
        project?.segments?.associate { it.index to it.timecode } ?: emptyMap()
    }

    val filteredBlocks = remember(displayed, query) {
        val blocks = displayed?.blocks ?: emptyList()
        if (query.isBlank()) {
            blocks
        } else {
            blocks.filter {
                it.narration.contains(query, ignoreCase = true) ||
                    it.visual.contains(query, ignoreCase = true) ||
                    it.onScreenText.contains(query, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(perSegment, displayed?.version) {
        if (perSegment && initialSegment > 0) {
            val pos = filteredBlocks.indexOfFirst { it.index == initialSegment }
            if (pos >= 0) listState.scrollToItem(pos)
        }
    }

    fun shareMarkdown() {
        val doc = displayed ?: return
        val sb = StringBuilder()
        sb.appendLine("# ${project?.title ?: "Naskah"} — v${doc.version}")
        doc.blocks.forEach { b ->
            sb.appendLine()
            sb.appendLine("## Segmen ${b.index} (${timecodes[b.index] ?: ""})")
            sb.appendLine("Narasi: ${b.narration}")
            if (b.visual.isNotBlank()) sb.appendLine("Visual: ${b.visual}")
            if (b.onScreenText.isNotBlank()) sb.appendLine("Teks layar: ${b.onScreenText}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan naskah"))
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KruKuDimens.screenMargin),
            verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
        ) {
            if (current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Belum ada naskah", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = KruKuDimens.space8),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                    ) {
                        versions.sortedByDescending { it.version }.forEach { meta ->
                            val isCurrent = meta.version == current?.version
                            FilterChip(
                                selected = (selectedVersion ?: current?.version) == meta.version,
                                onClick = {
                                    selectedVersion = if (isCurrent) null else meta.version
                                },
                                label = {
                                    Text(
                                        if (isCurrent) "v${meta.version} · Terkini"
                                        else "v${meta.version}"
                                    )
                                }
                            )
                        }
                    }
                    if (displayed?.locked == true) {
                        StatusChip("Terkunci", StatusWaiting)
                    }
                    IconButton(onClick = { shareMarkdown() }) {
                        Icon(Icons.Filled.Share, contentDescription = "Bagikan")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Cari di naskah") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                    FilterChip(
                        selected = !perSegment,
                        onClick = { perSegment = false },
                        label = { Text("Dokumen") }
                    )
                    FilterChip(
                        selected = perSegment,
                        onClick = { perSegment = true },
                        label = { Text("Per Segmen") }
                    )
                }

                when {
                    displayed == null -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }

                    !perSegment && query.isBlank() && displayed!!.content.isNotBlank() ->
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = KruKuDimens.space8)
                        ) {
                            item {
                                KruKuCard {
                                    Text(
                                        displayed!!.content,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                    filteredBlocks.isEmpty() ->
                        Text("Tidak ditemukan", style = MaterialTheme.typography.bodyMedium)

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = KruKuDimens.space8),
                        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
                    ) {
                        items(filteredBlocks, key = { it.index }) { block ->
                            ScriptBlockCard(
                                block = block,
                                timecode = timecodes[block.index],
                                changed = block.index in changedIdx,
                                marked = block.index == initialSegment,
                                onDetail = { onOpenSegment(projectId, block.index) },
                                onRevision = {
                                    revisionFor = block
                                    revisionNote = ""
                                }
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    revisionFor?.let { block ->
        AlertDialog(
            onDismissRequest = { revisionFor = null },
            title = { Text("Minta Revisi Segmen ${block.index}") },
            text = {
                OutlinedTextField(
                    value = revisionNote,
                    onValueChange = { revisionNote = it },
                    label = { Text("Catatan revisi") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    revisionFor = null
                    scope.launch {
                        val ok = projectRepository.requestScriptRevision(
                            projectId, block.index, revisionNote
                        )
                        snackbar.showSnackbar(
                            if (ok) "Permintaan revisi terkirim" else "Gagal mengirim permintaan"
                        )
                    }
                }) { Text("Kirim") }
            },
            dismissButton = {
                TextButton(onClick = { revisionFor = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun ScriptBlockCard(
    block: ScriptBlock,
    timecode: String?,
    changed: Boolean,
    marked: Boolean,
    onDetail: () -> Unit,
    onRevision: () -> Unit
) {
    KruKuCard {
        Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
            ) {
                Text(
                    "Segmen ${block.index}",
                    style = MaterialTheme.typography.titleSmall
                )
                if (timecode != null) {
                    Text(
                        timecode,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.weight(1f))
                if (changed) StatusChip("Berubah", StatusWaiting)
                if (marked) StatusChip("Ditandai", MaterialTheme.colorScheme.primary)
            }
            ScriptField("Narasi", block.narration)
            if (block.visual.isNotBlank()) ScriptField("Visual", block.visual)
            if (block.onScreenText.isNotBlank()) {
                ScriptField("Teks layar", block.onScreenText)
            }
            Row {
                TextButton(onClick = onDetail) { Text("Detail Segmen") }
                TextButton(onClick = onRevision) { Text("Minta Revisi") }
            }
        }
    }
}

@Composable
private fun ScriptField(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
