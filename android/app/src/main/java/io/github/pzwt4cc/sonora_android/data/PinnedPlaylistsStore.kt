package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import uniffi.sonora_ffi.RemoteAlbum
import uniffi.sonora_ffi.RemotePlaylist

internal fun remotePlaylistPinKey(playlist: RemotePlaylist): String =
    "${playlist.provider}:${playlist.id}"

internal fun remoteAlbumPinKey(album: RemoteAlbum): String =
    "${album.provider}:${album.id}"

internal object PinnedPlaylistsStore {
    private const val PREFS_NAME = "sonora_pinned_playlists"
    private const val KEY_REMOTE = "remote_json"
    private const val KEY_LOCAL_IDS = "local_ids_json"
    private const val KEY_REMOTE_ALBUMS = "remote_albums_json"
    private const val KEY_LOCAL_ALBUMS = "local_albums_json"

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

    fun loadRemoteAlbums(context: Context): List<RemoteAlbum> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REMOTE_ALBUMS, null)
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
                    val yearVal = obj.optLong("year", -1L)
                    add(
                        RemoteAlbum(
                            id = id,
                            title = title,
                            artist = obj.optString("artist", ""),
                            year = yearVal.takeIf { it > 0L }?.toUInt(),
                            artworkUrl = obj.optString("artworkUrl", "").takeIf { it.isNotBlank() },
                            provider = provider,
                            releaseType = obj.optString("releaseType", "album").ifBlank { "album" },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toggleRemoteAlbum(context: Context, album: RemoteAlbum): Pair<List<RemoteAlbum>, Boolean> {
        val current = loadRemoteAlbums(context)
        val key = remoteAlbumPinKey(album)
        val exists = current.any { remoteAlbumPinKey(it) == key }
        val updated = if (exists) {
            current.filterNot { remoteAlbumPinKey(it) == key }
        } else {
            listOf(album) + current
        }
        saveRemoteAlbums(context, updated)
        return updated to !exists
    }

    private fun saveRemoteAlbums(context: Context, items: List<RemoteAlbum>) {
        val array = JSONArray().apply {
            items.forEach { al ->
                put(
                    JSONObject().apply {
                        put("id", al.id)
                        put("title", al.title)
                        put("artist", al.artist)
                        put("year", al.year?.toLong() ?: -1L)
                        put("artworkUrl", al.artworkUrl.orEmpty())
                        put("provider", al.provider)
                        put("releaseType", al.releaseType)
                    },
                )
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REMOTE_ALBUMS, array.toString())
            .apply()
    }

    fun loadLocalIds(context: Context): List<String> = loadStringList(context, KEY_LOCAL_IDS)

    fun toggleLocal(context: Context, playlistId: String): Pair<List<String>, Boolean> =
        toggleStringInList(context, KEY_LOCAL_IDS, playlistId)

    fun removeLocal(context: Context, playlistId: String): List<String> {
        val current = loadLocalIds(context)
        if (playlistId !in current) return current
        val updated = current.filterNot { it == playlistId }
        saveStringList(context, KEY_LOCAL_IDS, updated)
        return updated
    }

    fun loadLocalAlbumKeys(context: Context): List<String> = loadStringList(context, KEY_LOCAL_ALBUMS)

    fun toggleLocalAlbum(context: Context, albumKey: String): Pair<List<String>, Boolean> =
        toggleStringInList(context, KEY_LOCAL_ALBUMS, albumKey)

    private fun loadStringList(context: Context, key: String): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val item = array.optString(i, "").trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun toggleStringInList(context: Context, key: String, value: String): Pair<List<String>, Boolean> {
        val current = loadStringList(context, key)
        val exists = value in current
        val updated = if (exists) {
            current.filterNot { it == value }
        } else {
            listOf(value) + current
        }
        saveStringList(context, key, updated)
        return updated to !exists
    }

    private fun saveStringList(context: Context, key: String, items: List<String>) {
        val array = JSONArray().apply {
            items.forEach { put(it) }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, array.toString())
            .apply()
    }
}
