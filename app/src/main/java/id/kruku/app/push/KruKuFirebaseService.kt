package id.kruku.app.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import id.kruku.app.MainActivity
import id.kruku.app.data.worker.ConnectionStore
import id.kruku.app.data.worker.KruKuApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Push notifications via Firebase Cloud Messaging (v0.6.5, replacing the
 * ntfy foreground-service monitor at the owner's request). Google's
 * servers hold the connection to the phone, so alerts arrive even when
 * the app is closed or killed — no service of ours stays awake.
 *
 * The backend sends a notification payload: with the app in the
 * background the system displays it directly (tapping opens the app);
 * in the foreground [onMessageReceived] displays it manually. Token
 * rotations are re-registered with the backend whenever the owner has
 * push switched on.
 */
class KruKuFirebaseService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_PUSH_ENABLED, false)) return
        val api = KruKuApi(ConnectionStore(applicationContext))
        CoroutineScope(Dispatchers.IO).launch {
            api.post("/owner/push/register", JSONObject().put("token", token))
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: "KruKu"
        val body = message.notification?.body ?: message.data["body"] ?: return
        showNotification(title, body)
    }

    private fun showNotification(title: String, body: String) {
        ensureChannels(this)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(body.hashCode(), notification)
    }

    companion object {
        const val CHANNEL_ALERTS = "kruku_alerts"
        private const val PREFS = "kruku_settings"
        private const val KEY_PUSH_ENABLED = "push_enabled"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ALERTS) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ALERTS,
                        "Pemberitahuan KruKu",
                        NotificationManager.IMPORTANCE_HIGH
                    )
                )
            }
        }
    }
}
