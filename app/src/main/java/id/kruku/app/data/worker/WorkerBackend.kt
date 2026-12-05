package id.kruku.app.data.worker

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import id.kruku.app.data.model.Agent
import id.kruku.app.data.model.AgentMessage
import id.kruku.app.data.model.ChatConversation
import id.kruku.app.data.model.ChatMessage
import id.kruku.app.data.model.AgentStatus
import id.kruku.app.data.model.Approval
import id.kruku.app.data.model.AttentionItem
import id.kruku.app.data.model.Project
import id.kruku.app.data.model.MessageKind
import id.kruku.app.data.model.RegisteredAgent
import id.kruku.app.data.model.ReportCard
import id.kruku.app.data.model.ReportKind
import id.kruku.app.data.model.ResultItem
import id.kruku.app.data.model.Role
import id.kruku.app.data.model.ScriptBlock
import id.kruku.app.data.model.ScriptDoc
import id.kruku.app.data.model.ScriptVersionMeta
import id.kruku.app.data.model.Segment
import id.kruku.app.data.model.SegmentStatus
import id.kruku.app.data.model.Skill
import id.kruku.app.data.model.Stage
import id.kruku.app.data.model.SystemStatus
import id.kruku.app.data.model.UsageStatus
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.repository.ApprovalRepository
import id.kruku.app.data.repository.ChatRepository
import id.kruku.app.data.repository.ProjectRepository
import id.kruku.app.data.repository.SkillRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Worker-backed data layer (v0.4.0): the app talks to the live KruKu
 * Cloudflare Worker with the owner key as a Bearer token. The Worker is
 * the only door — the app never touches D1/R2 directly (BLUEPRINT §2).
 *
 * The owner key is entered once in Settings and kept in app-private
 * SharedPreferences. With no key stored, every flow emits its empty
 * state and the app simply shows "no data" — there is no sample data
 * anywhere in this layer.
 */

const val KRUKU_BACKEND_URL = "https://kruku-backend.pencilmationfans.workers.dev"
private const val POLL_MS = 20_000L

/** Stores the owner key, AES/GCM-encrypted with an Android Keystore key
 *  (audit fix: it used to sit in plaintext SharedPreferences, readable
 *  from any debuggable build). Legacy plaintext values are migrated to
 *  encrypted storage on first read. The key itself is never logged and
 *  never leaves the device except as the Bearer header on requests to
 *  the owner's own Worker. */
class ConnectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("kruku_connection", Context.MODE_PRIVATE)
    private val _key = MutableStateFlow(loadKey())
    val keyFlow: StateFlow<String?> = _key

    fun currentKey(): String? = _key.value?.takeIf { it.isNotBlank() }
    fun saveKey(key: String) {
        val trimmed = key.trim()
        prefs.edit().putString(KEY_OWNER, encrypt(trimmed)).apply()
        _key.value = trimmed
    }
    fun clearKey() {
        prefs.edit().remove(KEY_OWNER).apply()
        _key.value = null
    }

    private fun loadKey(): String? {
        val stored = prefs.getString(KEY_OWNER, null) ?: return null
        if (!stored.startsWith(ENC_PREFIX)) {
            // Legacy plaintext from before v0.6.0: use it, but re-store
            // encrypted right away.
            prefs.edit().putString(KEY_OWNER, encrypt(stored)).apply()
            return stored
        }
        return decrypt(stored)
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val payload = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        ENC_PREFIX + Base64.encodeToString(payload, Base64.NO_WRAP)
    }.getOrElse { plain } // Keystore unavailable: fall back, never crash

    private fun decrypt(stored: String): String? = runCatching {
        val raw = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, raw, 0, IV_BYTES))
        String(cipher.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val KEY_OWNER = "owner_key"
        const val KEY_ALIAS = "kruku_owner_key"
        const val ENC_PREFIX = "enc:"
        const val IV_BYTES = 12
    }
}

/** Forces every polling flow to refetch immediately after a mutation. */
class RefreshBus {
    val tick = MutableStateFlow(0)
    fun bump() { tick.value += 1 }
}

/** Minimal JSON-over-HTTPS client for the Worker (no extra dependencies). */
class KruKuApi(private val store: ConnectionStore) {

    /** Tests the stored key — or a candidate key, so Settings can verify
     *  BEFORE saving (audit fix: a wrong key used to be saved first and
     *  its error message was never shown). */
    suspend fun testConnection(candidateKey: String? = null): Boolean =
        request("GET", "/owner/stats", null, candidateKey)
            ?.optBoolean("ok") == true

    suspend fun get(path: String): JSONObject? = request("GET", path, null, null)

    suspend fun post(path: String, body: JSONObject): JSONObject? =
        request("POST", path, body, null)

    suspend fun patch(path: String, body: JSONObject): JSONObject? =
        request("PATCH", path, body, null)

    suspend fun delete(path: String): JSONObject? = request("DELETE", path, null, null)

    /** Raw byte upload (agent avatar image, v0.6.5). True on HTTP 2xx. */
    suspend fun putBytes(path: String, bytes: ByteArray, contentType: String): Boolean {
        val key = store.currentKey() ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(KRUKU_BACKEND_URL + path).openConnection() as HttpURLConnection
                conn.requestMethod = "PUT"
                conn.connectTimeout = 10_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("Authorization", "Bearer $key")
                conn.setRequestProperty("Content-Type", contentType)
                conn.doOutput = true
                conn.outputStream.use { it.write(bytes) }
                val ok = conn.responseCode in 200..299
                conn.disconnect()
                ok
            }.getOrDefault(false)
        }
    }

    /** Raw byte download (agent avatar image, v0.6.5). Null on any failure. */
    suspend fun getBytes(path: String): ByteArray? {
        val key = store.currentKey() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(KRUKU_BACKEND_URL + path).openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 10_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("Authorization", "Bearer $key")
                val code = conn.responseCode
                val bytes = if (code in 200..299) conn.inputStream.use { it.readBytes() } else null
                conn.disconnect()
                bytes
            }.getOrNull()
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject?,
        keyOverride: String?
    ): JSONObject? {
        val key = keyOverride ?: store.currentKey() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(KRUKU_BACKEND_URL + path).openConnection() as HttpURLConnection
                conn.requestMethod = method
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("Authorization", "Bearer $key")
                conn.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                } ?: ""
                conn.disconnect()
                if (code !in 200..299) null else JSONObject(text)
            }.getOrNull()
        }
    }
}

// ---------------------------------------------------------------------------
// Mapping helpers (backend codes -> app models)
// ---------------------------------------------------------------------------

private fun roleFromCode(code: String?): Role =
    Role.entries.firstOrNull { it.prefix == code } ?: Role.UNKNOWN

/** Average render time per segment for the agent profile; "—" when the
 *  agent has never rendered. */
private fun avgRenderLabel(count: Int, totalMs: Long): String {
    if (count <= 0) return "—"
    val sec = totalMs / count / 1000
    return if (sec < 60) "±$sec dtk/segmen" else "±${sec / 60} mnt ${sec % 60} dtk/segmen"
}

private fun stageFromCode(code: String?): Stage = when (code) {
    "script" -> Stage.SCRIPT
    "design" -> Stage.DESIGN
    "render" -> Stage.RENDER
    "qc" -> Stage.QC
    "assembly", "final_check", "approval" -> Stage.ASSEMBLY
    "done" -> Stage.DONE
    else -> Stage.IDEA
}

private fun segmentStatusFromCode(code: String?): SegmentStatus = when (code) {
    "claimed", "rendering" -> SegmentStatus.RENDERING
    "uploaded", "qc_pending" -> SegmentStatus.QC_CHECK
    "qc_passed", "done" -> SegmentStatus.QC_PASS
    "qc_rejected" -> SegmentStatus.QC_REJECTED
    "failed" -> SegmentStatus.FAILED
    "escalated" -> SegmentStatus.WAITING_OWNER
    else -> SegmentStatus.WAITING // queued
}

private fun messageKindFromCode(code: String?): MessageKind = when (code) {
    "question" -> MessageKind.QUESTION
    "report" -> MessageKind.REPORT
    "decision" -> MessageKind.DECISION
    else -> MessageKind.INFO
}

private fun timeOfDay(epochMs: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun dayLabel(epochMs: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMs))

private fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

/**
 * Android's org.json stringifies an explicit JSON null into the literal
 * text "null" — sanitise it away, or team names and claim owners show up
 * as the word null in the UI (seen on the Agents screen, v0.4.1).
 */
private fun JSONObject.sStr(name: String): String? =
    optString(name).takeIf { it.isNotBlank() && it != "null" }

private fun reportTitle(action: String): String = when (action) {
    "task.claim" -> "Mengambil tugas"
    "task.complete" -> "Tugas selesai"
    "task.fail" -> "Tugas gagal"
    "task.create" -> "Tugas dibuat"
    "task.claim_expired" -> "Klaim tugas kedaluwarsa"
    "segment.qc_pass" -> "Segmen lulus QC"
    "segment.qc_reject" -> "Segmen ditolak QC"
    "segments.generate" -> "Segmen dibuat"
    "segments.packages" -> "Paket segmen diisi"
    "render_queue.open" -> "Antrean render dibuka"
    "project.stage" -> "Tahap berpindah"
    "project.create" -> "Proyek dibuat"
    "script.version" -> "Versi naskah baru"
    "script.lock" -> "Naskah dikunci"
    "approval.approved" -> "Persetujuan disetujui"
    "approval.rejected" -> "Persetujuan ditolak"
    "agent.patrol_handshake" -> "Agen aktif patroli"
    else -> action
}

private fun reportKind(action: String): ReportKind = when {
    action.contains("fail") || action.contains("reject") || action.contains("escalat") ->
        ReportKind.FAILED
    action.startsWith("approval.") -> ReportKind.APPROVAL
    action == "project.stage" || action == "script.lock" || action == "segment.qc_pass" ->
        ReportKind.IMPORTANT
    else -> ReportKind.ALL
}

// ---------------------------------------------------------------------------
// Polling plumbing
// ---------------------------------------------------------------------------

@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> polling(
    store: ConnectionStore,
    bus: RefreshBus,
    initial: T,
    phaseMs: Long = 0,
    fetch: suspend () -> T?
): Flow<T> =
    store.keyFlow.flatMapLatest { key ->
        if (key.isNullOrBlank()) flowOf(initial)
        else bus.tick.flatMapLatest {
            flow {
                // Staggered phases (v0.6.3): every flow used to tick on
                // the same 20 s beat, so all fetches landed within the
                // same few hundred ms and both visible screens rebuilt
                // at once — if that beat hit a tab-switch animation,
                // the switch stuttered. Each flow keeps its offset in
                // the steady-state beat — but since v0.6.15 the phase is
                // waited out AFTER the first fetch, never before it: a
                // screen must fill the moment it opens, and a refresh
                // bump must fetch immediately, not re-wait the phase.
                var last = initial
                var first = true
                while (true) {
                    fetch()?.let { last = it }
                    emit(last)
                    delay(if (first && phaseMs > 0) phaseMs else POLL_MS)
                    first = false
                }
            }
        }
    }.flowOn(Dispatchers.IO)

// ---------------------------------------------------------------------------
// Repositories
// ---------------------------------------------------------------------------

class WorkerProjectRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : ProjectRepository {

    // Hot, shared flows (v0.4.2): data survives tab switches, so screens
    // no longer flash their empty state and refetch from zero every time
    // the owner navigates. Polling continues while anyone is subscribed.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val projectsFlow: StateFlow<List<Project>> by lazy {
        polling(store, bus, emptyList()) { fetchProjects() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }
    private val statusFlow: StateFlow<SystemStatus> by lazy {
        polling(store, bus, SystemStatus(0, 0, false, 0, 0), phaseMs = 6_000) { fetchStatus() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), SystemStatus(0, 0, false, 0, 0))
    }
    private val attentionFlow: StateFlow<List<AttentionItem>> by lazy {
        polling(store, bus, emptyList(), phaseMs = 12_000) { fetchAttention() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }
    private val usageFlow: StateFlow<UsageStatus?> by lazy {
        polling(store, bus, null, phaseMs = 21_000) { fetchUsage() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)
    }

    override fun observeUsage(): Flow<UsageStatus?> = usageFlow

    private suspend fun fetchUsage(): UsageStatus? {
        val root = api.get("/owner/usage") ?: return null
        val limits = root.optJSONObject("limits")
        return UsageStatus(
            workerRequests = root.optInt("worker_requests"),
            workerLimit = limits?.optInt("worker_requests", 100_000) ?: 100_000,
            d1Writes = root.optInt("d1_writes"),
            d1WritesLimit = limits?.optInt("d1_writes", 100_000) ?: 100_000,
            r2Bytes = root.optLong("r2_bytes"),
            r2LimitBytes = limits?.optLong("r2_bytes", 10_737_418_240L) ?: 10_737_418_240L
        )
    }
    private val reportsFlows = mutableMapOf<String, StateFlow<List<ReportCard>>>()
    private val messagesFlows = mutableMapOf<String, StateFlow<List<AgentMessage>>>()

    override fun observeProjects(): Flow<List<Project>> = projectsFlow

    override fun observeSystemStatus(): Flow<SystemStatus> = statusFlow

    override fun observeAttention(): Flow<List<AttentionItem>> = attentionFlow

    override fun observeReports(projectId: String): Flow<List<ReportCard>> {
        if (projectId.isBlank()) return flowOf(emptyList())
        return synchronized(reportsFlows) {
            reportsFlows.getOrPut(projectId) {
                polling(store, bus, emptyList(), phaseMs = 3_000) { fetchReports(projectId) }
                    .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
            }
        }
    }

    override fun observeMessages(projectId: String): Flow<List<AgentMessage>> {
        if (projectId.isBlank()) return flowOf(emptyList())
        return synchronized(messagesFlows) {
            messagesFlows.getOrPut(projectId) {
                polling(store, bus, emptyList(), phaseMs = 27_000) { fetchMessages(projectId) }
                    .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
            }
        }
    }

    private suspend fun fetchMessages(projectId: String): List<AgentMessage>? {
        val root = api.get("/owner/messages?project_id=$projectId") ?: return null
        return root.optJSONArray("messages").objects().map { m ->
            AgentMessage(
                id = m.optString("id"),
                fromId = m.optString("from_agent"),
                toId = m.optString("to_agent"),
                kind = messageKindFromCode(m.optString("kind")),
                body = m.optString("body"),
                time = timeOfDay(m.optLong("created_at"))
            )
        }
    }

    private suspend fun fetchProjects(): List<Project>? {
        val root = api.get("/owner/projects") ?: return null
        // Cancelled projects are history, not work — never listed.
        val rows = root.optJSONArray("projects").objects()
            .filter { it.optString("status") != "cancelled" }
        // Segment maps are fetched in PARALLEL (v0.4.2): serial fetching
        // made the first load crawl project by project.
        return coroutineScope {
            rows.map { row ->
                async {
                    val id = row.optString("id")
                    val map = api.get("/owner/projects/$id/segment-map")
                    val segments = map?.optJSONArray("segments").objects().map { s ->
                        Segment(
                            index = s.optInt("idx"),
                            startSec = s.optDouble("start_sec").roundToInt(),
                            endSec = s.optDouble("end_sec").roundToInt(),
                            status = segmentStatusFromCode(s.optString("status")),
                            rendererId = s.sStr("claimed_by"),
                            qcNote = s.sStr("qc_notes"),
                            qcBy = s.sStr("qc_by"),
                            qcAt = s.optLong("qc_at", 0).takeIf { it > 0 }
                                ?.let { "${dayLabel(it)} · ${timeOfDay(it)}" }
                        )
                    }
                    Project(
                        id = id,
                        title = row.optString("title"),
                        durationSec = row.optInt("duration_seconds"),
                        segmentSec = row.optInt("segment_seconds", 10),
                        stage = stageFromCode(row.optString("stage")),
                        segments = segments
                    )
                }
            }.awaitAll()
        }
    }

    private suspend fun fetchStatus(): SystemStatus? {
        val stats = api.get("/owner/stats") ?: return null
        var active = 0
        var total = 0
        stats.optJSONArray("agents").objects().forEach { row ->
            val n = row.optInt("n")
            total += n
            if (row.optString("status") == "active") active = n
        }
        val patrol = stats.optJSONArray("projects").objects().any {
            it.optString("status") == "active" && it.optInt("n") > 0
        }
        // The Worker does not measure Cloudflare quota; 0 = not measured.
        return SystemStatus(active, total, patrol, 0, 0)
    }

    private suspend fun fetchAttention(): List<AttentionItem>? {
        val items = mutableListOf<AttentionItem>()
        val approvals = api.get("/owner/approvals") ?: return null
        approvals.optJSONArray("approvals").objects().forEach { a ->
            items += AttentionItem(a.optString("id"), a.optString("title"), "Buka")
        }
        val stats = api.get("/owner/stats")
        val escalated = stats?.optInt("escalated_tasks", 0) ?: 0
        if (escalated > 0) {
            items += AttentionItem("escalated", "$escalated tugas tereskalasi", "Lihat")
        }
        return items
    }

    private suspend fun fetchReports(projectId: String): List<ReportCard>? {
        val map = api.get("/owner/projects/$projectId/segment-map")
        val segmentIds = map?.optJSONArray("segments").objects()
            .map { it.optString("id") }.toSet()
        val audit = api.get("/owner/audit?limit=200") ?: return null
        return audit.optJSONArray("audit").objects()
            .filter { row ->
                val entityId = row.optString("entity_id")
                entityId == projectId || segmentIds.contains(entityId)
            }
            .take(50)
            .map { row ->
                val action = row.optString("action")
                val actor = row.optString("actor_id").ifBlank { "system" }
                ReportCard(
                    id = "audit-${row.optInt("id")}",
                    agentId = actor,
                    role = roleFromCode(actor.substringBefore("-")),
                    title = reportTitle(action),
                    time = timeOfDay(row.optLong("created_at")),
                    kind = reportKind(action)
                )
            }
    }

    override suspend fun requestSegmentRerender(
        projectId: String,
        segmentIndex: Int
    ): Boolean {
        // Per-segment endpoint (added to the Worker for this fix): requeues
        // ONLY this segment — the old call reopened the project's whole
        // render queue, which did far more than the button promised.
        val ok = api.post(
            "/owner/projects/$projectId/segments/$segmentIndex/rerender", JSONObject()
        ) != null
        if (ok) bus.bump()
        return ok
    }

    override suspend fun requestSegmentReassign(
        projectId: String,
        segmentIndex: Int
    ): Boolean = sendOwnerTask(projectId, "segment_reassign", segmentIndex)

    override suspend fun acceptSegmentAnyway(
        projectId: String,
        segmentIndex: Int
    ): Boolean = sendOwnerTask(projectId, "segment_accept_anyway", segmentIndex)

    /** Owner decisions that need judgement become a task for the commander. */
    private suspend fun sendOwnerTask(
        projectId: String,
        action: String,
        segmentIndex: Int
    ): Boolean {
        val payload = JSONObject()
            .put("action", action)
            .put("segment_index", segmentIndex)
            .put("from", "owner_app")
        val body = JSONObject()
            .put("type", "generic")
            .put("role_required", "UTM")
            .put("payload", payload)
        val ok = api.post("/owner/projects/$projectId/tasks", body) != null
        if (ok) bus.bump()
        return ok
    }

    override suspend fun createProject(
        title: String,
        topic: String,
        brief: String,
        format: String,
        quality: String,
        fps: Int,
        durationSec: Int,
        segmentSec: Int
    ): String {
        val body = JSONObject()
            .put("title", title)
            .put("duration_seconds", durationSec)
            .put("segment_seconds", segmentSec)
            .put("format", format)
            .put("quality", quality)
            .put("fps", fps)
        if (topic.isNotBlank()) body.put("topic", topic.trim())
        if (brief.isNotBlank()) body.put("brief", brief.trim())
        val res = api.post("/owner/projects", body)
        bus.bump()
        return res?.optString("project_id") ?: ""
    }

    override suspend fun sendCommand(projectId: String, command: String): Boolean {
        val payload = JSONObject().put("command", command).put("from", "owner_app")
        val body = JSONObject()
            .put("type", "generic")
            .put("role_required", "UTM")
            .put("payload", payload)
        val ok = api.post("/owner/projects/$projectId/tasks", body) != null
        if (ok) bus.bump()
        return ok
    }

    // --- Script viewer + preview player ---------------------------------

    private fun parseScript(script: JSONObject): ScriptDoc {
        val blocks = script.optJSONArray("segments").objects().map { b ->
            ScriptBlock(
                index = b.optInt("idx"),
                narration = b.sStr("narration") ?: "",
                visual = b.sStr("visual") ?: "",
                onScreenText = b.sStr("onscreen") ?: ""
            )
        }.sortedBy { it.index }
        return ScriptDoc(
            version = script.optInt("version"),
            locked = script.optInt("locked", 0) == 1,
            createdBy = script.sStr("created_by") ?: "",
            content = script.sStr("content") ?: "",
            blocks = blocks
        )
    }

    private suspend fun fetchScript(projectId: String): ScriptDoc? {
        val res = api.get("/owner/projects/$projectId/script") ?: return null
        val script = res.optJSONObject("script") ?: return null
        return parseScript(script)
    }

    override fun observeScript(projectId: String): Flow<ScriptDoc?> =
        polling(store, bus, null) { fetchScript(projectId) }

    override suspend fun fetchScriptVersions(projectId: String): List<ScriptVersionMeta> {
        val res = api.get("/owner/projects/$projectId/script/versions") ?: return emptyList()
        return res.optJSONArray("versions").objects().map { v ->
            ScriptVersionMeta(
                version = v.optInt("version"),
                locked = v.optInt("locked", 0) == 1,
                createdBy = v.sStr("created_by") ?: "",
                createdAtLabel = if (v.optLong("created_at") > 0) dayLabel(v.optLong("created_at")) else ""
            )
        }
    }

    override suspend fun fetchScriptVersion(projectId: String, version: Int): ScriptDoc? {
        val res = api.get("/owner/projects/$projectId/script/versions/$version") ?: return null
        val script = res.optJSONObject("script") ?: return null
        return parseScript(script)
    }

    override suspend fun requestScriptRevision(projectId: String, segmentIndex: Int, note: String): Boolean {
        val payload = JSONObject()
            .put("action", "script_revision")
            .put("segment_index", segmentIndex)
            .put("note", note)
            .put("from", "owner_app")
        val body = JSONObject()
            .put("type", "generic")
            .put("role_required", "UTM")
            .put("payload", payload)
        val ok = api.post("/owner/projects/$projectId/tasks", body) != null
        if (ok) bus.bump()
        return ok
    }

    override suspend fun segmentStreamUrl(projectId: String, segmentIndex: Int): String? =
        api.get("/owner/projects/$projectId/segments/$segmentIndex/stream-url")
            ?.sStr("url")?.ifBlank { null }

    override suspend fun finalStreamUrl(projectId: String): String? =
        api.get("/owner/projects/$projectId/final/stream-url")
            ?.sStr("url")?.ifBlank { null }
}

class WorkerAgentRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : AgentRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val agentsFlow: StateFlow<List<Agent>> by lazy {
        polling(store, bus, emptyList(), phaseMs = 15_000) { fetchAgents() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    override fun observeAgents(): Flow<List<Agent>> = agentsFlow

    private suspend fun fetchAgents(): List<Agent>? {
        val root = api.get("/owner/agents") ?: return null
        // Revoked agents are history, not team members (e.g. CAD-001, the
        // deployment smoke-test row) — the backend keeps them for audit,
        // the app does not list them.
        val rows = root.optJSONArray("agents").objects()
            .filter { it.optString("status") != "revoked" }
        return rows.map { row ->
            val pass = row.optInt("stats_qc_pass")
            val reject = row.optInt("stats_qc_reject")
            Agent(
                id = row.optString("id"),
                role = roleFromCode(row.optString("role")),
                // A receiver stamped down by the sweeper (migration
                // 0008) renders Bermasalah whatever the registry status
                // says — the agent cannot take new work right now.
                status = if (row.optLong("receiver_down_since") > 0) AgentStatus.PROBLEM
                else when (row.optString("status")) {
                    "active" -> AgentStatus.ACTIVE
                    "disabled", "revoked" -> AgentStatus.PROBLEM
                    else -> AgentStatus.SLEEPING // pending, sleeping
                },
                team = row.sStr("team") ?: "Tanpa Tim",
                    // The backend exposes no live load metric yet.
                    loadPercent = 0,
                    segmentsDone = row.optInt("stats_segments_done"),
                    segmentsFailed = row.optInt("stats_segments_failed"),
                    // -1 = no QC data yet; the UI renders it as "—"
                    // instead of a flattering, unearned 100 (audit fix).
                    qcScore = if (pass + reject == 0) -1 else pass * 100 / (pass + reject),
                    skillVersion = row.optString("skill_version"),
                    name = row.sStr("name") ?: row.optString("id"),
                    lastPatrolLabel = row.optLong("last_patrol_at").let { ms ->
                        if (ms <= 0) "Belum pernah" else "${dayLabel(ms)} · ${timeOfDay(ms)}"
                    },
                    memberSinceLabel = row.optLong("created_at").let { ms ->
                        if (ms <= 0) "—" else dayLabel(ms)
                    },
                    avgRenderLabel = avgRenderLabel(
                        row.optInt("stats_render_count"),
                        row.optLong("stats_render_ms_total")
                    ),
                    avatarKind = row.sStr("avatar_kind") ?: "auto",
                    avatarRef = row.sStr("avatar_ref") ?: "",
                    tasksDone = row.optInt("stats_tasks_done"),
                    tasksFailed = row.optInt("stats_tasks_failed"),
                    qcPass = pass,
                    qcReject = reject
                )
            }
        }

    override suspend fun registerAgent(roleCode: String): RegisteredAgent? {
        // POST /agents/register is owner-authenticated (the owner key goes
        // out as the Bearer token) and returns the raw agent token ONCE.
        val root = api.post("/agents/register", JSONObject().put("role", roleCode))
            ?: return null
        val agent = root.optJSONObject("agent") ?: return null
        val token = root.sStr("token") ?: return null
        bus.bump()
        return RegisteredAgent(
            id = agent.optString("id"),
            roleCode = roleCode,
            token = token
        )
    }

    override suspend fun revokeToken(agentId: String): Boolean {
        val ok = api.post("/owner/agents/$agentId/revoke", JSONObject()) != null
        if (ok) bus.bump()
        return ok
    }

    override suspend fun rotateToken(agentId: String) {
        // Deliberately not wired: a token rotated from the app would strand
        // the agent (its own copy stops working). Rotation is paired with
        // re-onboarding by the commander instead.
    }

    override suspend fun updateAgent(agentId: String, fields: Map<String, String>): Boolean {
        val body = JSONObject()
        fields.forEach { (k, v) -> body.put(k, v) }
        val ok = api.patch("/owner/agents/$agentId", body) != null
        if (ok) bus.bump()
        return ok
    }

    override suspend fun uploadAvatar(
        agentId: String,
        bytes: ByteArray,
        contentType: String
    ): Boolean {
        val ok = api.putBytes("/owner/agents/$agentId/avatar", bytes, contentType)
        if (ok) bus.bump()
        return ok
    }

    override suspend fun fetchAvatarBytes(agentId: String): ByteArray? =
        api.getBytes("/owner/agents/$agentId/avatar")
}

class WorkerSkillRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : SkillRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val skillsFlow: StateFlow<List<Skill>> by lazy {
        polling(store, bus, emptyList(), phaseMs = 24_000) { fetchSkills() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    override fun observeSkills(): Flow<List<Skill>> = skillsFlow

    private suspend fun fetchSkills(): List<Skill>? {
        val root = api.get("/owner/skills") ?: return null
        return root.optJSONArray("skills").objects().map { row ->
            val code = row.optString("role")
            Skill(
                id = row.optString("id"),
                role = roleFromCode(code),
                roleCode = code,
                name = row.sStr("name") ?: "",
                version = row.sStr("version") ?: "",
                notes = row.sStr("notes") ?: ""
            )
        }
    }

    override suspend fun saveSkill(
        roleCode: String,
        name: String,
        version: String,
        notes: String
    ): Boolean {
        val body = JSONObject()
            .put("role", roleCode)
            .put("name", name)
            .put("version", version)
            .put("notes", notes)
        val ok = api.post("/owner/skills", body) != null
        if (ok) bus.bump()
        return ok
    }

    override suspend fun deleteSkill(skillId: String): Boolean {
        val ok = api.delete("/owner/skills/$skillId") != null
        if (ok) bus.bump()
        return ok
    }
}

class WorkerApprovalRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : ApprovalRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val approvalsFlow: StateFlow<List<Approval>> by lazy {
        polling(store, bus, emptyList(), phaseMs = 9_000) {
            val root = api.get("/owner/approvals") ?: return@polling null
            root.optJSONArray("approvals").objects().map { a ->
                Approval(
                    id = a.optString("id"),
                    title = a.optString("title"),
                    source = a.sStr("requested_by") ?: "system",
                    time = timeOfDay(a.optLong("created_at"))
                )
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }
    private val resultsFlow: StateFlow<List<ResultItem>> by lazy {
        polling(store, bus, emptyList(), phaseMs = 18_000) {
            val root = api.get("/owner/projects?status=done") ?: return@polling null
            root.optJSONArray("projects").objects().map { p ->
                ResultItem(
                    id = p.optString("id"),
                    title = p.optString("title"),
                    durationSec = p.optInt("duration_seconds"),
                    finishedAt = dayLabel(p.optLong("updated_at"))
                )
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    override fun observeApprovals(): Flow<List<Approval>> = approvalsFlow

    override fun observeResults(): Flow<List<ResultItem>> = resultsFlow

    override suspend fun decide(approvalId: String, approved: Boolean): Boolean {
        val body = JSONObject().put("decision", if (approved) "approved" else "rejected")
        val ok = api.post("/owner/approvals/$approvalId/decide", body) != null
        if (ok) bus.bump()
        return ok
    }
}

class WorkerChatRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : ChatRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val conversationsFlow: StateFlow<List<ChatConversation>> by lazy {
        polling(store, bus, emptyList(), phaseMs = 9_000) { fetchConversations() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }
    private val threadFlows = mutableMapOf<String, StateFlow<List<ChatMessage>>>()

    override fun observeConversations(): Flow<List<ChatConversation>> = conversationsFlow

    override fun observeThread(agentId: String): Flow<List<ChatMessage>> {
        if (agentId.isBlank()) return flowOf(emptyList())
        return synchronized(threadFlows) {
            threadFlows.getOrPut(agentId) {
                polling(store, bus, emptyList(), phaseMs = 3_000) { fetchThread(agentId) }
                    .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
            }
        }
    }

    private suspend fun fetchConversations(): List<ChatConversation>? {
        val root = api.get("/owner/conversations") ?: return null
        return root.optJSONArray("conversations").objects().map { c ->
            ChatConversation(
                agentId = c.optString("agent_id"),
                lastBody = c.optString("last_body"),
                lastFromOwner = c.optString("last_from") == "owner",
                lastAtMs = c.optLong("last_at"),
                unread = c.optInt("unread")
            )
        }
    }

    private suspend fun fetchThread(agentId: String): List<ChatMessage>? {
        val root = api.get("/owner/chat/$agentId") ?: return null
        return root.optJSONArray("messages").objects().map { m ->
            ChatMessage(
                id = m.optString("id"),
                fromOwner = m.optString("from_agent") == "owner",
                body = m.optString("body"),
                atMs = m.optLong("created_at"),
                read = !m.isNull("read_at")
            )
        }
    }

    override suspend fun sendChat(agentId: String, body: String): String? {
        val res = api.post("/owner/chat/$agentId", JSONObject().put("body", body))
        val id = res?.optString("message_id")?.takeIf { it.isNotBlank() }
        // Refresh now, not on the 20 s poll beat: the owner must see his
        // own message land in the thread immediately.
        if (id != null) bus.bump()
        return id
    }
}
