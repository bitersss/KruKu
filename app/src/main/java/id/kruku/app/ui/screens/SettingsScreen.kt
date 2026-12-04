package id.kruku.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging
import id.kruku.app.ui.components.InfoTooltipIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
 * Pengaturan (BLUEPRINT §9, §10): dark-theme switch (Ikuti Sistem stays
 * the stored default and is not shown — the switch simply reflects the
 * effective theme until the owner flips it), biometric-on-open toggle,
 * auto-lock interval. Labels and controls only.
 */
@Composable
fun SettingsScreen(settings: SettingsRepository, connection: ConnectionStore, api: KruKuApi) {
    val themeMode by settings.observeThemeMode().collectAsStateWithLifecycle()
    val biometric by settings.observeBiometricEnabled().collectAsStateWithLifecycle()
    val autoLock by settings.observeAutoLockMinutes().collectAsStateWithLifecycle()
    val storedKey by connection.keyFlow.collectAsStateWithLifecycle()
    val pushEnabled by settings.observePushEnabled().collectAsStateWithLifecycle()
    val pushContext = LocalContext.current
    val pushScope = rememberCoroutineScope()

    fun enablePush() {
        settings.setPushEnabled(true)
        pushScope.launch {
            val token = withContext(Dispatchers.IO) {
                runCatching { Tasks.await(FirebaseMessaging.getInstance().token) }.getOrNull()
            }
            if (!token.isNullOrBlank()) {
                api.post("/owner/push/register", JSONObject().put("token", token))
            }
        }
    }

    fun disablePush() {
        settings.setPushEnabled(false)
        pushScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { FirebaseMessaging.getInstance().deleteToken() }
            }
            api.post("/owner/push/register", JSONObject().put("token", ""))
        }
    }
    val pushPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) enablePush() }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.FOLLOW_SYSTEM -> systemDark
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tema gelap", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = darkTheme,
                    onCheckedChange = { dark ->
                        settings.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
                    },
                    thumbContent = {
                        Icon(
                            imageVector = if (darkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                )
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

        SectionTitle("Notifikasi")
        KruKuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Notifikasi push", style = MaterialTheme.typography.bodyLarge)
                    InfoTooltipIcon("Pemberitahuan persetujuan menunggu dan proyek selesai, juga saat aplikasi tertutup.")
                }
                Switch(
                    checked = pushEnabled,
                    onCheckedChange = { on ->
                        if (on) {
                            val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(
                                    pushContext, Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            if (needsPermission) {
                                pushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                enablePush()
                            }
                        } else {
                            disablePush()
                        }
                    }
                )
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
                            // Test the CANDIDATE key first and save only
                            // on success (audit fix: a wrong key used to
                            // be saved immediately, and its error message
                            // sat in a UI branch that had already flipped
                            // away, so it was never seen).
                            testing = true
                            scope.launch {
                                val ok = api.testConnection(keyInput.trim())
                                if (ok) {
                                    connection.saveKey(keyInput)
                                } else {
                                    testResult = "Gagal — kunci salah atau backend tak terjangkau"
                                }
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
