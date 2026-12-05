package id.kruku.app.data.worker

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Realtime chat socket (v0.6.13): holds the owner's WebSocket to the
 * backend hub (`GET /ws/owner`). Every incoming `chat_message` event bumps
 * the [RefreshBus], so the open chat thread and the conversation list
 * refetch immediately instead of waiting for the 20 s polling beat.
 *
 * The socket is an accelerator, never a dependency: while it is down the
 * app silently keeps polling, and FCM push still covers a closed app.
 * Reconnects use exponential backoff (5 s → 60 s cap); the connection is
 * (re)attempted whenever the owner key appears or changes.
 */
class ChatSocket(
    private val store: ConnectionStore,
    private val bus: RefreshBus,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    @Volatile private var socket: WebSocket? = null
    @Volatile private var connecting = false
    private var backoffMs = 5_000L

    fun start() {
        scope.launch {
            store.keyFlow.collect { key ->
                if (!key.isNullOrBlank()) connect()
            }
        }
    }

    @Synchronized
    private fun connect() {
        if (socket != null || connecting) return
        val key = store.currentKey() ?: return
        connecting = true
        val url = KRUKU_BACKEND_URL.replace("https://", "wss://") + "/ws/owner"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $key")
            .build()
        socket = client.newWebSocket(request, listener)
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            connecting = false
            backoffMs = 5_000L
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val kind = runCatching { JSONObject(text).optString("kind") }.getOrNull()
            if (kind == "chat_message") bus.bump()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            scheduleReconnect()
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            scheduleReconnect()
        }
    }

    @Synchronized
    private fun scheduleReconnect() {
        socket = null
        connecting = false
        val wait = backoffMs
        backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
        scope.launch {
            delay(wait)
            connect()
        }
    }
}
