package id.kruku.app.data.model

import androidx.compose.ui.graphics.Color
import id.kruku.app.ui.theme.RoleColors
import id.kruku.app.ui.theme.StatusDone
import id.kruku.app.ui.theme.StatusFailed
import id.kruku.app.ui.theme.StatusOwner
import id.kruku.app.ui.theme.StatusWaiting
import id.kruku.app.ui.theme.StatusWorking

/** Agent roles (BLUEPRINT §4). [prefix] builds system IDs, e.g. RND-012. */
enum class Role(val prefix: String, val label: String, val color: Color) {
    MAIN("UTM", "Utama", RoleColors.Main),
    STORY("CER", "Cerita", RoleColors.Story),
    VISUAL("VIS", "Visual", RoleColors.Visual),
    COORDINATOR("KOR", "Koordinator", RoleColors.Coordinator),
    RENDERER("RND", "Perender", RoleColors.Renderer),
    VOICE("SUA", "Suara", RoleColors.Voice),
    QC("QC", "QC", RoleColors.Qc),
    ASSEMBLER("RAK", "Perakit", RoleColors.Assembler),
    BACKUP("CAD", "Cadangan", RoleColors.Backup),
    PUBLISHER("PUB", "Penerbit", RoleColors.Publisher),

    /** Fallback for role codes the app does not know yet (audit fix: an
     *  unknown backend role must never be read as the commander). */
    UNKNOWN("", "Tidak dikenal", RoleColors.Backup)
}

enum class AgentStatus(val label: String, val color: Color) {
    ACTIVE("Aktif", StatusDone),
    BUSY("Sibuk", StatusWorking),
    SLEEPING("Tidur", StatusWaiting),
    PROBLEM("Bermasalah", StatusFailed)
}

data class Agent(
    val id: String,               // e.g. "RND-012"
    val role: Role,
    val status: AgentStatus,
    val team: String,             // e.g. "Tim Render 1"
    val loadPercent: Int,         // 0..100 current workload
    val segmentsDone: Int,
    val segmentsFailed: Int,
    val qcScore: Int,             // 0..100; -1 = no QC data yet ("—")
    val skillVersion: String,     // e.g. "render-v3"
    // Profile-page fields (v0.6.1), display-ready like the rest of the app.
    val name: String = id,        // registry display name
    val lastPatrolLabel: String = "—",
    val memberSinceLabel: String = "—",
    val avgRenderLabel: String = "—",
    // Avatar source (v0.6.5): "auto" (initials), "preset" (avatarRef =
    // preset id), "upload" (avatarRef = R2 key of the owner's image).
    val avatarKind: String = "auto",
    val avatarRef: String = "",
    // Reputation inputs (backend migration 0007 + the QC counters).
    val tasksDone: Int = 0,
    val tasksFailed: Int = 0,
    val qcPass: Int = 0,
    val qcReject: Int = 0
) {
    /** Broad reputation (owner decision 2026-12-05): successful outcomes
     *  (tasks completed + QC passes) over all recorded outcomes, 0..100.
     *  -1 = no track record yet; the UI renders it as "—" so a new agent
     *  is not punished with a 0 it never earned. */
    val reputation: Int
        get() {
            val good = tasksDone + qcPass
            val total = good + tasksFailed + qcReject
            return if (total == 0) -1 else good * 100 / total
        }
}

/** One catalogued skill (v0.6.5, Skill Management): a named, versioned
 *  capability for one role. Agents carry a skill_version string; the
 *  catalog is where the owner defines what those versions are. */
data class Skill(
    val id: String,
    val role: Role,
    val roleCode: String,
    val name: String,
    val version: String,
    val notes: String
)

/** Real backend-measured Cloudflare usage for today (v0.6.5), replacing
 *  the dummy 0% quota meters. Limits are the free-tier daily ceilings. */
data class UsageStatus(
    val workerRequests: Int,
    val workerLimit: Int,
    val d1Writes: Int,
    val d1WritesLimit: Int,
    val r2Bytes: Long,
    val r2LimitBytes: Long
) {
    val workerPercent: Int
        get() = if (workerLimit <= 0) 0 else (workerRequests * 100 / workerLimit).coerceIn(0, 100)
    val d1WritesPercent: Int
        get() = if (d1WritesLimit <= 0) 0 else (d1Writes * 100 / d1WritesLimit).coerceIn(0, 100)
    val r2Percent: Int
        get() = if (r2LimitBytes <= 0) 0
        else (r2Bytes * 100 / r2LimitBytes).toInt().coerceIn(0, 100)
}

/**
 * Result of registering a new agent (Add Agent wizard). The raw token is
 * returned by the backend exactly once — only its hash is stored server
 * side — so the wizard must hand it to the owner immediately.
 */
data class RegisteredAgent(
    val id: String,
    val roleCode: String,
    val token: String
)

/** Project pipeline stages (BLUEPRINT §8), in order. */
enum class Stage(val label: String) {
    IDEA("Ide"), SCRIPT("Naskah"), DESIGN("Desain"), RENDER("Render"),
    QC("QC"), ASSEMBLY("Rakit"), DONE("Selesai")
}

enum class SegmentStatus(val label: String, val color: Color) {
    WAITING("Menunggu", StatusWaiting),
    RENDERING("Dirender", StatusWorking),
    QC_CHECK("Diperiksa QC", StatusWorking),
    QC_PASS("Lulus QC", StatusDone),
    QC_REJECTED("Ditolak QC", StatusFailed),
    FAILED("Gagal", StatusFailed),
    WAITING_OWNER("Menunggu Kamu", StatusOwner)
}

data class Segment(
    val index: Int,                       // 1-based
    val startSec: Int,
    val endSec: Int,
    val status: SegmentStatus,
    val rendererId: String? = null,
    val qcNote: String? = null,           // shown only inside the info sheet
    val qcBy: String? = null,
    val qcAt: String? = null,
    val errorCode: String? = null
) {
    val durationSec: Int get() = endSec - startSec
    val timecode: String get() = "${formatTime(startSec)}–${formatTime(endSec)}"
    companion object {
        fun formatTime(totalSec: Int): String = "%02d:%02d".format(totalSec / 60, totalSec % 60)
    }
}

data class Project(
    val id: String,
    val title: String,
    val durationSec: Int,
    val segmentSec: Int,
    val stage: Stage,
    val segments: List<Segment>
) {
    /** Segment count is ALWAYS derived from duration ÷ segment length (§8.1). */
    val segmentCount: Int get() = segments.size
    val doneCount: Int get() = segments.count { it.status == SegmentStatus.QC_PASS }
    val failedCount: Int get() =
        segments.count { it.status == SegmentStatus.QC_REJECTED || it.status == SegmentStatus.FAILED }
    val progressPercent: Int
        get() = if (segments.isEmpty()) 0 else doneCount * 100 / segments.size
}

enum class ReportKind { ALL, IMPORTANT, FAILED, APPROVAL }

data class ReportCard(
    val id: String,
    val agentId: String,
    val role: Role,
    val title: String,
    val time: String,
    val kind: ReportKind
)

enum class MessageKind(val label: String, val color: Color) {
    INFO("Info", StatusWaiting),
    QUESTION("Pertanyaan", StatusOwner),
    REPORT("Laporan", StatusWorking),
    DECISION("Keputusan", StatusDone)
}

/** One agent-channel message, as listed in the Main Room (v0.6.6). */
data class AgentMessage(
    val id: String,
    val fromId: String,
    val toId: String,
    val kind: MessageKind,
    val body: String,
    val time: String
)

/** One owner<->agent chat conversation row in the Ruang tab (v0.6.12). */
data class ChatConversation(
    val agentId: String,
    val lastBody: String,
    val lastFromOwner: Boolean,
    val lastAtMs: Long,
    val unread: Int
)

/** One message in an owner<->agent chat thread (Ruang, v0.6.12). */
data class ChatMessage(
    val id: String,
    val fromOwner: Boolean,
    val body: String,
    val atMs: Long,
    val read: Boolean
)

data class Approval(
    val id: String,
    val title: String,
    val source: String,   // which account/agent waits for the owner
    val time: String
)

data class ResultItem(
    val id: String,
    val title: String,
    val durationSec: Int,
    val finishedAt: String
)

/** One segment's block inside a script version (blueprint §A). */
data class ScriptBlock(
    val index: Int,
    val narration: String,
    val visual: String,
    val onScreenText: String
)

/** A full script version: flowing document text plus per-segment blocks. */
data class ScriptDoc(
    val version: Int,
    val locked: Boolean,
    val createdBy: String,
    val content: String,
    val blocks: List<ScriptBlock>
)

data class ScriptVersionMeta(
    val version: Int,
    val locked: Boolean,
    val createdBy: String,
    val createdAtLabel: String
)

data class AttentionItem(
    val id: String,
    val title: String,
    val actionLabel: String
)

data class SystemStatus(
    val agentsActive: Int,
    val agentsTotal: Int,
    val patrolActive: Boolean,
    val workersQuotaPercent: Int,
    val r2QuotaPercent: Int
)
