package id.kruku.app.data.repository

import android.content.Context
import id.kruku.app.data.model.Agent
import id.kruku.app.data.model.AgentMessage
import id.kruku.app.data.model.Approval
import id.kruku.app.data.model.AttentionItem
import id.kruku.app.data.model.Project
import id.kruku.app.data.model.RegisteredAgent
import id.kruku.app.data.model.ReportCard
import id.kruku.app.data.model.ResultItem
import id.kruku.app.data.model.ScriptDoc
import id.kruku.app.data.model.ScriptVersionMeta
import id.kruku.app.data.model.Skill
import id.kruku.app.data.model.SystemStatus
import id.kruku.app.data.model.UsageStatus
import id.kruku.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Data-layer contracts. Screens depend ONLY on these interfaces.
 *
 * Since v0.4.0 they are backed by the Worker implementations in
 * [id.kruku.app.data.worker] (live Cloudflare backend, owner key from
 * Settings). The sample fakes in [id.kruku.app.data.sample] remain only
 * as a reference for the data shapes.
 */
interface ProjectRepository {
    fun observeProjects(): Flow<List<Project>>
    fun observeSystemStatus(): Flow<SystemStatus>
    fun observeAttention(): Flow<List<AttentionItem>>
    fun observeReports(projectId: String): Flow<List<ReportCard>>
    fun observeMessages(projectId: String): Flow<List<AgentMessage>>
    // Mutations report success/failure so the UI can show an error instead
    // of failing silently (audit fix).
    suspend fun requestSegmentRerender(projectId: String, segmentIndex: Int): Boolean
    suspend fun requestSegmentReassign(projectId: String, segmentIndex: Int): Boolean
    suspend fun acceptSegmentAnyway(projectId: String, segmentIndex: Int): Boolean
    suspend fun createProject(
        title: String,
        topic: String,
        brief: String,
        format: String,
        quality: String,
        fps: Int,
        durationSec: Int,
        segmentSec: Int
    ): String
    suspend fun sendCommand(projectId: String, command: String): Boolean
    /** Real Cloudflare usage for today (v0.6.5); null until measured. */
    fun observeUsage(): Flow<UsageStatus?>
    // Script viewer (blueprint §A) + preview player support.
    fun observeScript(projectId: String): Flow<ScriptDoc?>
    suspend fun fetchScriptVersions(projectId: String): List<ScriptVersionMeta>
    suspend fun fetchScriptVersion(projectId: String, version: Int): ScriptDoc?
    suspend fun requestScriptRevision(projectId: String, segmentIndex: Int, note: String): Boolean
    suspend fun segmentStreamUrl(projectId: String, segmentIndex: Int): String?
    suspend fun finalStreamUrl(projectId: String): String?
}

interface AgentRepository {
    fun observeAgents(): Flow<List<Agent>>
    suspend fun revokeToken(agentId: String): Boolean
    suspend fun rotateToken(agentId: String)

    /** Registers a new agent on the backend; null on any failure. */
    suspend fun registerAgent(roleCode: String): RegisteredAgent?

    /** PATCHes registry fields (name, team, skill_version, avatar_kind,
     *  avatar_ref — the backend whitelist). True on success (v0.6.5). */
    suspend fun updateAgent(agentId: String, fields: Map<String, String>): Boolean

    /** Uploads the owner's avatar image for an agent (v0.6.5). */
    suspend fun uploadAvatar(agentId: String, bytes: ByteArray, contentType: String): Boolean

    /** Downloads an agent's uploaded avatar image bytes (v0.6.5). */
    suspend fun fetchAvatarBytes(agentId: String): ByteArray?
}

/** Skill catalog management (v0.6.5, blueprint module C). */
interface SkillRepository {
    fun observeSkills(): Flow<List<Skill>>
    suspend fun saveSkill(roleCode: String, name: String, version: String, notes: String): Boolean
    suspend fun deleteSkill(skillId: String): Boolean
}

interface ApprovalRepository {
    fun observeApprovals(): Flow<List<Approval>>
    fun observeResults(): Flow<List<ResultItem>>
    suspend fun decide(approvalId: String, approved: Boolean): Boolean
}

/** Owner<->agent direct chat — the Ruang tab (v0.6.12, owner's order:
 *  Ruang stands alone as the chat page, one thread per agent). */
interface ChatRepository {
    fun observeConversations(): Flow<List<id.kruku.app.data.model.ChatConversation>>
    fun observeThread(agentId: String): Flow<List<id.kruku.app.data.model.ChatMessage>>
    /** Returns the server message id on success, null on failure. */
    suspend fun sendChat(agentId: String, body: String): String?
}

/** Persisted owner preferences: theme mode + biometric-on-open (§9, §10). */
interface SettingsRepository {
    fun observeThemeMode(): kotlinx.coroutines.flow.StateFlow<ThemeMode>
    fun observeBiometricEnabled(): kotlinx.coroutines.flow.StateFlow<Boolean>
    fun observeAutoLockMinutes(): kotlinx.coroutines.flow.StateFlow<Int>
    fun setThemeMode(mode: ThemeMode)
    fun setBiometricEnabled(enabled: Boolean)
    fun setAutoLockMinutes(minutes: Int)
    // Push notifications via FCM (v0.6.5): on/off only — the device
    // token itself is managed by Firebase and registered with the
    // backend, never stored in plain preferences.
    fun observePushEnabled(): kotlinx.coroutines.flow.StateFlow<Boolean>
    fun setPushEnabled(enabled: Boolean)
}

/**
 * SharedPreferences-backed settings. Deliberately dependency-light for the
 * skeleton; can be swapped for DataStore behind the same interface.
 */
class SharedPrefsSettingsRepository(context: Context) : SettingsRepository {
    private val prefs = context.getSharedPreferences("kruku_settings", Context.MODE_PRIVATE)

    private val themeMode = MutableStateFlow(readThemeMode())
    private val biometric = MutableStateFlow(prefs.getBoolean(KEY_BIOMETRIC, true))
    private val autoLock = MutableStateFlow(prefs.getInt(KEY_AUTOLOCK, 5))
    private val pushEnabled = MutableStateFlow(prefs.getBoolean(KEY_PUSH, false))

    private fun readThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }
            .getOrDefault(ThemeMode.FOLLOW_SYSTEM) // blueprint default

    override fun observeThemeMode(): kotlinx.coroutines.flow.StateFlow<ThemeMode> = themeMode
    override fun observeBiometricEnabled(): kotlinx.coroutines.flow.StateFlow<Boolean> = biometric
    override fun observeAutoLockMinutes(): kotlinx.coroutines.flow.StateFlow<Int> = autoLock

    override fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        themeMode.value = mode
    }

    override fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        biometric.value = enabled
    }

    override fun setAutoLockMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_AUTOLOCK, minutes).apply()
        autoLock.value = minutes
    }

    override fun observePushEnabled(): kotlinx.coroutines.flow.StateFlow<Boolean> = pushEnabled

    override fun setPushEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PUSH, enabled).apply()
        pushEnabled.value = enabled
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_BIOMETRIC = "biometric_on_open"
        const val KEY_AUTOLOCK = "auto_lock_minutes"
        const val KEY_PUSH = "push_enabled"
    }
}
