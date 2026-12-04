package id.kruku.app

import android.app.Application
import id.kruku.app.push.KruKuFirebaseService
import java.io.File

/**
 * Installs the crash-trace recorder as early as possible (before any
 * activity or composition runs) so a failing sideloaded build can show
 * WHAT failed on its next open instead of dying silently.
 */
class KruKuApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The FCM alert channel must exist before the system displays a
        // notification for a message that arrives with the app killed.
        KruKuFirebaseService.ensureChannels(this)
        val crashFile = File(filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile.writeText(error.stackTraceToString()) }
            previous?.uncaughtException(thread, error)
        }
    }
}
