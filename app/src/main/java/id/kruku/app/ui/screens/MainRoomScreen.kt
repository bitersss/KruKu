package id.kruku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.kruku.app.data.model.Project
import id.kruku.app.data.model.ReportKind
import id.kruku.app.data.model.Segment
import id.kruku.app.data.model.SegmentStatus
import id.kruku.app.data.model.Stage
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.KruKuProgress
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import kotlinx.coroutines.launch

/**
 * Dedicated project page (BLUEPRINT §9): pinned header (project title +
 * stage stepper + segment summary), DYNAMIC segment map (generated from the
 * project's segment count — never hardcoded), filterable report cards, raw
 * log hidden behind "Detail aktivitas", pinned command box.
 */
@Composable
fun ProjectDetailScreen(
    projectId: String,
    projectRepository: ProjectRepository,
    onOpenSegment: (projectId: String, index: Int) -> Unit,
    onOpenScript: (projectId: String) -> Unit
) {
    val projects by projectRepository.observeProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val project = projects.firstOrNull { it.id == projectId }
    // Reports belong to the CURRENT project (v0.4.2 — this once hardcoded a
    // sample project id, so the live report list was always empty).
    val reports by projectRepository.observeReports(project?.id ?: "")
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val messages by projectRepository.observeMessages(project?.id ?: "")
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by remember { mutableStateOf(ReportKind.ALL) }
    var showRawLog by remember { mutableStateOf(false) }
    var command by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }

    // imePadding: the pinned command box must ride above the keyboard
    // (adjustResize alone does not move Compose content on edge-to-edge).
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
        if (project == null) {
            // Weighted, so the command box stays pinned to the bottom even
            // while there is no project (v0.4.2 — it used to float at top).
            Box(Modifier.weight(1f).padding(KruKuDimens.screenMargin)) {
                Text("Proyek tidak ditemukan", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            // Pinned header: identity + stage + summary never scroll away.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = KruKuDimens.screenMargin,
                        vertical = KruKuDimens.space8
                    ),
                verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
            ) {
                Text(
                    project.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StageStepper(current = project.stage)
                SegmentSummaryRow(project)
                if (project.stage.ordinal >= Stage.SCRIPT.ordinal) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { onOpenScript(project.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Lihat Naskah") }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = KruKuDimens.screenMargin),
                contentPadding = PaddingValues(bottom = KruKuDimens.space16),
                verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
            ) {
                item { SectionTitle("Peta Segmen") }
                segmentMapItems(project) { index -> onOpenSegment(project.id, index) }

                item { SectionTitle("Laporan Kru") }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(selected = filter == ReportKind.ALL, onClick = { filter = ReportKind.ALL }, label = { Text("Semua") })
                        FilterChip(selected = filter == ReportKind.IMPORTANT, onClick = { filter = ReportKind.IMPORTANT }, label = { Text("Penting") })
                        FilterChip(selected = filter == ReportKind.FAILED, onClick = { filter = ReportKind.FAILED }, label = { Text("Gagal") })
                        FilterChip(selected = filter == ReportKind.APPROVAL, onClick = { filter = ReportKind.APPROVAL }, label = { Text("Persetujuan") })
                    }
                }
                val visibleReports =
                    reports.filter { filter == ReportKind.ALL || it.kind == filter || it.kind == ReportKind.ALL }
                if (visibleReports.isEmpty()) {
                    item {
                        Text(
                            "Belum ada laporan",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(
                    visibleReports,
                    key = { it.id }
                ) { report ->
                    KruKuCard {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    report.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${report.agentId} · ${report.time}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusChip(report.role.label, report.role.color)
                        }
                    }
                }
                item {
                    TextButton(onClick = { showRawLog = !showRawLog }) {
                        Text(if (showRawLog) "Sembunyikan detail aktivitas" else "Detail aktivitas")
                    }
                    if (showRawLog) {
                        // Activity detail: the same audit-derived reports,
                        // unfiltered, one line each (real data, v0.4.2).
                        Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space4)) {
                            reports.take(20).forEach { report ->
                                Text(
                                    "${report.time} ${report.agentId} · ${report.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item { SectionTitle("Pesan Agen") }
                if (messages.isEmpty()) {
                    item {
                        Text(
                            "Belum ada pesan",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(messages.take(20), key = { it.id }) { msg ->
                    KruKuCard {
                        Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space4)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${msg.fromId} → ${msg.toId}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                StatusChip(msg.kind.label, msg.kind.color)
                            }
                            Text(msg.body, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                msg.time,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Pinned command box to the main agent.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KruKuDimens.screenMargin, vertical = KruKuDimens.space8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
        ) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                placeholder = { Text("Perintah ke agen utama") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val text = command
                    if (project != null && text.isNotBlank()) {
                        scope.launch {
                            if (projectRepository.sendCommand(project.id, text)) {
                                command = ""
                            } else {
                                snackbar.showSnackbar("Gagal terkirim — periksa koneksi backend")
                            }
                        }
                    }
                },
                colors = IconButtonDefaults.filledIconButtonColors()
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Kirim")
            }
        }
    }
        androidx.compose.material3.SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).imePadding()
        )
    }
}

@Composable
private fun StageStepper(current: Stage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Stage.entries.forEach { stage ->
            val done = stage.ordinal < current.ordinal
            val active = stage == current
            val bg = when {
                done -> SegmentStatus.QC_PASS.color
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val fg = if (done || active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .padding(horizontal = KruKuDimens.space12, vertical = KruKuDimens.space8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space4)
            ) {
                if (done) Icon(Icons.Outlined.Check, contentDescription = null, tint = fg)
                Text(stage.label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun SegmentSummaryRow(project: Project) {
    val counts = SegmentStatus.entries.map { st ->
        st to project.segments.count { it.status == st }
    }.filter { it.second > 0 }
    Row(
        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        counts.forEach { (status, count) ->
            StatusChip("$count ${status.label}", status.color)
        }
    }
}

/**
 * Emits the segment map into the parent LazyColumn.
 * Counts ≤ 120: one grid. Larger counts: grouped per minute with
 * collapsible headers, so a 1-hour project stays readable (§9).
 */
private fun androidx.compose.foundation.lazy.LazyListScope.segmentMapItems(
    project: Project,
    onOpenSegment: (index: Int) -> Unit
) {
    val perRow = 10
    if (project.segmentCount <= 120) {
        items(project.segments.chunked(perRow), key = { row -> row.first().index }) { rowSegments ->
            SegmentTileRow(rowSegments, perRow, onOpenSegment)
        }
    } else {
        val perMinute = 60 / project.segmentSec
        val groups = project.segments.chunked(perMinute)
        groups.forEachIndexed { minute, group ->
            item {
                Text(
                    "Menit ${minute + 1} · ${group.count { it.status == SegmentStatus.QC_PASS }}/${group.size} lulus",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = KruKuDimens.space8)
                )
            }
            items(group.chunked(perRow)) { rowSegments ->
                SegmentTileRow(rowSegments, perRow, onOpenSegment)
            }
        }
    }
}

@Composable
private fun SegmentTileRow(
    rowSegments: List<Segment>,
    perRow: Int,
    onOpenSegment: (index: Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.segmentTileSpacing)
    ) {
        rowSegments.forEach { segment ->
            val isWaiting = segment.status == SegmentStatus.WAITING
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(KruKuDimens.segmentTileRadius))
                    .background(
                        if (isWaiting) MaterialTheme.colorScheme.surfaceContainerHigh
                        else segment.status.color.copy(alpha = 0.9f)
                    )
                    .clickable { onOpenSegment(segment.index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${segment.index}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isWaiting) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                    textAlign = TextAlign.Center
                )
            }
        }
        // Keep the grid rectangular on a short final row.
        repeat(perRow - rowSegments.size) {
            Box(Modifier.weight(1f).aspectRatio(1f))
        }
    }
}
