package id.kruku.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import id.kruku.app.data.repository.SharedPrefsSettingsRepository
import id.kruku.app.data.sample.FakeAgentRepository
import id.kruku.app.data.sample.FakeApprovalRepository
import id.kruku.app.data.sample.FakeProjectRepository
import id.kruku.app.security.AppLockManager
import id.kruku.app.ui.KruKuApp
import id.kruku.app.ui.theme.KruKuTheme
import java.io.File

/**
 * Single activity. Extends FragmentActivity because BiometricPrompt needs it.
 * All data comes through repository interfaces — fakes today, the Cloudflare
 * Worker implementation later, with zero screen changes.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Crash capture: keep the last crash's stack trace so a sideloaded
        // test build can show WHAT failed instead of dying silently.
        val crashFile = File(filesDir, "last_crash.txt")
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile.writeText(error.stackTraceToString()) }
            previousHandler?.uncaughtException(thread, error)
        }
        if (crashFile.exists()) {
            val trace = runCatching { crashFile.readText() }.getOrDefault("(laporan kosong)")
            setContent {
                MaterialTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("KruKu mogok saat dibuka", style = MaterialTheme.typography.titleLarge)
                            Text("Laporan terakhir tersimpan. Foto layar ini lalu kirim ke pengembang.")
                            Button(onClick = { crashFile.delete(); recreate() }) {
                                Text("Hapus laporan & coba lagi")
                            }
                            Text(trace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            return
        }

        val settings = SharedPrefsSettingsRepository(applicationContext)
        val projects = FakeProjectRepository()       // SAMPLE data — see SampleData.kt
        val agents = FakeAgentRepository()           // SAMPLE data
        val approvals = FakeApprovalRepository()     // SAMPLE data

        setContent {
            val themeMode by settings.observeThemeMode().collectAsState()
            val lockManager = remember {
                AppLockManager(
                    biometricEnabled = { settings.observeBiometricEnabled().value },
                    autoLockMinutes = { settings.observeAutoLockMinutes().value }
                )
            }
            KruKuTheme(mode = themeMode) {
                KruKuApp(
                    activity = this@MainActivity,
                    lockManager = lockManager,
                    settings = settings,
                    projectRepository = projects,
                    agentRepository = agents,
                    approvalRepository = approvals
                )
            }
        }
    }
}
