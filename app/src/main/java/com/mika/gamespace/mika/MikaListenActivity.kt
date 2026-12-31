package com.mika.gamespace.mika

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Translucent push-to-talk speech recognizer activity using en-IN (returns Latin Hinglish script).
 * Works cleanly from both the Mika 3D screen and the in-game floating bubble.
 */
class MikaListenActivity : ComponentActivity() {

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val heard = if (result.resultCode == Activity.RESULT_OK && !matches.isNullOrEmpty()) {
            matches[0]
        } else null
        _lastTranscript.value = heard to System.currentTimeMillis()
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo, ${MikaMemoryStore.get(this@MikaListenActivity).state.value.mikaName} sun rahi hai")
        }
        runCatching {
            speechLauncher.launch(intent)
        }.onFailure {
            _lastError.value = "Voice input unavailable (Google Speech service check karo)."
            finish()
        }
    }

    companion object {
        private val _lastTranscript = MutableStateFlow<Pair<String?, Long>?>(null)
        val lastTranscript: StateFlow<Pair<String?, Long>?> = _lastTranscript.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun consumeTranscript() { _lastTranscript.value = null }
        fun consumeError() { _lastError.value = null }

        fun launch(context: Context) {
            val intent = Intent(context, MikaListenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
