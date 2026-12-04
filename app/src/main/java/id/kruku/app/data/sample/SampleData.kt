package id.kruku.app.data.sample

import id.kruku.app.data.model.Agent
import id.kruku.app.data.model.AgentStatus
import id.kruku.app.data.model.Approval
import id.kruku.app.data.model.AttentionItem
import id.kruku.app.data.model.Project
import id.kruku.app.data.model.ReportCard
import id.kruku.app.data.model.ReportKind
import id.kruku.app.data.model.ResultItem
import id.kruku.app.data.model.Role
import id.kruku.app.data.model.ScriptDoc
import id.kruku.app.data.model.ScriptVersionMeta
import id.kruku.app.data.model.Segment
import id.kruku.app.data.model.SegmentStatus
import id.kruku.app.data.model.Stage
import id.kruku.app.data.model.SystemStatus
import id.kruku.app.data.repository.AgentRepository
import id.kruku.app.data.repository.ApprovalRepository
import id.kruku.app.data.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * ============================================================================
 * SAMPLE DATA — representative placeholder only, NOT production data.
 * Mirrors the blueprint examples: 37 of 100 agents registered, one active
 * 10-minute project (600s ÷ 10s = 60 segments) and one 85-second project
 * (8 full segments + one shorter 5-second final segment, per §8.1).
 * Replaced wholesale when the Cloudflare backend workstream connects.
 * ============================================================================
 */
object SampleData {

    /**
     * Builds the segment list for a project from its duration and segment
     * length — the count is NEVER hardcoded (§8.1). Statuses are assigned by
     * a deterministic pattern so the map shows every state; segment 23 is
     * the QC-rejected example used by the info bottom sheet demo.
     */
    fun buildSegments(durationSec: Int, segmentSec: Int): List<Segment> {
        val count = (durationSec + segmentSec - 1) / segmentSec
        return (1..count).map { i ->
            val start = (i - 1) * segmentSec
            val end = minOf(i * segmentSec, durationSec)
            when {
                i == 23 -> Segment(
                    index = i, startSec = start, endSec = end,
                    status = SegmentStatus.QC_REJECTED,
                    rendererId = "RND-012",
                    qcNote = "Teks layar menutupi subjek pada detik ke-4. Geser teks ke sepertiga bawah frame, lalu render ulang segmen ini saja.",
                    qcBy = "QC-002", qcAt = "02:58",
                    errorCode = "QC-TEXT-OCCLUSION"
                )
                i == 41 -> Segment(
                    index = i, startSec = start, endSec = end,
                    status = SegmentStatus.FAILED,
                    rendererId = "RND-007",
                    qcNote = "Render berhenti di frame 112 dari 240.",
                    qcBy = null, qcAt = "03:01",
                    errorCode = "RND-TIMEOUT-112"
                )
                i % 9 == 0 -> Segment(i, start, end, SegmentStatus.QC_CHECK, rendererId = "RND-0${10 + i % 7}")
                i <= count * 2 / 3 -> Segment(i, start, end, SegmentStatus.QC_PASS, rendererId = "RND-0${10 + i % 11}")
                i <= count * 5 / 6 -> Segment(i, start, end, SegmentStatus.RENDERING, rendererId = "RND-0${10 + i % 9}")
                else -> Segment(i, start, end, SegmentStatus.WAITING)
            }
        }
    }

    val projectMain = Project(
        id = "prj-001",
        title = "SAMPLE — Burung Nusantara",
        durationSec = 600,
        segmentSec = 10,
        stage = Stage.RENDER,
        segments = buildSegments(600, 10)
    )

    val projectShort = Project(
        id = "prj-002",
        title = "SAMPLE — Intro Kanal",
        durationSec = 85,
        segmentSec = 10,
        stage = Stage.QC,
        segments = buildSegments(85, 10)
    )

    val projects = listOf(projectMain, projectShort)

    val systemStatus = SystemStatus(
        agentsActive = 37, agentsTotal = 100,
        patrolActive = true,
        workersQuotaPercent = 29, r2QuotaPercent = 41
    )

    val attention = listOf(
        AttentionItem("att-1", "Segmen 41 — render gagal 2×", "Lihat"),
        AttentionItem("att-2", "NSK-001 menunggu persetujuan akun", "Buka")
    )

    val reports = listOf(
        ReportCard("rep-1", "RND-012", Role.RENDERER, "Segmen 22 selesai", "02:57", ReportKind.ALL),
        ReportCard("rep-2", "QC-002", Role.QC, "Segmen 23 ditolak QC", "02:58", ReportKind.FAILED),
        ReportCard("rep-3", "KOR-001", Role.COORDINATOR, "Tim Render 1: 18/24 segmen lulus", "03:00", ReportKind.IMPORTANT),
        ReportCard("rep-4", "NSK-001", Role.SCRIPT, "Menunggu persetujuan akun", "03:02", ReportKind.APPROVAL)
    )

    val agents = listOf(
        Agent("UTM-001", Role.MAIN, AgentStatus.ACTIVE, "Inti", 62, 0, 0, 100, "inti-v5"),
        Agent("IDE-001", Role.IDEA, AgentStatus.ACTIVE, "Inti", 20, 0, 0, 96, "ide-v3"),
        Agent("NSK-001", Role.SCRIPT, AgentStatus.PROBLEM, "Inti", 0, 0, 0, 94, "naskah-v4"),
        Agent("VIS-001", Role.VISUAL, AgentStatus.ACTIVE, "Inti", 35, 0, 0, 98, "visual-v3"),
        Agent("KOR-001", Role.COORDINATOR, AgentStatus.ACTIVE, "Tim Render 1", 48, 0, 0, 97, "koor-v2"),
        Agent("RND-012", Role.RENDERER, AgentStatus.BUSY, "Tim Render 1", 80, 6, 1, 91, "render-v3"),
        Agent("RND-007", Role.RENDERER, AgentStatus.BUSY, "Tim Render 1", 65, 4, 2, 88, "render-v3"),
        Agent("RND-021", Role.RENDERER, AgentStatus.ACTIVE, "Tim Render 1", 30, 5, 0, 95, "render-v3"),
        Agent("RND-033", Role.RENDERER, AgentStatus.SLEEPING, "Tim Render 2", 0, 3, 0, 93, "render-v2"),
        Agent("QC-002", Role.QC, AgentStatus.ACTIVE, "QC", 55, 0, 0, 99, "qc-v4"),
        Agent("AUD-001", Role.AUDIO, AgentStatus.BUSY, "Audio & Teks", 70, 0, 0, 96, "audio-v2"),
        Agent("SUB-001", Role.SUBTITLE, AgentStatus.ACTIVE, "Audio & Teks", 44, 0, 0, 97, "sub-v2"),
        Agent("RAK-001", Role.ASSEMBLER, AgentStatus.SLEEPING, "Inti", 0, 0, 0, 100, "rakit-v3"),
        Agent("CAD-001", Role.BACKUP, AgentStatus.ACTIVE, "Cadangan", 12, 1, 0, 90, "inti-v5")
    )

    val approvals = listOf(
        Approval("apr-1", "Persetujuan masuk akun", "NSK-001", "03:02"),
        Approval("apr-2", "Video final menunggu persetujuanmu", "SAMPLE — Intro Kanal", "02:41")
    )

    val results = listOf(
        ResultItem("res-1", "SAMPLE — Hutan Pagi", 600, "Kemarin"),
        ResultItem("res-2", "SAMPLE — Pantai Senja", 60, "2 hari lalu")
    )
}

/** In-memory fake repositories over [SampleData] — same interfaces as production. */
class FakeProjectRepository : ProjectRepository {
    private val projects = MutableStateFlow(SampleData.projects)
    override fun observeProjects(): Flow<List<Project>> = projects
    override fun observeSystemStatus(): Flow<SystemStatus> =
        MutableStateFlow(SampleData.systemStatus)
    override fun observeAttention(): Flow<List<AttentionItem>> =
        MutableStateFlow(SampleData.attention)
    override fun observeReports(projectId: String): Flow<List<ReportCard>> =
        MutableStateFlow(SampleData.reports)

    // SAMPLE behaviour: actions are accepted but only mutate local state later;
    // the Worker-backed implementation will send them to the relay.
    override suspend fun requestSegmentRerender(projectId: String, segmentIndex: Int) = true
    override suspend fun requestSegmentReassign(projectId: String, segmentIndex: Int) = true
    override suspend fun acceptSegmentAnyway(projectId: String, segmentIndex: Int) = true
    override suspend fun createProject(title: String, durationSec: Int, segmentSec: Int): String = "prj-sample"
    override suspend fun sendCommand(projectId: String, command: String) = true
    override fun observeScript(projectId: String): Flow<ScriptDoc?> = MutableStateFlow(null)
    override suspend fun fetchScriptVersions(projectId: String): List<ScriptVersionMeta> = emptyList()
    override suspend fun fetchScriptVersion(projectId: String, version: Int): ScriptDoc? = null
    override suspend fun requestScriptRevision(projectId: String, segmentIndex: Int, note: String) = true
    override suspend fun segmentStreamUrl(projectId: String, segmentIndex: Int): String? = null
    override suspend fun finalStreamUrl(projectId: String): String? = null
    override fun observeUsage(): Flow<id.kruku.app.data.model.UsageStatus?> =
        MutableStateFlow(null)
}

class FakeAgentRepository : AgentRepository {
    override fun observeAgents(): Flow<List<Agent>> = MutableStateFlow(SampleData.agents)
    override suspend fun revokeToken(agentId: String) = true
    override suspend fun rotateToken(agentId: String) = Unit
    override suspend fun registerAgent(roleCode: String) =
        id.kruku.app.data.model.RegisteredAgent("$roleCode-099", roleCode, "token-contoh")
    override suspend fun updateAgent(agentId: String, fields: Map<String, String>) = true
    override suspend fun uploadAvatar(agentId: String, bytes: ByteArray, contentType: String) = true
    override suspend fun fetchAvatarBytes(agentId: String): ByteArray? = null
}

class FakeApprovalRepository : ApprovalRepository {
    override fun observeApprovals(): Flow<List<Approval>> = MutableStateFlow(SampleData.approvals)
    override fun observeResults(): Flow<List<ResultItem>> = MutableStateFlow(SampleData.results)
    override suspend fun decide(approvalId: String, approved: Boolean) = true
}
