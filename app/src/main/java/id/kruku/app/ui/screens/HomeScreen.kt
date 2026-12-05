package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import id.kruku.app.ui.theme.StatusWaiting

/**
 * Beranda — pantauan saja (owner redesign 2026-12-05): system status,
 * the New Project action right under it, then running projects'
 * progress. Decisions live on the approvals page (bell); problems
 * live on each project's card in Ruang — nothing is duplicated here.
 * Labels/status/actions only — no explanatory paragraphs (§9).
 */
@Composable
fun HomeScreen(
    projectRepository: ProjectRepository,
    onOpenProject: (projectId: String) -> Unit,
    onNewProject: () -> Unit
) {
    val projects by projectRepository.observeProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val status by projectRepository.observeSystemStatus().collectAsStateWithLifecycle(initialValue = null)
    val usage by projectRepository.observeUsage().collectAsStateWithLifecycle(initialValue = null)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KruKuDimens.screenMargin),
        contentPadding = PaddingValues(vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        // 1) System status.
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
                            QuotaRow("R2", u.r2Percent)
                        } else {
                            QuotaRow("Workers", s.workersQuotaPercent)
                            QuotaRow("R2", s.r2QuotaPercent)
                        }
                    }
                }
            }
        }

        // 2) New project action — right under the system card
        // (owner redesign 2026-12-05; it used to sit at the very
        // bottom, below the project list).
        item {
            Button(
                onClick = onNewProject,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Text("Proyek Baru")
            }
        }

        // 3) Active projects.
        item { SectionTitle("Proyek Berjalan") }
        items(projects, key = { it.id }) { project ->
            KruKuCard(onClick = { onOpenProject(project.id) }) {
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
