package com.mika.gamespace.data

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.util.Locale

@Immutable
data class GameGraphicsAdvice(
    val gameFamily: String,
    val quality: String,
    val fpsTarget: String,
    val shadowsAa: String,
    val batteryLoad: String,
    val note: String
)

@Immutable
data class SensitivityNote(
    val general: String = "--",
    val redDot: String = "--",
    val scope2x: String = "--",
    val scope4x: String = "--",
    val gyro: String = "--"
)

/**
 * Safe, ban-free recommended in-game graphics guide mapped to OG DeviceTier.
 * NEVER edits Android/data game files or configs.
 */
object GraphicsGuideCatalog {

    fun guideFor(packageName: String, label: String, tier: DeviceTier): GameGraphicsAdvice {
        val normalized = when (tier) {
            DeviceTier.ULTRA_LOW, DeviceTier.ENTRY -> 0
            DeviceTier.MID -> 1
            DeviceTier.HIGH -> 2
        }
        val blob = "$packageName $label".lowercase(Locale.ROOT)
        return when {
            "freefire" in blob || "free fire" in blob -> when (normalized) {
                0 -> GameGraphicsAdvice("Free Fire / MAX", "Smooth / Standard", "High (60)", "Off / Off", "Low–Mid", "Entry GPU par Smooth + High FPS sabse crisp lag-free feel deta hai.")
                1 -> GameGraphicsAdvice("Free Fire / MAX", "Standard / Ultra", "High (60)", "Low / Off", "Mid", "Rank push mein battery aur heat kam rakhne ke liye Shadows Low rakho.")
                else -> GameGraphicsAdvice("Free Fire / MAX", "Ultra / MAX", "High / Max", "On / On", "Mid–High", "Phone 42°C cross kare to Shadows OFF kar dena.")
            }
            "pubg.imobile" in blob || "bgmi" in blob -> when (normalized) {
                0 -> GameGraphicsAdvice("BGMI", "Smooth", "Ultra / Extreme (40–60)", "Off / Close", "Mid", "Smooth + highest official FPS se aim tracking stable rehti hai.")
                1 -> GameGraphicsAdvice("BGMI", "Smooth / Balanced", "Extreme (60)", "Off / Close", "Mid", "Colorful style in-game spotting clear banata hai; HDR avoid karo.")
                else -> GameGraphicsAdvice("BGMI", "Smooth / HDR", "90 / 120 (if official)", "Low / 2x", "High", "Sirf official in-game FPS toggle use karo — GFX tools ban la sakte hain.")
            }
            "pubg" in blob || "tencent.ig" in blob -> when (normalized) {
                0 -> GameGraphicsAdvice("PUBG Mobile", "Smooth", "Ultra / Extreme", "Off / Close", "Mid", "Auto-adjust graphics OFF rakhne se sudden stutter kam hota hai.")
                1 -> GameGraphicsAdvice("PUBG Mobile", "Smooth", "Extreme (60)", "Off / Close", "Mid", "Balanced FPS + Colorful style best clarity deta hai.")
                else -> GameGraphicsAdvice("PUBG Mobile", "Smooth / HD", "90 / 120 (if official)", "Low / 2x", "High", "42°C+ hone par break ya brightness slightly down karo.")
            }
            "callofduty" in blob || "codm" in blob -> when (normalized) {
                0 -> GameGraphicsAdvice("COD Mobile", "Low / Medium", "High / Max", "Off / Off", "Mid", "Real-time Shadows aur Depth of Field OFF rakho.")
                1 -> GameGraphicsAdvice("COD Mobile", "Medium / High", "Max", "Off / Off", "Mid", "Update ke baad in-game Shader Preload run karna.")
                else -> GameGraphicsAdvice("COD Mobile", "High / Very High", "Ultra (if official)", "On / On", "Mid–High", "Long BR matches mein Medium shadows cooler rehte hain.")
            }
            "genshin" in blob || "hoyoverse" in blob || "wuthering" in blob -> when (normalized) {
                0 -> GameGraphicsAdvice("Open World RPG", "Lowest / Low", "30 (stable)", "Lowest / Off", "High", "Entry GPU par 30 FPS lock thermal throttle rokta hai.")
                1 -> GameGraphicsAdvice("Open World RPG", "Low / Medium", "30–45", "Low / Off", "High", "Render Resolution pehle Low/Medium rakhna best impact deta hai.")
                else -> GameGraphicsAdvice("Open World RPG", "Medium / High", "60", "Medium / TAA", "High", "High heat par 45 FPS target choose karo.")
            }
            else -> when (normalized) {
                0 -> GameGraphicsAdvice("General Game", "Low / Smooth", "60 (if official)", "Off / Off", "Low–Mid", "Stable frame rate > ultra effects on entry GPUs.")
                1 -> GameGraphicsAdvice("General Game", "Medium", "60", "Low / Off", "Mid", "Textures medium rakhne se RAM pressure kam hota hai.")
                else -> GameGraphicsAdvice("General Game", "High", "90–120 (if official)", "Medium / On", "Mid–High", "Heat 42°C+ par settings ek step down karo.")
            }
        }
    }

    fun defaultSensitivity(packageName: String, label: String): SensitivityNote {
        val blob = "$packageName $label".lowercase(Locale.ROOT)
        return when {
            "freefire" in blob || "free fire" in blob -> SensitivityNote("95", "90", "82", "70", "0")
            "bgmi" in blob || "pubg" in blob -> SensitivityNote("100", "60", "28", "18", "300")
            "callofduty" in blob || "codm" in blob -> SensitivityNote("85", "65", "50", "42", "120")
            else -> SensitivityNote("90", "75", "55", "35", "0")
        }
    }

    /** Safely extracts an integer within [0, max] from saved note text (handles "--" or ranges). */
    fun parseSensValue(raw: String, max: Int, fallback: Int): Int {
        val match = Regex("""\d+""").find(raw)
        val parsed = match?.value?.toIntOrNull() ?: fallback
        return parsed.coerceIn(0, max)
    }
}

/** Local offline storage for per-game personal sensitivity notebooks (never touches game files). */
object SensitivityNotesStore {
    private const val PREFS_NAME = "mika_sensitivity_notes"
    private const val KEY_MAP = "sens_map_json"

    fun load(context: Context, packageName: String, label: String): SensitivityNote {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_MAP, null) ?: return GraphicsGuideCatalog.defaultSensitivity(packageName, label)
        return runCatching {
            val root = JSONObject(raw)
            val obj = root.optJSONObject(packageName)
                ?: return@runCatching GraphicsGuideCatalog.defaultSensitivity(packageName, label)
            SensitivityNote(
                general = obj.optString("general", "--"),
                redDot = obj.optString("redDot", "--"),
                scope2x = obj.optString("scope2x", "--"),
                scope4x = obj.optString("scope4x", "--"),
                gyro = obj.optString("gyro", "--")
            )
        }.getOrElse { GraphicsGuideCatalog.defaultSensitivity(packageName, label) }
    }

    fun save(context: Context, packageName: String, note: SensitivityNote) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching { JSONObject(prefs.getString(KEY_MAP, "{}") ?: "{}") }.getOrDefault(JSONObject())
        root.put(
            packageName,
            JSONObject().apply {
                put("general", note.general.trim().ifBlank { "--" })
                put("redDot", note.redDot.trim().ifBlank { "--" })
                put("scope2x", note.scope2x.trim().ifBlank { "--" })
                put("scope4x", note.scope4x.trim().ifBlank { "--" })
                put("gyro", note.gyro.trim().ifBlank { "--" })
            }
        )
        prefs.edit().putString(KEY_MAP, root.toString()).apply()
    }
}
