package id.kruku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.kruku.app.data.model.SegmentStatus
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.ui.components.InfoSheetData
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.KruKuInfoSheet
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.components.segmentInfoSheet
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.StatusWaiting
import id.kruku.app.ui.theme.StatusWorking
import id.kruku.app.ui.theme.StatusWorkingAlt
import kotlinx.coroutines.launch

/**
 * Detail Segmen (BLUEPRINT §9): preview, status timeline, renderer, actions.
 * The QC note itself is NOT printed here — it lives in the info bottom
 * sheet behind the status, per the tooltip rule (§9).
 */
@Composable
fun SegmentDetailScreen(
    projectRepository: ProjectRepository,
    projectId: String,
    segmentIndex: Int,
    onOpenScript: (projectId: String, segmentIndex: Int) -> Unit
) {
    val projects by projectRepository.observeProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val project = projects.firstOrNull { it.id == projectId } ?: projects.firstOrNull()
    val segment = project?.segments?.firstOrNull { it.index == segmentIndex }
    var sheet by remember { mutableStateOf<InfoSheetData?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    var streamUrl by remember(projectId, segmentIndex) { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(projectId, segmentIndex) {
        streamUrl = projectRepository.segmentStreamUrl(projectId, segmentIndex)
    }

    if (project == null || segment == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Segmen tidak ditemukan", style = MaterialTheme.typography.titleMedium)
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = KruKuDimens.screenMargin,
                vertical = KruKuDimens.space16
            ),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        // Preview player: streams the rendered segment file when one
        // exists (signed URL from the backend); placeholder otherwise.
        if (streamUrl != null) {
            id.kruku.app.ui.components.VideoPlayer(streamUrl!!)
        } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Pratinjau",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text("Pratinjau", style = MaterialTheme.typography.labelLarge)
            }
        }
        }

        KruKuCard {
            Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Segmen ${segment.index}", style = MaterialTheme.typography.titleMedium)
                    StatusChip(segment.status.label, segment.status.color)
                }
                DetailRow("Timecode", segment.timecode)
                DetailRow("Durasi", "${segment.durationSec} detik")
                DetailRow("Perender", segment.rendererId ?: "—")
                if (segment.qcNote != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Catatan QC", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { sheet = segmentInfoSheet(segment) }) { Text("Lihat") }
                    }
                }
            }
        }

        SectionTitle("Riwayat Status")
        KruKuCard {
            Column {
                TimelineRow("Menunggu", reached = true, color = StatusWaiting, showLine = true)
                TimelineRow(
                    "Dirender",
                    reached = segment.status != SegmentStatus.WAITING,
                    color = StatusWorking,
                    showLine = true
                )
                TimelineRow(
                    "Diperiksa QC",
                    reached = segment.status in setOf(
                        SegmentStatus.QC_CHECK, SegmentStatus.QC_PASS,
                        SegmentStatus.QC_REJECTED
                    ),
                    color = StatusWorkingAlt,
                    showLine = true
                )
                TimelineRow(segment.status.label, reached = true, color = segment.status.color)
            }
        }

        // Actions (§9): Render Ulang / Alihkan / Terima Paksa — one uniform
        // row: identical height, one-line labels (v0.3.1 buttons wrapped to
        // two lines and ended up different heights).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        if (!projectRepository.requestSegmentRerender(project.id, segment.index)) {
                            snackbar.showSnackbar("Gagal — periksa koneksi backend")
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) { ActionLabel("Render Ulang") }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        if (!projectRepository.requestSegmentReassign(project.id, segment.index)) {
                            snackbar.showSnackbar("Gagal — periksa koneksi backend")
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) { ActionLabel("Alihkan") }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        if (!projectRepository.acceptSegmentAnyway(project.id, segment.index)) {
                            snackbar.showSnackbar("Gagal — periksa koneksi backend")
                        }
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) { ActionLabel("Terima Paksa") }
        }

        OutlinedButton(
            onClick = { onOpenScript(project.id, segment.index) },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Buka di Naskah") }
    }
        androidx.compose.material3.SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    sheet?.let { data ->
        KruKuInfoSheet(
            data = data,
            onDismiss = { sheet = null },
            onAction = {
                sheet = null
                scope.launch {
                    if (!projectRepository.requestSegmentRerender(project.id, segment.index)) {
                        snackbar.showSnackbar("Gagal — periksa koneksi backend")
                    }
                }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
    }
}

@Composable
private fun ActionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        softWrap = false,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
private fun TimelineRow(
    label: String,
    reached: Boolean,
    color: androidx.compose.ui.graphics.Color,
    showLine: Boolean = false
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(KruKuDimens.space12)
                    .clip(CircleShape)
                    .background(
                        if (reached) color
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    )
            )
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (reached) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = KruKuDimens.space12)
            )
        }
        if (showLine) {
            Box(
                Modifier
                    .padding(start = 5.dp)
                    .size(width = 2.dp, height = 14.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}
