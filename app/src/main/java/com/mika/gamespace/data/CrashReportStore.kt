package com.mika.gamespace.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.mika.gamespace.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Transparent, local-only crash log store & user-initiated feedback helper.
 *
 * Privacy guarantee:
 * - Zero silent background uploads or hidden device/usage analytics.
 * - Crash reports stay strictly in private app storage (`filesDir/crash_reports.json`).
 * - Redacts API-key-like tokens before saving or sharing.
 * - Reports leave the device ONLY when the user explicitly taps GitHub Issue / Share / Copy.
 */
data class CrashRecord(
    val id: Long,
    val timestampMs: Long,
    val summary: String,
    val log: String,
    val seen: Boolean
)

object CrashReportStore {
    const val GITHUB_REPO_ISSUES_URL =
        "https://github.com/kesarwaniharshit67-dot/mika-game-space/issues/new"
    private const val FILE_NAME = "crash_reports.json"
    private const val MAX_RECORDS = 5
    private const val MAX_LOG_CHARS = 12_000
    private const val MAX_URL_CHARS = 5_800

    private val SECRET_PATTERNS = listOf(
        Regex("""AIza[0-9A-Za-z_\-]{15,}"""),
        Regex("""sk-[0-9A-Za-z_\-]{12,}"""),
        Regex("""Bearer\s+[0-9A-Za-z._~+/=\-]{12,}""", RegexOption.IGNORE_CASE),
        Regex("""([?&](?:key|api_key|token)=)[0-9A-Za-z_\-]{10,}""", RegexOption.IGNORE_CASE)
    )

    fun redactSecrets(input: String): String {
        var out = input
        out = SECRET_PATTERNS[0].replace(out, "[REDACTED_KEY]")
        out = SECRET_PATTERNS[1].replace(out, "[REDACTED_KEY]")
        out = SECRET_PATTERNS[2].replace(out, "Bearer [REDACTED]")
        out = SECRET_PATTERNS[3].replace(out) { m -> "${m.groupValues[1]}[REDACTED]" }
        return out
    }

    fun saveCrash(context: Context, rawReport: String) {
        runCatching {
            val clean = redactSecrets(rawReport).take(MAX_LOG_CHARS)
            val summary = clean.lineSequence()
                .firstOrNull { it.contains("Exception") || it.contains("Error") }
                ?.trim()
                ?.take(140)
                ?: "Unexpected crash"
            val now = System.currentTimeMillis()
            val arr = readJsonArray(context)
            val updated = JSONArray()
            updated.put(
                JSONObject().apply {
                    put("id", now)
                    put("timestampMs", now)
                    put("summary", summary)
                    put("log", clean)
                    put("seen", false)
                }
            )
            for (i in 0 until arr.length()) {
                if (updated.length() >= MAX_RECORDS) break
                val item = arr.optJSONObject(i) ?: continue
                updated.put(item)
            }
            reportFile(context).writeText(updated.toString(), StandardCharsets.UTF_8)
        }
    }

    fun loadAll(context: Context): List<CrashRecord> {
        val arr = readJsonArray(context)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    CrashRecord(
                        id = obj.optLong("id", 0L),
                        timestampMs = obj.optLong("timestampMs", 0L),
                        summary = obj.optString("summary", "Unexpected crash"),
                        log = obj.optString("log", ""),
                        seen = obj.optBoolean("seen", true)
                    )
                )
            }
        }
    }

    fun getLatestUnseen(context: Context): CrashRecord? =
        loadAll(context).firstOrNull { !it.seen }

    fun markSeen(context: Context, id: Long) {
        runCatching {
            val arr = readJsonArray(context)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optLong("id", -1L) == id) {
                    obj.put("seen", true)
                }
            }
            reportFile(context).writeText(arr.toString(), StandardCharsets.UTF_8)
        }
    }

    fun clearAll(context: Context) {
        runCatching {
            val f = reportFile(context)
            if (f.exists()) f.delete()
        }
    }

    /** Non-personal device diagnostics only (shown verbatim in preview before user sends). */
    fun buildDeviceSummary(context: Context): String = runCatching {
        val info = DeviceCapabilities.get(context)
        val fallbacks = MikaAutoOptimizer.runtimeFallbacks.value
        buildString {
            appendLine("App: Mika Game Space v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("SoC: ${info.socLabel} | Cores: ${info.cpuCores} | ABI: ${info.primaryAbi}")
            appendLine("RAM: ${info.ramLabel} | Tier: ${info.tier.label}")
            appendLine("Max Hz: ${info.maxDisplayHz} | GLES: ${info.glEsVersion} | WebView: ${info.supportsWebView3d}")
            if (fallbacks.isNotEmpty()) {
                appendLine("Active fallbacks: ${fallbacks.entries.joinToString { "${it.key}=${it.value}" }}")
            }
        }.trim()
    }.getOrElse {
        buildString {
            appendLine("App: Mika Game Space v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        }.trim()
    }

    fun buildGitHubIssueUrl(
        title: String,
        body: String,
        template: String = "bug_report.yml"
    ): String {
        val safeTitle = redactSecrets(title).take(120)
        val encTemplate = encode(template)
        val encTitle = encode(safeTitle)
        var bodyCandidate = redactSecrets(body)
        var url = "$GITHUB_REPO_ISSUES_URL?template=$encTemplate&title=$encTitle&body=${encode(bodyCandidate)}"
        while (url.length > MAX_URL_CHARS && bodyCandidate.length > 200) {
            bodyCandidate = bodyCandidate.take((bodyCandidate.length * 0.72).toInt()) + "\n\n...(truncated for URL length)"
            url = "$GITHUB_REPO_ISSUES_URL?template=$encTemplate&title=$encTitle&body=${encode(bodyCandidate)}"
        }
        return url
    }

    fun openGitHubIssue(
        context: Context,
        title: String,
        body: String,
        template: String = "bug_report.yml"
    ): Boolean {
        val url = buildGitHubIssueUrl(title, body, template)
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareTextReport(context: Context, subject: String, body: String): Boolean {
        val safeBody = redactSecrets(body)
        return runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, safeBody)
            }
            val chooser = Intent.createChooser(send, subject).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            cm.setPrimaryClip(ClipData.newPlainText(label, redactSecrets(text)))
        }
    }

    private fun reportFile(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)

    private fun readJsonArray(context: Context): JSONArray = runCatching {
        val f = reportFile(context)
        if (!f.exists()) return@runCatching JSONArray()
        JSONArray(f.readText(StandardCharsets.UTF_8))
    }.getOrElse { JSONArray() }

    private fun encode(s: String): String =
        URLEncoder.encode(s, StandardCharsets.UTF_8.name())
}
