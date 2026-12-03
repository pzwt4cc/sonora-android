package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class PlayHistoryEntry(
    val id: String,
    val uri: String,
    val lastPlayedAt: Long,
    val playCount: Int,
)

internal object PlayHistoryStore {
    private const val PREFS_NAME = "sonora_play_history"
    private const val KEY_ENTRIES = "entries_json"
    private const val MAX_ENTRIES = 20

    fun load(context: Context): List<PlayHistoryEntry> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ENTRIES, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    val uri = obj.optString("uri", "")
                    if (id.isBlank() && uri.isBlank()) continue
                    val lastPlayedAt = obj.optLong("lastPlayedAt", 0L)
                    val playCount = obj.optInt("playCount", 1).coerceAtLeast(1)
                    add(
                        PlayHistoryEntry(
                            id = id,
                            uri = uri,
                            lastPlayedAt = lastPlayedAt,
                            playCount = playCount,
                        ),
                    )
                }
            }
                .sortedByDescending { it.lastPlayedAt }
                .take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun record(
        context: Context,
        id: String,
        uri: String,
        playedAt: Long = System.currentTimeMillis(),
    ): List<PlayHistoryEntry> {
        if (id.isBlank() && uri.isBlank()) return load(context)
        val current = load(context)
        val existing = current.firstOrNull { entry ->
            if (uri.isNotBlank()) entry.uri == uri else entry.id == id
        }
        val updatedEntry = PlayHistoryEntry(
            id = id.ifBlank { existing?.id.orEmpty() },
            uri = uri.ifBlank { existing?.uri.orEmpty() },
            lastPlayedAt = playedAt,
            playCount = (existing?.playCount ?: 0) + 1,
        )
        val updated = buildList(MAX_ENTRIES) {
            add(updatedEntry)
            for (entry in current) {
                val isSame = if (uri.isNotBlank()) entry.uri == uri else entry.id == id
                if (!isSame) add(entry)
                if (size >= MAX_ENTRIES) break
            }
        }
        val json = JSONArray().apply {
            updated.forEach { entry ->
                put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("uri", entry.uri)
                        put("lastPlayedAt", entry.lastPlayedAt)
                        put("playCount", entry.playCount)
                    },
                )
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, json.toString())
            .apply()
        return updated
    }
}
