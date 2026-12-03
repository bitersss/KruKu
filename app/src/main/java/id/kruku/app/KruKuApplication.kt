package id.kruku.app

import android.app.Application
import java.io.File

/**
 * Installs the crash-trace recorder as early as possible (before any
 * activity or composition runs) so a failing sideloaded build can show
 * WHAT failed on its next open instead of dying silently.
 */
class KruKuApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val crashFile = File(filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile.writeText(error.stackTraceToString()) }
            previous?.uncaughtException(thread, error)
        }
    }
}
