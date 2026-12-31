package com.mika.gamespace.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.mika.gamespace.data.GameSpaceRepository

/**
 * Tiny translucent Activity that asks Android's fresh per-session MediaProjection consent
 * (mandatory on Android 14) and immediately forwards the token to ScreenCaptureService.
 */
class ScreenCaptureActivity : ComponentActivity() {

    private var mode: String = MODE_SCREENSHOT

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            when (mode) {
                MODE_RECORDING -> ScreenCaptureService.startRecording(this, result.resultCode, data)
                MODE_WATCHER -> ScreenCaptureService.startWatcher(this, result.resultCode, data)
                MODE_COMMENTARY -> ScreenCaptureService.startCommentary(this, result.resultCode, data)
                else -> ScreenCaptureService.startScreenshot(this, result.resultCode, data)
            }
        } else {
            if (mode == MODE_COMMENTARY || mode == MODE_WATCHER) {
                com.mika.gamespace.mika.MikaMemoryStore.get(this).setCommentaryEnabled(false)
            }
            GameSpaceRepository.get(this).setLatestCaptureNotice("Screen capture cancelled.")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_SCREENSHOT

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm == null) {
            GameSpaceRepository.get(this).setLatestCaptureNotice("Screen capture unavailable.")
            finish()
            return
        }
        runCatching {
            captureLauncher.launch(mpm.createScreenCaptureIntent())
        }.onFailure {
            GameSpaceRepository.get(this).setLatestCaptureNotice("Screen capture failed to start.")
            finish()
        }
    }

    companion object {
        const val EXTRA_MODE = "extra_capture_mode"
        const val MODE_SCREENSHOT = "screenshot"
        const val MODE_RECORDING = "recording"
        const val MODE_COMMENTARY = "commentary"
        const val MODE_WATCHER = "watcher"

        fun launch(context: Context, mode: String) {
            val intent = Intent(context, ScreenCaptureActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(EXTRA_MODE, mode)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
