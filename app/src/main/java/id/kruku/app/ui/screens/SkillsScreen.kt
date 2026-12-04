package id.kruku.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import id.kruku.app.data.model.Role
import id.kruku.app.data.model.Skill
import id.kruku.app.data.repository.SkillRepository
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * Manajemen Skill (v0.6.5, blueprint module C): the owner's catalog of
 * skills — one entry per (role, name) with its current version. Agents
 * are pointed at a version from their profile page. Labels, versions
 * and actions only (§9).
 */
@Composable
fun SkillsScreen(skillRepository: SkillRepository) {
    val skills by skillRepository.observeSkills()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Skill?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Skill?>(null) }

    val grouped = skills.groupBy { it.role }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KruKuDimens.screenMargin),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                vertical = KruKuDimens.space16
            ),
            verticalArrangement = Arrangement.spacedBy(KruKuDimens.cardSpacing)
        ) {
            if (skills.isEmpty()) {
                item {
                    Text(
                        "Belum ada skill",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            grouped.forEach { (role, roleSkills) ->
                item { SectionTitle(role.label) }
                items(roleSkills, key = { it.id }) { skill ->
                    KruKuCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(skill.name, style = MaterialTheme.typography.titleMedium)
                                if (skill.notes.isNotBlank()) {
                                    Text(
                                        skill.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusChip(skill.version, role.color)
                            IconButton(onClick = {
                                editing = skill
                                showForm = true
                            }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Ubah")
                            }
                            IconButton(onClick = { confirmDelete = skill }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Hapus",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        editing = null
                        showForm = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = KruKuDimens.space16)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Text("Tambah Skill")
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showForm) {
        SkillFormDialog(
            initial = editing,
            onDismiss = { showForm = false },
            onSave = { roleCode, name, version, notes ->
                showForm = false
                scope.launch {
                    if (skillRepository.saveSkill(roleCode, name, version, notes)) {
                        snackbar.showSnackbar("Skill disimpan")
                    } else {
                        snackbar.showSnackbar("Gagal — periksa koneksi backend")
                    }
                }
            }
        )
    }

    confirmDelete?.let { skill ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Hapus skill ${skill.name}?") },
            text = { Text("Agen yang memakai versi ${skill.version} tidak otomatis berubah.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch {
                        if (skillRepository.deleteSkill(skill.id)) {
                            snackbar.showSnackbar("Skill dihapus")
                        } else {
                            snackbar.showSnackbar("Gagal — periksa koneksi backend")
                        }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SkillFormDialog(
    initial: Skill?,
    onDismiss: () -> Unit,
    onSave: (roleCode: String, name: String, version: String, notes: String) -> Unit
) {
    val roles = Role.entries.filter { it != Role.UNKNOWN }
    var role by remember { mutableStateOf(initial?.role ?: Role.RENDERER) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var version by remember { mutableStateOf(initial?.version ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    // (role, name) is the catalog key: renaming or re-roling an existing
    // entry creates a new one server-side, so lock both while editing.
    val keyLocked = initial != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Skill" else "Ubah Skill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                ) {
                    roles.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            enabled = !keyLocked,
                            onClick = { role = r },
                            label = { Text(r.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama skill") },
                    enabled = !keyLocked,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = version,
                    onValueChange = { version = it },
                    label = { Text("Versi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && version.isNotBlank(),
                onClick = { onSave(role.prefix, name.trim(), version.trim(), notes.trim()) }
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
