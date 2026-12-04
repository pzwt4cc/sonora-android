package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import uniffi.sonora_ffi.RemotePlaylist

internal fun remotePlaylistPinKey(playlist: RemotePlaylist): String =
    "${playlist.provider}:${playlist.id}"

internal object PinnedPlaylistsStore {
    private const val PREFS_NAME = "sonora_pinned_playlists"
    private const val KEY_REMOTE = "remote_json"
    private const val KEY_LOCAL_IDS = "local_ids_json"

    fun loadRemote(context: Context): List<RemotePlaylist> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REMOTE, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    val title = obj.optString("title", "")
                    val provider = obj.optString("provider", "")
                    if (id.isBlank() || title.isBlank() || provider.isBlank()) continue
                    add(
                        RemotePlaylist(
                            id = id,
                            title = title,
                            subtitle = obj.optString("subtitle", ""),
                            trackCount = obj.optLong("trackCount", 0L).coerceAtLeast(0L).toUInt(),
                            artworkUrl = obj.optString("artworkUrl", "").takeIf { it.isNotBlank() },
                            provider = provider,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toggleRemote(context: Context, playlist: RemotePlaylist): Pair<List<RemotePlaylist>, Boolean> {
        val current = loadRemote(context)
        val key = remotePlaylistPinKey(playlist)
        val exists = current.any { remotePlaylistPinKey(it) == key }
        val updated = if (exists) {
            current.filterNot { remotePlaylistPinKey(it) == key }
        } else {
            listOf(playlist) + current
        }
        saveRemote(context, updated)
        return updated to !exists
    }

    private fun saveRemote(context: Context, items: List<RemotePlaylist>) {
        val array = JSONArray().apply {
            items.forEach { pl ->
                put(
                    JSONObject().apply {
                        put("id", pl.id)
                        put("title", pl.title)
                        put("subtitle", pl.subtitle)
                        put("trackCount", pl.trackCount.toLong())
                        put("artworkUrl", pl.artworkUrl.orEmpty())
                        put("provider", pl.provider)
                    },
                )
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REMOTE, array.toString())
            .apply()
    }

    fun loadLocalIds(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOCAL_IDS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val id = array.optString(i, "").trim()
                    if (id.isNotEmpty()) add(id)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toggleLocal(context: Context, playlistId: String): Pair<List<String>, Boolean> {
        val current = loadLocalIds(context)
        val exists = playlistId in current
        val updated = if (exists) {
            current.filterNot { it == playlistId }
        } else {
            listOf(playlistId) + current
        }
        saveLocalIds(context, updated)
        return updated to !exists
    }

    fun removeLocal(context: Context, playlistId: String): List<String> {
        val current = loadLocalIds(context)
        if (playlistId !in current) return current
        val updated = current.filterNot { it == playlistId }
        saveLocalIds(context, updated)
        return updated
    }

    private fun saveLocalIds(context: Context, ids: List<String>) {
        val array = JSONArray().apply {
            ids.forEach { put(it) }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCAL_IDS, array.toString())
            .apply()
    }
}
