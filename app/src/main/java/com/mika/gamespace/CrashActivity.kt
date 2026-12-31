package com.mika.gamespace

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Plain Android Views crash viewer running in an isolated `:crash` process so startup errors
 * (even inside Compose initialization) always display a readable, copyable log.
 */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val strings = com.mika.gamespace.data.AppLanguageStore.stringsFor(
            com.mika.gamespace.data.AppLanguageStore.load(this)
        )
        val rawLog = intent?.getStringExtra(EXTRA_CRASH_LOG)
            ?.take(MAX_LOG_CHARS)
            ?: "Unknown error occurred during startup."
        val crashLog = com.mika.gamespace.data.CrashReportStore.redactSecrets(rawLog)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111316"))
            val pad = dp(20)
            setPadding(pad, dp(40), pad, dp(24))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val title = TextView(this).apply {
            text = strings.crashActivityTitle
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }

        val subtitle = TextView(this).apply {
            text = strings.crashActivitySubtitle
            textSize = 14f
            setTextColor(Color.parseColor("#B0B8C2"))
            setPadding(0, dp(8), 0, dp(16))
        }

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1C2026"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#323842"))
            }
            val p = dp(14)
            setPadding(p, p, p, p)
        }

        val logText = TextView(this).apply {
            text = crashLog
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#E5E9F0"))
            setTextIsSelectable(true)
        }
        scrollView.addView(logText)

        val reportRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        }

        val githubBtn = Button(this).apply {
            text = strings.crashActivityGithub
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#00E639"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val summary = crashLog.lineSequence()
                    .firstOrNull { it.contains("Exception") || it.contains("Error") }
                    ?.trim()
                    ?.take(60)
                    ?: "App crash"
                val opened = com.mika.gamespace.data.CrashReportStore.openGitHubIssue(
                    context = this@CrashActivity,
                    title = "[Crash] $summary",
                    body = "```\n${crashLog.take(3000)}\n```"
                )
                if (!opened) {
                    com.mika.gamespace.data.CrashReportStore.copyToClipboard(this@CrashActivity, "Mika Crash Log", crashLog)
                    Toast.makeText(this@CrashActivity, strings.feedbackNoBrowser, Toast.LENGTH_SHORT).show()
                }
            }
        }

        val shareBtn = Button(this).apply {
            text = strings.crashActivityShare
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A3038"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                com.mika.gamespace.data.CrashReportStore.shareTextReport(
                    context = this@CrashActivity,
                    subject = "Mika Game Space Crash Log",
                    body = crashLog
                )
            }
        }

        reportRow.addView(githubBtn)
        reportRow.addView(shareBtn)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }

        val copyBtn = Button(this).apply {
            text = strings.crashActivityCopy
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#232830"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Mika Crash Log", crashLog))
                Toast.makeText(this@CrashActivity, strings.feedbackCopied, Toast.LENGTH_SHORT).show()
            }
        }

        val restartBtn = Button(this).apply {
            text = strings.crashActivityRestart
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#232830"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                val restartIntent = Intent(this@CrashActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(restartIntent)
                finish()
            }
        }

        buttonRow.addView(copyBtn)
        buttonRow.addView(restartBtn)

        root.addView(title)
        root.addView(subtitle)
        root.addView(scrollView)
        root.addView(reportRow)
        root.addView(buttonRow)
        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_CRASH_LOG = "extra_crash_log"
        private const val MAX_LOG_CHARS = 32_000
    }
}
