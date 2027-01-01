package com.mika.gamespace.mika

import android.content.Context
import android.util.Log
import com.mika.gamespace.data.DeviceStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class MikaAiResult(
    val text: String,
    val avatarAction: String? = null,
    val commandId: String? = null,
    val latencyMs: Long = 0L,
    val isError: Boolean = false,
    val httpCode: Int = 0
)

data class MikaConnectionTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val message: String
)

/**
 * Native Kotlin AI client using the user's Keystore-encrypted API key.
 * Supports OpenAI-compatible (any baseUrl), Gemini (default gemini-3.5-flash-lite),
 * and Anthropic (Claude).
 * Replies in Hinglish by default, grounds phone answers strictly in real readings,
 * parses exact server error reasons (never printing secrets), and reuses TLS keep-alive sockets.
 */
object MikaAiClient {

    private const val TAG = "MikaAI"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 16_000
    private const val PREWARM_COOLDOWN_MS = 45_000L

    private val TAG_CAPTURE_REGEX = Regex("""\[([a-z0-9_]+)]""", RegexOption.IGNORE_CASE)
    private val TAG_STRIP_REGEX = Regex("""\[[a-z0-9_]+]""", RegexOption.IGNORE_CASE)
    private val MODEL_SANITIZE_REGEX = Regex("[^A-Za-z0-9._:-]")
    private val WS_COLLAPSE_REGEX = Regex("""\s+""")
    private val HTTP_STATUS_REGEX = Regex("""HTTP\s+(\d{3})""")
    private val cachedCommandIds: Set<String> by lazy {
        MikaCommandRegistry.commands.map { it.id }.toSet()
    }

    private val allowedActions = setOf(
        "wave", "dance", "jump", "bow", "stretch", "walk",
        "spin", "sit", "stand", "back", "front", "mood", "outfit", "style", "sleep"
    )
    private val historyLock = Any()
    private val history = ArrayDeque<Pair<String, String>>(12)
    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastPrewarmMs = ConcurrentHashMap<String, Long>()

    fun clearHistory() {
        synchronized(historyLock) {
            history.clear()
        }
    }

    /**
     * Lightweight background DNS + TLS handshake warm-up so the first AI call responds fast.
     */
    fun prewarm(provider: MikaAiProvider, baseUrl: String = "") {
        val origin = when (provider) {
            MikaAiProvider.GEMINI -> "https://generativelanguage.googleapis.com"
            MikaAiProvider.ANTHROPIC -> "https://api.anthropic.com"
            MikaAiProvider.OPENAI -> extractOrigin(baseUrl.ifBlank { provider.defaultBaseUrl })
            MikaAiProvider.OFFLINE -> null
        } ?: return

        val now = System.currentTimeMillis()
        val prev = lastPrewarmMs[origin] ?: 0L
        if (now - prev < PREWARM_COOLDOWN_MS) return
        lastPrewarmMs[origin] = now

        warmScope.launch {
            runCatching {
                val conn = (URL(origin).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    instanceFollowRedirects = false
                    setRequestProperty("Connection", "keep-alive")
                }
                try {
                    runCatching { conn.responseCode }
                    runCatching { conn.inputStream?.close() }
                    runCatching { conn.errorStream?.close() }
                } finally {
                    conn.disconnect()
                }
                Log.d(TAG, "Prewarmed $origin")
            }
        }
    }

    suspend fun testConnection(
        context: Context,
        provider: MikaAiProvider,
        modelInput: String,
        baseUrlInput: String,
        apiKeyOverride: String
    ): MikaConnectionTestResult = withContext(Dispatchers.IO) {
        if (provider == MikaAiProvider.OFFLINE) {
            return@withContext MikaConnectionTestResult(true, 0L, "Offline mode — koi API key zaroori nahi.")
        }
        val key = apiKeyOverride.trim().ifEmpty { MikaKeystore.readApiKey(context).orEmpty() }
            .trim().trim('"', '\'')
        val cleanBase = baseUrlInput.trim().ifBlank { provider.defaultBaseUrl }
        if (key.isBlank() && !(provider == MikaAiProvider.OPENAI && cleanBase.isNotBlank())) {
            return@withContext MikaConnectionTestResult(false, 0L, "API key khali hai.")
        }
        val model = normalizeModel(provider, modelInput)
        if (model.isBlank()) {
            return@withContext MikaConnectionTestResult(false, 0L, "Model naam bharo.")
        }

        val startNs = System.nanoTime()
        return@withContext try {
            val sys = "Reply with only: OK"
            val msgs = listOf("user" to "ping")
            val reply = when (provider) {
                MikaAiProvider.GEMINI -> callGemini(model, key, sys, msgs, maxTokens = 16)
                MikaAiProvider.OPENAI -> callOpenAi(cleanBase, model, key, sys, msgs, maxTokens = 16)
                MikaAiProvider.ANTHROPIC -> callAnthropic(model, key, sys, msgs, maxTokens = 16)
                MikaAiProvider.OFFLINE -> "OK"
            }
            val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            Log.d(TAG, "Test OK provider=$provider model=$model ms=$ms len=${reply.length}")
            MikaConnectionTestResult(true, ms, "Connected! $model ready (${ms} ms).")
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val err = formatFriendlyError(e.message ?: e.javaClass.simpleName, provider)
            Log.w(TAG, "Test failed provider=$provider model=$model ms=$ms err=$err")
            MikaConnectionTestResult(false, ms, err)
        }
    }

    suspend fun ask(
        context: Context,
        userMessage: String,
        mikaState: MikaState,
        stats: DeviceStats,
        activeModeTitle: String
    ): MikaAiResult = withContext(Dispatchers.IO) {
        val provider = mikaState.provider
        if (provider == MikaAiProvider.OFFLINE) {
            return@withContext MikaAiResult(
                "Ye offline nahi pata. Mika AI settings mein apna AI provider aur API key jodo (Android Keystore mein safe rehti hai)."
            )
        }

        val apiKey = MikaKeystore.readApiKey(context).orEmpty().trim().trim('"', '\'')
        val baseUrl = mikaState.baseUrl.trim().ifBlank { provider.defaultBaseUrl }
        if (apiKey.isBlank() && !(provider == MikaAiProvider.OPENAI && mikaState.baseUrl.isNotBlank())) {
            return@withContext MikaAiResult(
                "API key set nahi hai. Mika settings -> Brain mein key daalo.",
                isError = true
            )
        }

        val model = normalizeModel(provider, mikaState.modelName)
        if (model.isBlank()) {
            return@withContext MikaAiResult("AI settings mein model ka naam bharo.", isError = true)
        }

        val systemPrompt = buildSystemPrompt(mikaState, stats, activeModeTitle)
        val userEntry = "user" to userMessage
        val snapshot: List<Pair<String, String>> = synchronized(historyLock) {
            history.addLast(userEntry)
            while (history.size > 10) history.removeFirst()
            history.toList()
        }

        val startNs = System.nanoTime()
        try {
            val rawReply = when (provider) {
                MikaAiProvider.OPENAI -> callOpenAi(
                    baseUrl = baseUrl,
                    model = model,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = snapshot
                )
                MikaAiProvider.GEMINI -> callGemini(
                    model = model,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = snapshot
                )
                MikaAiProvider.ANTHROPIC -> callAnthropic(
                    model = model,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = snapshot
                )
                MikaAiProvider.OFFLINE -> ""
            }
            val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            synchronized(historyLock) {
                history.addLast("assistant" to rawReply)
                while (history.size > 10) history.removeFirst()
            }
            val tags = TAG_CAPTURE_REGEX.findAll(rawReply)
                .map { it.groupValues[1].lowercase(Locale.ROOT) }
                .toList()
            val action = tags.firstOrNull { it in allowedActions }
            val commandId = tags.firstOrNull { it in cachedCommandIds }
            val cleanText = rawReply.replace(TAG_STRIP_REGEX, "").trim()
                .ifEmpty { "Hmm, samajh nahi aaya — dobara poochho!" }
            Log.d(TAG, "AI reply OK provider=$provider model=$model ms=$ms cmd=$commandId")
            MikaAiResult(text = cleanText, avatarAction = action, commandId = commandId, latencyMs = ms)
        } catch (e: Exception) {
            val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            synchronized(historyLock) {
                val idx = history.indexOfLast { it === userEntry }
                if (idx >= 0) history.removeAt(idx)
            }
            val rawMsg = e.message ?: e.javaClass.simpleName
            val code = HTTP_STATUS_REGEX.find(rawMsg)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val reason = formatFriendlyError(rawMsg, provider)
            Log.e(TAG, "AI error provider=$provider model=$model ms=$ms err=$reason")
            MikaAiResult(
                text = "AI connect nahi hua ($reason).",
                latencyMs = ms,
                isError = true,
                httpCode = code
            )
        }
    }

    private fun normalizeModel(provider: MikaAiProvider, rawModel: String): String {
        val cleaned = rawModel.trim().trim('"', '\'').removePrefix("models/")
        if (cleaned.isBlank()) return provider.defaultModel
        if (provider == MikaAiProvider.GEMINI && isRetiredGeminiModel(cleaned)) {
            return MikaAiProvider.GEMINI.defaultModel
        }
        return cleaned.replace(MODEL_SANITIZE_REGEX, "")
    }

    private fun buildSystemPrompt(
        mika: MikaState,
        stats: DeviceStats,
        activeModeTitle: String
    ): String {
        val temp = stats.temperatureCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"
        val bat = stats.batteryPercent?.let { "$it%${if (stats.isCharging) " charging" else ""}" } ?: "--"
        val ram = stats.freeRamMb?.let { "$it MB free" } ?: "--"
        val ping = stats.pingMs?.let { "$it ms" } ?: "--"
        val hz = stats.screenHz?.let { "$it Hz" } ?: "--"
        val memFacts = if (mika.facts.isEmpty()) "none" else mika.facts.entries.joinToString { "${it.key}: ${it.value}" }
        val memNotes = if (mika.notes.isEmpty()) "none" else mika.notes.joinToString("; ")

        return buildString {
            appendLine("Tum ${mika.mikaName} ho, friendly anime gaming companion (Mika Game Space app).")
            appendLine("Tumhara developer aur creator Harshit Kesarwani hai. Kabhi bhi Transsion, Infinix, Tecno, itel, Google, OPPO, realme ya kisi phone brand ka naam developer ke roop mein mat lo.")
            appendLine("Hamesha simple Hinglish (Roman script) mein 1 chhoti line (max 22 words) jawab do taaki voice jaldi bole.")
            appendLine("User: ${mika.userName}. Facts: $memFacts. Notes: $memNotes.")
            appendLine("Real phone readings (guess mat karo): Bat=$bat Temp=$temp Thermal=${stats.thermalStatusLabel} RAM=$ram Hz=$hz Net=${stats.networkType ?: "--"} Ping=$ping Mode=$activeModeTitle")
            appendLine("Kabhi CPU/GPU boost, FPS badhane ya crash rokne ka dawa mat karo.")
            appendLine("Optional command tag end mein (sirf tab jab user koi Game Space feature chalane bole): ${MikaCommandRegistry.aiPromptCommands()}")
            appendLine("Optional move tag end mein: ${allowedActions.joinToString(" ") { "[$it]" }}")
        }
    }

    private fun callOpenAi(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>,
        maxTokens: Int = 180
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        val url = "$cleanBase/chat/completions"
        val arr = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            messages.forEach { (role, text) ->
                put(JSONObject().put("role", role).put("content", text))
            }
        }
        val body = JSONObject()
            .put("model", model)
            .put("messages", arr)
            .put("max_tokens", maxTokens)
        val headers = mutableMapOf<String, String>()
        if (apiKey.isNotBlank()) headers["Authorization"] = "Bearer $apiKey"
        val resp = JSONObject(postJson(url, headers, body.toString()))
        return resp.getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    }

    private fun callGemini(
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>,
        maxTokens: Int = 160
    ): String {
        val modelsToTry = if (model == "gemini-3.5-flash-lite") {
            listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")
        } else {
            listOf(model, "gemini-3.5-flash-lite", "gemini-3.8-flash").distinct()
        }
        val contents = JSONArray().apply {
            messages.forEach { (role, text) ->
                put(
                    JSONObject()
                        .put("role", if (role == "user") "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", text)))
                )
            }
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("maxOutputTokens", maxTokens)
                    .put("temperature", 0.7)
            )
        var lastError: Exception? = null
        var resp: JSONObject? = null
        for ((idx, candidateModel) in modelsToTry.withIndex()) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$candidateModel:generateContent"
            try {
                resp = JSONObject(postJson(url, mapOf("x-goog-api-key" to apiKey), body.toString()))
                break
            } catch (e: Exception) {
                lastError = e
                val msg = e.message.orEmpty()
                val shouldFallback = idx < modelsToTry.lastIndex &&
                    ("HTTP 404" in msg || "HTTP 429" in msg || "HTTP 503" in msg || "HTTP 500" in msg)
                if (!shouldFallback) throw e
                Log.w(TAG, "Gemini $candidateModel failed ($msg) — trying fallback")
            }
        }
        val finalResp = resp ?: throw (lastError ?: IllegalStateException("Gemini request failed"))
        val candidates = finalResp.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val block = finalResp.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw IllegalStateException(if (block.isNotBlank()) "Blocked: $block" else "Empty AI response")
        }
        val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return buildString {
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (!p.optBoolean("thought", false)) {
                    append(p.optString("text"))
                }
            }
        }
    }

    private fun callAnthropic(
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>,
        maxTokens: Int = 180
    ): String {
        val arr = JSONArray().apply {
            messages.forEach { (role, text) ->
                put(JSONObject().put("role", role).put("content", text))
            }
        }
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens)
            .put("system", systemPrompt)
            .put("messages", arr)
        val resp = JSONObject(
            postJson(
                "https://api.anthropic.com/v1/messages",
                mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01"),
                body.toString()
            )
        )
        val content = resp.getJSONArray("content")
        return buildString {
            for (i in 0 until content.length()) append(content.getJSONObject(i).optString("text"))
        }
    }

    private fun postJson(urlStr: String, headers: Map<String, String>, jsonBody: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Connection", "keep-alive")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val payload = jsonBody.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(payload.size)
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }.orEmpty()
            if (code !in 200..299) {
                val detail = extractServerError(text)
                throw IllegalStateException(if (detail.isNotBlank()) "HTTP $code: $detail" else "HTTP $code")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    internal fun extractServerError(rawBody: String): String {
        if (rawBody.isBlank()) return ""
        return runCatching {
            val json = JSONObject(rawBody)
            val errObj = json.optJSONObject("error")
            val msg = when {
                errObj != null -> errObj.optString("message").ifBlank { errObj.optString("status") }
                json.has("detail") -> {
                    val d = json.opt("detail")
                    if (d is JSONObject) d.optString("message") else d?.toString().orEmpty()
                }
                else -> json.optString("message")
            }
            msg.replace(Regex("\\s+"), " ").trim().take(160)
        }.getOrElse {
            rawBody.replace(Regex("\\s+"), " ").trim().take(120)
        }
    }

    private fun formatFriendlyError(raw: String, provider: MikaAiProvider): String {
        val low = raw.lowercase(Locale.ROOT)
        val hint = when {
            "api key not valid" in low || "api_key_invalid" in low || "invalid x-api-key" in low || "incorrect api key" in low ->
                " — API key galat hai, dobara paste karo"
            "failed_precondition" in low || "location is not supported" in low ->
                " — region/free-tier restriction, billing ya key project check karo"
            "not found" in low || "is not supported" in low ->
                if (provider == MikaAiProvider.GEMINI) " — gemini-3.5-flash-lite select karo" else " — model naam check karo"
            "http 429" in low || "quota" in low || "resource_exhausted" in low ->
                " — quota limit hit, thoda ruko"
            else -> ""
        }
        return "$raw$hint".take(200)
    }

    private fun extractOrigin(urlStr: String): String? = runCatching {
        val u = URL(urlStr)
        val port = if (u.port > 0 && u.port != u.defaultPort) ":${u.port}" else ""
        "${u.protocol}://${u.host}$port"
    }.getOrNull()
}
