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
import id.kruku.app.data.worker.ConnectionStore
import id.kruku.app.data.worker.KruKuApi
import id.kruku.app.data.worker.RefreshBus
import id.kruku.app.data.worker.WorkerAgentRepository
import id.kruku.app.data.worker.WorkerApprovalRepository
import id.kruku.app.data.worker.WorkerChatRepository
import id.kruku.app.data.worker.WorkerProjectRepository
import id.kruku.app.data.worker.WorkerSkillRepository
import id.kruku.app.security.AppLockManager
import id.kruku.app.ui.KruKuApp
import id.kruku.app.ui.components.AvatarImageStore
import kotlinx.coroutines.launch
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

        // Crash capture lives in KruKuApplication (installed once per
        // process — installing it here too stacked a duplicate handler
        // layer on every activity creation; audit fix). Here we only
        // READ the recorded trace.
        val crashFile = File(filesDir, "last_crash.txt")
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
        // Live backend (v0.4.0): Worker-backed repositories. Until the owner
        // key is entered in Settings they emit empty states — no sample data.
        val connection = ConnectionStore(applicationContext)
        val api = KruKuApi(connection)
        val refreshBus = RefreshBus()
        val projects = WorkerProjectRepository(api, connection, refreshBus)
        val agents = WorkerAgentRepository(api, connection, refreshBus)
        val approvals = WorkerApprovalRepository(api, connection, refreshBus)
        val skills = WorkerSkillRepository(api, connection, refreshBus)
        val chats = WorkerChatRepository(api, connection, refreshBus)
        // Realtime chat (v0.6.13): the owner WebSocket bumps the refresh bus
        // the moment an agent replies, so Ruang no longer waits for the
        // 20 s polling beat. Polling stays as the fallback.
        id.kruku.app.data.worker.ChatSocket(connection, refreshBus).start()
        // Uploaded agent avatars load through the agent repository (v0.6.5).
        AvatarImageStore.fetcher = { agentId -> agents.fetchAvatarBytes(agentId) }
        // Push (FCM): refresh the device-token registration on open —
        // tokens rotate, and the backend must hold the current one.
        if (settings.observePushEnabled().value) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val token = runCatching {
                    com.google.android.gms.tasks.Tasks.await(
                        com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                    )
                }.getOrNull()
                if (!token.isNullOrBlank()) {
                    api.post(
                        "/owner/push/register",
                        org.json.JSONObject().put("token", token)
                    )
                }
            }
        }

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
                    connection = connection,
                    api = api,
                    projectRepository = projects,
                    agentRepository = agents,
                    approvalRepository = approvals,
                    skillRepository = skills,
                    chatRepository = chats
                )
            }
        }
    }
}
