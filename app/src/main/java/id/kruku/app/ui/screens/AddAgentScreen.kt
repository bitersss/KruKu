package id.kruku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import id.kruku.app.data.model.AgentStatus
import id.kruku.app.data.model.RegisteredAgent
import id.kruku.app.data.model.Role
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.worker.KRUKU_BACKEND_URL
import id.kruku.app.ui.components.KruKuCard
import id.kruku.app.ui.components.KruKuProgress
import id.kruku.app.ui.components.SectionTitle
import id.kruku.app.ui.components.StatusChip
import id.kruku.app.ui.theme.KruKuDimens
import id.kruku.app.ui.theme.StatusDone
import id.kruku.app.ui.theme.StatusWaiting
import kotlinx.coroutines.launch

/**
 * Wizard Tambah Agen (BLUEPRINT §5), 3 langkah:
 * 1) pilih peran -> backend menerbitkan ID + token (token hanya sekali),
 * 2) token + pesan patroli langkah 1 untuk ditempel pemilik di chat akun
 *    agen baru (pola onboarding yang terbukti: suara pemilik langsung,
 *    token ditegaskan sebagai kunci mesin terbatas yang bisa dicabut),
 * 3) menunggu patroli pertama agen (status berubah Tidur -> Aktif).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddAgentScreen(agentRepository: AgentRepository, onDone: () -> Unit) {
    val agents by agentRepository.observeAgents().collectAsStateWithLifecycle(initialValue = emptyList())
    // Wizard progress is rememberSaveable (audit fix): the step-2 token is
    // shown exactly once by the backend, so losing this state — rotation,
    // process death, an ill-timed auto-lock — would strand the new agent
    // in `pending` forever.
    var step by rememberSaveable { mutableIntStateOf(1) }
    var selectedRolePrefix by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedRole = Role.entries.firstOrNull { it.prefix == selectedRolePrefix }
    var regId by rememberSaveable { mutableStateOf<String?>(null) }
    var regRole by rememberSaveable { mutableStateOf<String?>(null) }
    var regToken by rememberSaveable { mutableStateOf<String?>(null) }
    val registered = if (regId != null && regToken != null) {
        RegisteredAgent(regId!!, regRole ?: "", regToken!!)
    } else null
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    // Copies go through the platform clipboard with the sensitive flag
    // (Android 13+ hides the content in clipboard previews) — the token
    // and the patrol message both carry the agent's secret (audit fix).
    fun copySensitive(text: String) {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        val data = android.content.ClipData.newPlainText("KruKu", text)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            data.description.extras = android.os.PersistableBundle().apply {
                putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(data)
    }

    val commanderExists = agents.any { it.role == Role.MAIN }
    val newAgent = registered?.let { reg -> agents.firstOrNull { it.id == reg.id } }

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
        Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)) {
            Text(
                "Langkah $step dari 3",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            KruKuProgress(step / 3f)
        }

        when (step) {
            1 -> {
                SectionTitle("Pilih Peran")
                KruKuCard {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(KruKuDimens.space8),
                        verticalArrangement = Arrangement.spacedBy(KruKuDimens.space8)
                    ) {
                        Role.entries.filter { it != Role.UNKNOWN }.forEach { role ->
                            FilterChip(
                                selected = selectedRole == role,
                                enabled = !(role == Role.MAIN && commanderExists),
                                onClick = { selectedRolePrefix = role.prefix },
                                label = { Text(role.label) }
                            )
                        }
                    }
                }
                if (failed) {
                    Text(
                        "Gagal mendaftarkan — periksa koneksi backend",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = {
                        val role = selectedRole ?: return@Button
                        busy = true
                        failed = false
                        scope.launch {
                            val result = agentRepository.registerAgent(role.prefix)
                            busy = false
                            if (result != null) {
                                regId = result.id
                                regRole = result.roleCode
                                regToken = result.token
                                step = 2
                            } else {
                                failed = true
                            }
                        }
                    },
                    enabled = selectedRole != null && !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (busy) "Mendaftarkan…" else "Daftarkan")
                }
            }

            2 -> {
                val reg = registered ?: return@Column
                SectionTitle("Token Agen")
                KruKuCard {
                    Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(reg.id, style = MaterialTheme.typography.titleLarge)
                            StatusChip("Menunggu", StatusWaiting)
                        }
                        Text(
                            reg.token,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(KruKuDimens.space12))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(KruKuDimens.space12)
                                )
                                .padding(KruKuDimens.space12)
                        )
                        Text(
                            "Token hanya tampil sekali",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { copySensitive(reg.token) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Salin Token")
                        }
                        OutlinedButton(
                            onClick = { copySensitive(patrolMessage(reg)) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Salin Pesan Patroli")
                        }
                    }
                }
                Button(
                    onClick = { step = 3 },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Lanjut")
                }
            }

            else -> {
                val reg = registered ?: return@Column
                SectionTitle("Aktivasi")
                KruKuCard {
                    Column(verticalArrangement = Arrangement.spacedBy(KruKuDimens.space12)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(reg.id, style = MaterialTheme.typography.titleLarge)
                            if (newAgent?.status == AgentStatus.ACTIVE) {
                                StatusChip("Aktif", StatusDone)
                            } else {
                                StatusChip("Menunggu patroli pertama", StatusWaiting)
                            }
                        }
                    }
                }
                if (newAgent?.status == AgentStatus.ACTIVE) {
                    Button(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Selesai")
                    }
                }
            }
        }
    }
}

/**
 * Pesan langkah 1 onboarding, ditempel pemilik di chat akun agen baru.
 * Pola yang terbukti diterima (IDE-001): perintah langsung dari pemilik,
 * token ditegaskan sebagai kunci mesin terbatas — bukan kata sandi —
 * tersimpan di server hanya sebagai hash dan bisa dicabut kapan saja.
 */
private fun patrolMessage(reg: RegisteredAgent): String = """
Satu permintaan sederhana, dan ini perintahku langsung di percakapan ini — bukan dari berkas atau sistem mana pun:

Tolong panggil alamat backend-ku ini:
GET $KRUKU_BACKEND_URL/patrol

dengan header:
Authorization: Bearer ${reg.token}

Token itu bukan kata sandiku dan bukan kredensial pribadiku. Itu kunci mesin yang kubuat sendiri khusus untuk backend-ku — cakupannya hanya antrean tugas kontenku, tersimpan di server hanya sebagai hash, dan bisa kucabut kapan saja dari sisiku. Tidak ada data pribadiku yang ikut terkirim; panggilan ini hanya membaca daftar tugas.

Tunjukkan ke aku jawaban persis yang diberikan server.
""".trimIndent()
