package id.kruku.app.data.worker

import android.content.Context
import id.kruku.app.data.model.Agent
import id.kruku.app.data.model.AgentStatus
import id.kruku.app.data.model.Approval
import id.kruku.app.data.model.AttentionItem
import id.kruku.app.data.model.Project
import id.kruku.app.data.model.RegisteredAgent
import id.kruku.app.data.model.ReportCard
import id.kruku.app.data.model.ReportKind
import id.kruku.app.data.model.ResultItem
import id.kruku.app.data.model.Role
import id.kruku.app.data.model.Segment
import id.kruku.app.data.model.SegmentStatus
import id.kruku.app.data.model.Stage
import id.kruku.app.data.model.SystemStatus
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.repository.ApprovalRepository
import id.kruku.app.data.repository.ProjectRepository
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

/** Stores the owner key (app-private prefs). The key value itself is
 *  never logged and never leaves the device except as the Bearer header
 *  on requests to the owner's own Worker. */
class ConnectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("kruku_connection", Context.MODE_PRIVATE)
    private val _key = MutableStateFlow(prefs.getString(KEY_OWNER, null))
    val keyFlow: StateFlow<String?> = _key

    fun currentKey(): String? = _key.value?.takeIf { it.isNotBlank() }
    fun saveKey(key: String) {
        val trimmed = key.trim()
        prefs.edit().putString(KEY_OWNER, trimmed).apply()
        _key.value = trimmed
    }
    fun clearKey() {
        prefs.edit().remove(KEY_OWNER).apply()
        _key.value = null
    }

    private companion object { const val KEY_OWNER = "owner_key" }
}

/** Forces every polling flow to refetch immediately after a mutation. */
class RefreshBus {
    val tick = MutableStateFlow(0)
    fun bump() { tick.value += 1 }
}

/** Minimal JSON-over-HTTPS client for the Worker (no extra dependencies). */
class KruKuApi(private val store: ConnectionStore) {

    suspend fun testConnection(): Boolean = get("/owner/stats")?.optBoolean("ok") == true

    suspend fun get(path: String): JSONObject? = request("GET", path, null)

    suspend fun post(path: String, body: JSONObject): JSONObject? = request("POST", path, body)

    private suspend fun request(method: String, path: String, body: JSONObject?): JSONObject? {
        val key = store.currentKey() ?: return null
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
    Role.entries.firstOrNull { it.prefix == code } ?: Role.MAIN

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
    fetch: suspend () -> T?
): Flow<T> =
    store.keyFlow.flatMapLatest { key ->
        if (key.isNullOrBlank()) flowOf(initial)
        else bus.tick.flatMapLatest {
            flow {
                var last = initial
                while (true) {
                    fetch()?.let { last = it }
                    emit(last)
                    delay(POLL_MS)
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
        polling(store, bus, SystemStatus(0, 0, false, 0, 0)) { fetchStatus() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), SystemStatus(0, 0, false, 0, 0))
    }
    private val attentionFlow: StateFlow<List<AttentionItem>> by lazy {
        polling(store, bus, emptyList()) { fetchAttention() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }
    private val reportsFlows = mutableMapOf<String, StateFlow<List<ReportCard>>>()

    override fun observeProjects(): Flow<List<Project>> = projectsFlow

    override fun observeSystemStatus(): Flow<SystemStatus> = statusFlow

    override fun observeAttention(): Flow<List<AttentionItem>> = attentionFlow

    override fun observeReports(projectId: String): Flow<List<ReportCard>> {
        if (projectId.isBlank()) return flowOf(emptyList())
        return synchronized(reportsFlows) {
            reportsFlows.getOrPut(projectId) {
                polling(store, bus, emptyList()) { fetchReports(projectId) }
                    .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
            }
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
                            rendererId = s.sStr("claimed_by")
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

    override suspend fun requestSegmentRerender(projectId: String, segmentIndex: Int) {
        // Backend-supported mechanical action: (re)opens render tasks for
        // every queued / QC-rejected segment of the project.
        api.post("/owner/projects/$projectId/open-render-queue", JSONObject())
        bus.bump()
    }

    override suspend fun requestSegmentReassign(projectId: String, segmentIndex: Int) {
        sendOwnerTask(projectId, "segment_reassign", segmentIndex)
    }

    override suspend fun acceptSegmentAnyway(projectId: String, segmentIndex: Int) {
        sendOwnerTask(projectId, "segment_accept_anyway", segmentIndex)
    }

    /** Owner decisions that need judgement become a task for the commander. */
    private suspend fun sendOwnerTask(projectId: String, action: String, segmentIndex: Int) {
        val payload = JSONObject()
            .put("action", action)
            .put("segment_index", segmentIndex)
            .put("from", "owner_app")
        val body = JSONObject()
            .put("type", "generic")
            .put("role_required", "UTM")
            .put("payload", payload)
        api.post("/owner/projects/$projectId/tasks", body)
        bus.bump()
    }

    override suspend fun createProject(title: String, durationSec: Int, segmentSec: Int): String {
        val body = JSONObject()
            .put("title", title)
            .put("duration_seconds", durationSec)
            .put("segment_seconds", segmentSec)
        val res = api.post("/owner/projects", body)
        bus.bump()
        return res?.optString("project_id") ?: ""
    }

    override suspend fun sendCommand(projectId: String, command: String) {
        val payload = JSONObject().put("command", command).put("from", "owner_app")
        val body = JSONObject()
            .put("type", "generic")
            .put("role_required", "UTM")
            .put("payload", payload)
        api.post("/owner/projects/$projectId/tasks", body)
        bus.bump()
    }
}

class WorkerAgentRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : AgentRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val agentsFlow: StateFlow<List<Agent>> by lazy {
        polling(store, bus, emptyList()) { fetchAgents() }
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
                status = when (row.optString("status")) {
                    "active" -> AgentStatus.ACTIVE
                    "disabled", "revoked" -> AgentStatus.PROBLEM
                    else -> AgentStatus.SLEEPING // pending, sleeping
                },
                team = row.sStr("team") ?: "Tanpa Tim",
                    // The backend exposes no live load metric yet.
                    loadPercent = 0,
                    segmentsDone = row.optInt("stats_segments_done"),
                    segmentsFailed = row.optInt("stats_segments_failed"),
                    qcScore = if (pass + reject == 0) 100 else pass * 100 / (pass + reject),
                    skillVersion = row.optString("skill_version")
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

    override suspend fun revokeToken(agentId: String) {
        api.post("/owner/agents/$agentId/revoke", JSONObject())
        bus.bump()
    }

    override suspend fun rotateToken(agentId: String) {
        // Deliberately not wired: a token rotated from the app would strand
        // the agent (its own copy stops working). Rotation is paired with
        // re-onboarding by the commander instead.
    }
}

class WorkerApprovalRepository(
    private val api: KruKuApi,
    private val store: ConnectionStore,
    private val bus: RefreshBus
) : ApprovalRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val approvalsFlow: StateFlow<List<Approval>> by lazy {
        polling(store, bus, emptyList()) {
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
        polling(store, bus, emptyList()) {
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

    override suspend fun decide(approvalId: String, approved: Boolean) {
        val body = JSONObject().put("decision", if (approved) "approved" else "rejected")
        api.post("/owner/approvals/$approvalId/decide", body)
        bus.bump()
    }
}
