package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class PlayHistoryEntry(
    val id: String,
    val uri: String,
    val lastPlayedAt: Long,
    val playCount: Int,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUri: String = "",
    val durationMs: Long = 0L,
    val provider: String = "local",
)

internal object PlayHistoryStore {
    private const val PREFS_NAME = "sonora_play_history"
    private const val KEY_ENTRIES = "entries_json"
    private const val MAX_ENTRIES = 200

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
                            title = obj.optString("title", ""),
                            artist = obj.optString("artist", ""),
                            album = obj.optString("album", ""),
                            artworkUri = obj.optString("artworkUri", ""),
                            durationMs = obj.optLong("durationMs", 0L),
                            provider = obj.optString("provider", "local").ifBlank { "local" },
                        ),
                    )
                }
            }
                .sortedByDescending { it.lastPlayedAt }
                .take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun recordInMemory(
        current: List<PlayHistoryEntry>,
        id: String,
        uri: String,
        playedAt: Long = System.currentTimeMillis(),
        title: String = "",
        artist: String = "",
        album: String = "",
        artworkUri: String = "",
        durationMs: Long = 0L,
        provider: String = "local",
    ): List<PlayHistoryEntry> {
        if (id.isBlank() && uri.isBlank()) return current
        val existing = current.firstOrNull { entry ->
            if (uri.isNotBlank()) entry.uri == uri else entry.id == id
        }
        val updatedEntry = PlayHistoryEntry(
            id = id.ifBlank { existing?.id.orEmpty() },
            uri = uri.ifBlank { existing?.uri.orEmpty() },
            lastPlayedAt = playedAt,
            playCount = (existing?.playCount ?: 0) + 1,
            title = title.ifBlank { existing?.title.orEmpty() },
            artist = artist.ifBlank { existing?.artist.orEmpty() },
            album = album.ifBlank { existing?.album.orEmpty() },
            artworkUri = artworkUri.ifBlank { existing?.artworkUri.orEmpty() },
            durationMs = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L),
            provider = provider.ifBlank { existing?.provider.orEmpty().ifBlank { "local" } },
        )
        return buildList(MAX_ENTRIES) {
            add(updatedEntry)
            for (entry in current) {
                val isSame = if (uri.isNotBlank()) entry.uri == uri else entry.id == id
                if (!isSame) add(entry)
                if (size >= MAX_ENTRIES) break
            }
        }
    }

    fun record(
        context: Context,
        id: String,
        uri: String,
        playedAt: Long = System.currentTimeMillis(),
        title: String = "",
        artist: String = "",
        album: String = "",
        artworkUri: String = "",
        durationMs: Long = 0L,
        provider: String = "local",
    ): List<PlayHistoryEntry> {
        val current = load(context)
        if (id.isBlank() && uri.isBlank()) return current
        val updated = recordInMemory(
            current = current,
            id = id,
            uri = uri,
            playedAt = playedAt,
            title = title,
            artist = artist,
            album = album,
            artworkUri = artworkUri,
            durationMs = durationMs,
            provider = provider,
        )
        persist(context, updated)
        return updated
    }

    fun clear(context: Context): List<PlayHistoryEntry> {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ENTRIES)
            .apply()
        return emptyList()
    }

    fun persist(context: Context, entries: List<PlayHistoryEntry>) {
        val json = JSONArray().apply {
            entries.forEach { entry ->
                put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("uri", entry.uri)
                        put("lastPlayedAt", entry.lastPlayedAt)
                        put("playCount", entry.playCount)
                        put("title", entry.title)
                        put("artist", entry.artist)
                        put("album", entry.album)
                        put("artworkUri", entry.artworkUri)
                        put("durationMs", entry.durationMs)
                        put("provider", entry.provider)
                    },
                )
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, json.toString())
            .apply()
    }
}
