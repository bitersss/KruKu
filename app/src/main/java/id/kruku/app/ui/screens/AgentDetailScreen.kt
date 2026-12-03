package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.ui.components.AgentAvatar
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import kotlinx.coroutines.launch

/**
 * Profil Agen (v0.6.1): everything the registry holds about one agent —
 * identity header (big avatar, role ring, status), registry info,
 * lifetime statistics, and the one destructive action that belongs
 * here: revoking the agent's token. Labels and values only (§9).
 */
@Composable
fun AgentDetailScreen(
    agentRepository: AgentRepository,
    agentId: String,
    onBack: () -> Unit
) {
    val agents by agentRepository.observeAgents()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val agent = agents.firstOrNull { it.id == agentId }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var confirmRevoke by remember { mutableStateOf(false) }

    if (agent == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Agen tidak ditemukan", style = MaterialTheme.typography.titleMedium)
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
            KruKuCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                ) {
                    AgentAvatar(agent, size = 88.dp)
                    Text(agent.name, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                        StatusChip(agent.role.label, agent.role.color)
                        StatusChip(agent.status.label, agent.status.color)
                    }
                    Text(
                        agent.id,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SectionTitle("Info")
            KruKuCard {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                    InfoRow("Peran", agent.role.label)
                    InfoRow("Tim", agent.team)
                    InfoRow("Versi skill", agent.skillVersion)
                    InfoRow("Patroli terakhir", agent.lastPatrolLabel)
                    InfoRow("Terdaftar", agent.memberSinceLabel)
                }
            }

            SectionTitle("Statistik")
            KruKuCard {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                    InfoRow("Segmen selesai", "${agent.segmentsDone}")
                    InfoRow("Segmen gagal", "${agent.segmentsFailed}")
                    InfoRow(
                        "Skor QC",
                        if (agent.qcScore < 0) "—" else "${agent.qcScore}"
                    )
                    InfoRow("Rata-rata render", agent.avgRenderLabel)
                }
            }

            SectionTitle("Token")
            OutlinedButton(
                onClick = { confirmRevoke = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Cabut Token") }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (confirmRevoke) {
        AlertDialog(
            onDismissRequest = { confirmRevoke = false },
            title = { Text("Cabut token ${agent.id}?") },
            text = { Text("Agen ini tidak bisa patroli lagi sampai didaftarkan ulang.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRevoke = false
                    scope.launch {
                        if (agentRepository.revokeToken(agent.id)) {
                            onBack()
                        } else {
                            snackbar.showSnackbar("Gagal — periksa koneksi backend")
                        }
                    }
                }) { Text("Cabut") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRevoke = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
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
