package com.mika.gamespace

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Build
import android.os.Process
import com.mika.gamespace.data.AppLibraryLoader
import com.mika.gamespace.profile.ProfileStateManager
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

class MikaApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Reuse TLS connections across AI chat & cloud TTS calls for lower latency.
        System.setProperty("http.keepAlive", "true")
        System.setProperty("http.maxConnections", "6")
        // Recover settings if previous run crashed or was Force Stopped mid-session.
        runCatching { ProfileStateManager.restorePreviousSettings(this) }
        // Fast one-time SoC/RAM-aware defaults (never blocks main thread or removes features).
        runCatching { com.mika.gamespace.data.MikaAutoOptimizer.ensureInitialDefaults(this) }
        installCrashHandler()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            AppLibraryLoader.trimCache(evictAll = true)
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            AppLibraryLoader.trimCache(evictAll = false)
        }
    }

    private fun installCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            // Best-effort synchronous restore of DND / brightness before killing process
            runCatching { ProfileStateManager.restorePreviousSettings(this) }
            try {
                val report = buildCrashReport(thread.name, throwable)
                val intent = Intent(this, CrashActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra(CrashActivity.EXTRA_CRASH_LOG, report)
                }
                startActivity(intent)
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } catch (_: Throwable) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun buildCrashReport(threadName: String, throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        return buildString {
            appendLine("Mika Game Space Crash Log")
            appendLine("Time: $time")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $threadName")
            appendLine()
            appendLine(sw.toString())
        }
    }
}
