package id.kruku.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.repository.SkillRepository
import id.kruku.app.ui.components.AgentAvatar
import id.kruku.app.ui.components.AvatarImageStore
import id.kruku.app.ui.components.AvatarPresetArt
import id.kruku.app.ui.components.AvatarPresets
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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgentDetailScreen(
    agentRepository: AgentRepository,
    skillRepository: SkillRepository,
    agentId: String,
    onBack: () -> Unit
) {
    val agents by agentRepository.observeAgents()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val agent = agents.firstOrNull { it.id == agentId }
    val skills by skillRepository.observeSkills()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var confirmRevoke by remember { mutableStateOf(false) }
    var showAvatarPicker by remember { mutableStateOf(false) }
    var showSkillPicker by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val target = agent ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            when {
                bytes == null ->
                    snackbar.showSnackbar("Gagal membaca foto")
                bytes.size > 2_000_000 ->
                    snackbar.showSnackbar("Foto terlalu besar — maksimal 2 MB")
                agentRepository.uploadAvatar(
                    target.id, bytes,
                    context.contentResolver.getType(uri) ?: "image/jpeg"
                ) -> {
                    AvatarImageStore.invalidate(target.id)
                    snackbar.showSnackbar("Avatar diperbarui")
                }
                else -> snackbar.showSnackbar("Gagal — periksa koneksi backend")
            }
        }
    }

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
                    Box {
                        AgentAvatar(agent, size = 88.dp, showStatusDot = false)
                        // Camera badge attached to the avatar circle
                        // (owner design 2026-12-05): opens the same
                        // avatar picker the old full-width button did.
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                .clickable { showAvatarPicker = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.PhotoCamera,
                                contentDescription = "Ganti Avatar",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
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
                    if (agent.team != "Tanpa Tim") InfoRow("Tim", agent.team)
                    InfoRow("Versi skill", agent.skillVersion)
                    InfoRow("Aktivitas terakhir", agent.lastPatrolLabel)
                    InfoRow("Terdaftar", agent.memberSinceLabel)
                    TextButton(
                        onClick = { showSkillPicker = true },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("Ubah Versi Skill") }
                }
            }

            SectionTitle("Statistik")
            KruKuCard {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                    InfoRow(
                        "Reputasi",
                        if (agent.reputation < 0) "—" else "${agent.reputation}"
                    )
                    InfoRow("Tugas selesai", "${agent.tasksDone}")
                    InfoRow("Tugas gagal", "${agent.tasksFailed}")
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

    if (showAvatarPicker) {
        ModalBottomSheet(
            onDismissRequest = { showAvatarPicker = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = KruKuDimens.screenMargin,
                        vertical = KruKuDimens.space16
                    ),
                verticalArrangement = Arrangement.spacedBy(KruKuDimens.space16)
            ) {
                Text("Ganti Avatar", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space12),
                    verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)
                ) {
                    // Auto (initials) first — the built-in default.
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            showAvatarPicker = false
                            scope.launch {
                                if (agentRepository.updateAgent(
                                        agent.id,
                                        mapOf("avatar_kind" to "auto", "avatar_ref" to "")
                                    )
                                ) snackbar.showSnackbar("Avatar diperbarui")
                                else snackbar.showSnackbar("Gagal — periksa koneksi backend")
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(2.dp, agent.role.color, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(agent.id.take(2), style = MaterialTheme.typography.labelLarge) }
                        Text("Otomatis", style = MaterialTheme.typography.labelMedium)
                    }
                    AvatarPresets.forEach { (presetId, label) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                showAvatarPicker = false
                                scope.launch {
                                    if (agentRepository.updateAgent(
                                            agent.id,
                                            mapOf(
                                                "avatar_kind" to "preset",
                                                "avatar_ref" to presetId
                                            )
                                        )
                                    ) snackbar.showSnackbar("Avatar diperbarui")
                                    else snackbar.showSnackbar("Gagal — periksa koneksi backend")
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(2.dp, agent.role.color, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                AvatarPresetArt(presetId, agent.role.color, Modifier.size(44.dp))
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        showAvatarPicker = false
                        photoPicker.launch("image/*")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Unggah Foto") }
            }
        }
    }

    if (showSkillPicker) {
        val roleSkills = skills.filter { it.roleCode == agent.role.prefix }
        AlertDialog(
            onDismissRequest = { showSkillPicker = false },
            title = { Text("Versi Skill — ${agent.id}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                    if (roleSkills.isEmpty()) {
                        Text("Belum ada skill untuk peran ini")
                    }
                    roleSkills.forEach { skill ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSkillPicker = false
                                    scope.launch {
                                        if (agentRepository.updateAgent(
                                                agent.id,
                                                mapOf("skill_version" to skill.version)
                                            )
                                        ) snackbar.showSnackbar("Versi skill diperbarui")
                                        else snackbar.showSnackbar("Gagal — periksa koneksi backend")
                                    }
                                }
                                .padding(vertical = KruKuDimens.space8)
                        ) {
                            Text(
                                "${skill.name} · ${skill.version}",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            if (skill.notes.isNotBlank()) {
                                Text(
                                    skill.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSkillPicker = false }) { Text("Tutup") }
            }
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
