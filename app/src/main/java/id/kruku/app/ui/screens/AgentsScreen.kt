package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.ui.components.AgentAvatar
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens

/**
 * Agen (BLUEPRINT §9; owner redesign 2026-12-05): a horizontal row of
 * role FILTER chips (Semua + one per role present) instead of divided
 * group sections — the owner's call, modelled on a chip-filter list he
 * showed. One compact row per agent — avatar (role ring + status dot),
 * NAME first then the code (RND-001), role badge, status + broad
 * reputation. Tambah Agen / Kelola Skill sit at the top, under search.
 * No explanatory text.
 */
@Composable
fun AgentsScreen(
    agentRepository: AgentRepository,
    onAddAgent: () -> Unit = {},
    onAgentClick: (String) -> Unit = {},
    onOpenSkills: () -> Unit = {}
) {
    val agents by agentRepository.observeAgents().collectAsStateWithLifecycle(initialValue = emptyList())
    var query by remember { mutableStateOf("") }
    // null = "Semua" (no role filter).
    var selectedRole by remember { mutableStateOf<id.kruku.app.data.model.Role?>(null) }

    // Chips only for roles that actually have agents, in pipeline order.
    val presentRoles = agents.map { it.role }.distinct().sortedBy { it.ordinal }
    val filtered = agents.filter {
        (selectedRole == null || it.role == selectedRole) &&
            (query.isBlank() || it.id.contains(query, ignoreCase = true) ||
                it.name.contains(query, ignoreCase = true) ||
                it.role.label.contains(query, ignoreCase = true))
    }.sortedWith(compareBy({ it.role.ordinal }, { it.name }))

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = KruKuDimens.screenMargin),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = KruKuDimens.space16),
        verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Cari agen") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                Button(
                    onClick = onAddAgent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Text("Tambah Agen")
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenSkills,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Kelola Skill") }
            }
        }
        item {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
            ) {
                item {
                    androidx.compose.material3.FilterChip(
                        selected = selectedRole == null,
                        onClick = { selectedRole = null },
                        label = { Text("Semua") }
                    )
                }
                items(presentRoles, key = { it.name }) { role ->
                    androidx.compose.material3.FilterChip(
                        selected = selectedRole == role,
                        onClick = { selectedRole = role },
                        label = { Text(role.label) }
                    )
                }
            }
        }
        items(filtered, key = { it.id }) { agent ->
                KruKuCard(onClick = { onAgentClick(agent.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
                    ) {
                        AgentAvatar(agent)
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                            ) {
                                Text(
                                    agent.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    agent.id,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StatusChip(agent.role.label, agent.role.color)
                            }
                            Text(
                                "${agent.status.label} · Reputasi ${if (agent.reputation < 0) "—" else agent.reputation}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            // No live load metric exists yet; an empty 0%
                            // track under every agent reads as broken, so
                            // the meter only appears once there is load.
                            if (agent.loadPercent > 0) {
                                id.kruku.app.ui.components.KruKuProgress(
                                    agent.loadPercent / 100f,
                                    modifier = Modifier.padding(top = KruKuDimens.space4)
                                )
                            }
                        }
                    }
                }
        }
    }
}
