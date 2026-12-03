package id.kruku.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import id.kruku.app.data.repository.SettingsRepository
import id.kruku.app.data.worker.ConnectionStore
import id.kruku.app.data.worker.KruKuApi
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.ThemeMode
import kotlinx.coroutines.launch

/**
 * Pengaturan (BLUEPRINT §9, §10): theme choice (default Ikuti Sistem),
 * biometric-on-open toggle, auto-lock interval. Labels and controls only.
 */
@Composable
fun SettingsScreen(settings: SettingsRepository, connection: ConnectionStore, api: KruKuApi) {
    val themeMode by settings.observeThemeMode().collectAsState()
    val biometric by settings.observeBiometricEnabled().collectAsState()
    val autoLock by settings.observeAutoLockMinutes().collectAsState()
    val storedKey by connection.keyFlow.collectAsState()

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
        SectionTitle("Tampilan")
        KruKuCard {
            Column {
                ThemeRow("Ikuti Sistem", themeMode == ThemeMode.FOLLOW_SYSTEM) {
                    settings.setThemeMode(ThemeMode.FOLLOW_SYSTEM)
                }
                ThemeRow("Terang", themeMode == ThemeMode.LIGHT) {
                    settings.setThemeMode(ThemeMode.LIGHT)
                }
                ThemeRow("Gelap", themeMode == ThemeMode.DARK) {
                    settings.setThemeMode(ThemeMode.DARK)
                }
            }
        }

        SectionTitle("Keamanan")
        KruKuCard {
            Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kunci biometrik saat buka aplikasi", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = biometric,
                        onCheckedChange = { settings.setBiometricEnabled(it) }
                    )
                }
                if (biometric) {
                    Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
                        Text("Kunci otomatis", style = MaterialTheme.typography.bodyLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                        ) {
                            listOf(1, 5, 15).forEach { minutes ->
                                FilterChip(
                                    selected = autoLock == minutes,
                                    onClick = { settings.setAutoLockMinutes(minutes) },
                                    modifier = Modifier.weight(1f),
                                    label = {
                                        Text(
                                            "$minutes mnt",
                                            maxLines = 1,
                                            softWrap = false,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        SectionTitle("Koneksi Backend")
        KruKuCard {
            Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Status", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (storedKey.isNullOrBlank()) "Belum terhubung" else "Kunci tersimpan",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (storedKey.isNullOrBlank()) {
                    var keyInput by remember { mutableStateOf("") }
                    var testing by remember { mutableStateOf(false) }
                    var testResult by remember { mutableStateOf<String?>(null) }
                    val scope = rememberCoroutineScope()
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it; testResult = null },
                        label = { Text("Kunci Pemilik") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            testing = true
                            connection.saveKey(keyInput)
                            scope.launch {
                                val ok = api.testConnection()
                                testResult = if (ok) "Terhubung ke backend KruKu"
                                else "Gagal — kunci salah atau backend tak terjangkau"
                                testing = false
                            }
                        },
                        enabled = keyInput.isNotBlank() && !testing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (testing) "Menghubungi…" else "Simpan & Uji Koneksi")
                    }
                    testResult?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    OutlinedButton(
                        onClick = { connection.clearKey() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Putuskan Koneksi")
                    }
                }
            }
        }

        SectionTitle("Aplikasi")
        KruKuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Versi", style = MaterialTheme.typography.bodyLarge)
                val context = androidx.compose.ui.platform.LocalContext.current
                val versionName = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull() ?: "—"
                }
                Text(
                    versionName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ThemeRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(vertical = KruKuDimens.space8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
