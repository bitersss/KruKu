package id.kruku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.ui.components.InfoTooltipIcon
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.KruKuProgress
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatBlock
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.StatusDone
import id.kruku.app.ui.theme.StatusOwner
import id.kruku.app.ui.theme.StatusWaiting

/**
 * Beranda — Menara Kendali (BLUEPRINT §9). Answers in 3 seconds:
 * how far projects are, what is stuck, what needs the owner.
 * Labels/status/actions only — no explanatory paragraphs (§9 text discipline).
 */
@Composable
fun HomeScreen(
    projectRepository: ProjectRepository,
    onOpenProject: () -> Unit,
    onNewProject: () -> Unit,
    onOpenApprovals: () -> Unit
) {
    val projects by projectRepository.observeProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val status by projectRepository.observeSystemStatus().collectAsStateWithLifecycle(initialValue = null)
    val attention by projectRepository.observeAttention().collectAsStateWithLifecycle(initialValue = emptyList())
    val usage by projectRepository.observeUsage().collectAsStateWithLifecycle(initialValue = null)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KruKuDimens.screenMargin),
        contentPadding = PaddingValues(vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        // 1) Attention first — always on top, gone when empty.
        if (attention.isNotEmpty()) {
            item { SectionTitle("Butuh Perhatianmu") }
            items(attention, key = { it.id }) { item ->
                KruKuCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(StatusOwner.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.PriorityHigh,
                                contentDescription = null,
                                tint = StatusOwner,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            item.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenApprovals) { Text(item.actionLabel) }
                    }
                }
            }
        }

        // 2) System status.
        status?.let { s ->
            item { SectionTitle("Status Sistem") }
            item {
                KruKuCard {
                    Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatBlock("${s.agentsActive}/${s.agentsTotal}", "Agen aktif")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusChip(
                                    if (s.patrolActive) "Patroli aktif" else "Patroli tidur",
                                    if (s.patrolActive) StatusDone else StatusWaiting
                                )
                                InfoTooltipIcon("Patroli berjalan hanya selama ada proyek aktif.")
                            }
                        }
                        // Real usage measured by the backend (v0.6.5);
                        // the legacy rows remain only as a fallback for
                        // an older backend without /owner/usage.
                        val u = usage
                        if (u != null) {
                            QuotaRow("Workers", u.workerPercent)
                            QuotaRow("Tulis D1", u.d1WritesPercent)
                            QuotaRow("R2", u.r2Percent)
                        } else {
                            QuotaRow("Workers", s.workersQuotaPercent)
                            QuotaRow("R2", s.r2QuotaPercent)
                        }
                    }
                }
            }
        }

        // 3) Active projects.
        item { SectionTitle("Proyek Berjalan") }
        items(projects, key = { it.id }) { project ->
            KruKuCard(onClick = onOpenProject) {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            project.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(project.stage.label, MaterialTheme.colorScheme.primary)
                    }
                    KruKuProgress(project.progressPercent / 100f)
                    Text(
                        "${project.doneCount}/${project.segmentCount} segmen · ${project.progressPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4) New project action.
        item {
            Button(
                onClick = onNewProject,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Text("Proyek Baru")
            }
        }
    }
}

@Composable
private fun QuotaRow(label: String, percent: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
        KruKuProgress(percent / 100f, modifier = Modifier.weight(1f))
        Text(
            "$percent%",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(44.dp),
            textAlign = TextAlign.End
        )
    }
}
