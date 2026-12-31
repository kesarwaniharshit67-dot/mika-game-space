package com.mika.gamespace.data

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

@Immutable
data class GameNoteData(
    val note: String = "",
    val kills: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0
)

/**
 * Local per-game notes and manual Kills / Wins / Losses match counter (RedMagic Game Notes style).
 * Strictly manual tallying — never reads game memory or screen.
 */
class GameNotesStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(loadAll())
    val all: StateFlow<Map<String, GameNoteData>> = _all.asStateFlow()

    fun getFor(packageName: String): GameNoteData = _all.value[packageName] ?: GameNoteData()

    fun updateNote(packageName: String, note: String) {
        mutate(packageName) { it.copy(note = note.take(1500)) }
    }

    fun adjustKills(packageName: String, delta: Int) {
        mutate(packageName) { it.copy(kills = (it.kills + delta).coerceAtLeast(0)) }
    }

    fun adjustWins(packageName: String, delta: Int) {
        mutate(packageName) { it.copy(wins = (it.wins + delta).coerceAtLeast(0)) }
    }

    fun adjustLosses(packageName: String, delta: Int) {
        mutate(packageName) { it.copy(losses = (it.losses + delta).coerceAtLeast(0)) }
    }

    fun resetCounters(packageName: String) {
        mutate(packageName) { it.copy(kills = 0, wins = 0, losses = 0) }
    }

    @Synchronized
    private fun mutate(pkg: String, transform: (GameNoteData) -> GameNoteData) {
        if (pkg.isBlank()) return
        val current = _all.value.toMutableMap()
        val updated = transform(current[pkg] ?: GameNoteData())
        current[pkg] = updated
        _all.value = current
        saveAll(current)
    }

    private fun saveAll(map: Map<String, GameNoteData>) {
        val root = JSONObject()
        map.forEach { (pkg, d) ->
            root.put(
                pkg,
                JSONObject()
                    .put("note", d.note)
                    .put("kills", d.kills)
                    .put("wins", d.wins)
                    .put("losses", d.losses)
            )
        }
        prefs.edit().putString(KEY_DATA, root.toString()).apply()
    }

    private fun loadAll(): Map<String, GameNoteData> {
        val raw = prefs.getString(KEY_DATA, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val obj = root.optJSONObject(pkg) ?: continue
                    put(
                        pkg,
                        GameNoteData(
                            note = obj.optString("note", ""),
                            kills = obj.optInt("kills", 0).coerceAtLeast(0),
                            wins = obj.optInt("wins", 0).coerceAtLeast(0),
                            losses = obj.optInt("losses", 0).coerceAtLeast(0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val PREFS_NAME = "mika_game_notes"
        private const val KEY_DATA = "notes_by_pkg"

        @Volatile
        private var instance: GameNotesStore? = null

        fun get(context: Context): GameNotesStore =
            instance ?: synchronized(this) {
                instance ?: GameNotesStore(context.applicationContext).also { instance = it }
            }
    }
}
