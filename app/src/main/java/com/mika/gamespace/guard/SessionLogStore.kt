package com.mika.gamespace.guard

import android.content.Context
import com.mika.gamespace.data.SessionLog
import com.mika.gamespace.data.SessionSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Persists gaming session telemetry logs (temp, RAM, battery, charging, warnings)
 * locally in filesDir/session_logs/, keeping the newest 20 sessions.
 */
object SessionLogStore {

    private const val DIR_NAME = "session_logs"
    private const val MAX_SESSIONS = 20

    private fun logsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun saveSession(context: Context, log: SessionLog) = withContext(Dispatchers.IO) {
        if (log.samples.isEmpty()) return@withContext
        runCatching {
            val file = File(logsDir(context), "session_${log.startedAtMs}_${log.id.take(6)}.json")
            val json = JSONObject().apply {
                put("id", log.id)
                put("gamePackage", log.gamePackage)
                put("gameLabel", log.gameLabel)
                put("modeName", log.modeName)
                put("startedAtMs", log.startedAtMs)
                put("endedAtMs", log.endedAtMs)
                put("warnings", JSONArray().apply { log.warnings.forEach { put(it) } })
                put("samples", JSONArray().apply {
                    log.samples.forEach { s ->
                        put(JSONObject().apply {
                            put("t", s.timestampMs)
                            put("temp", s.tempC?.toDouble() ?: JSONObject.NULL)
                            put("ram", s.freeRamMb ?: JSONObject.NULL)
                            put("bat", s.batteryPercent ?: JSONObject.NULL)
                            put("chg", s.isCharging)
                            put("th", s.thermalStatus ?: JSONObject.NULL)
                        })
                    }
                })
            }
            file.writeText(json.toString())
            pruneOld(context)
        }
    }

    suspend fun loadAllSessions(context: Context): List<SessionLog> = withContext(Dispatchers.IO) {
        val files = logsDir(context).listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            ?: return@withContext emptyList()

        files.mapNotNull { file ->
            runCatching { parseSession(file.readText()) }.getOrNull()
        }
    }

    suspend fun deleteAllSessions(context: Context) = withContext(Dispatchers.IO) {
        logsDir(context).listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun newId(): String = UUID.randomUUID().toString()

    private fun pruneOld(context: Context) {
        val files = logsDir(context).listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        if (files.size > MAX_SESSIONS) {
            files.drop(MAX_SESSIONS).forEach { runCatching { it.delete() } }
        }
    }

    private fun parseSession(raw: String): SessionLog {
        val obj = JSONObject(raw)
        val warningsArr = obj.optJSONArray("warnings") ?: JSONArray()
        val warnings = buildList {
            for (i in 0 until warningsArr.length()) {
                warningsArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
        val samplesArr = obj.optJSONArray("samples") ?: JSONArray()
        val samples = buildList {
            for (i in 0 until samplesArr.length()) {
                val s = samplesArr.getJSONObject(i)
                add(
                    SessionSample(
                        timestampMs = s.optLong("t"),
                        tempC = if (s.isNull("temp")) null else s.optDouble("temp").toFloat(),
                        freeRamMb = if (s.isNull("ram")) null else s.optLong("ram"),
                        batteryPercent = if (s.isNull("bat")) null else s.optInt("bat"),
                        isCharging = s.optBoolean("chg", false),
                        thermalStatus = if (s.isNull("th")) null else s.optInt("th")
                    )
                )
            }
        }
        return SessionLog(
            id = obj.optString("id"),
            gamePackage = obj.optString("gamePackage"),
            gameLabel = obj.optString("gameLabel"),
            modeName = obj.optString("modeName", "Balanced"),
            startedAtMs = obj.optLong("startedAtMs"),
            endedAtMs = obj.optLong("endedAtMs"),
            warnings = warnings,
            samples = samples
        )
    }
}
