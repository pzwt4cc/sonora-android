package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import io.github.pzwt4cc.sonora_android.i18n.Stage4Strings
import org.json.JSONArray
import org.json.JSONObject
import uniffi.sonora_ffi.ServerSmartPlaylist
import java.util.UUID

internal enum class SmartRuleField(val id: String) {
    Title("title"),
    Artist("artist"),
    Album("album"),
    Year("year"),
    DurationSec("duration_sec"),
    PlayCount("play_count");

    fun label(s4: Stage4Strings): String = when (this) {
        Title -> s4.columnTitle
        Artist -> s4.columnArtist
        Album -> s4.columnAlbum
        Year -> s4.columnYear
        DurationSec -> s4.columnLength
        PlayCount -> s4.columnPlays
    }

    val isNumeric: Boolean
        get() = this == Year || this == DurationSec || this == PlayCount

    companion object {
        fun fromId(id: String?): SmartRuleField =
            entries.firstOrNull { it.id == id } ?: Title
    }
}

internal enum class SmartRuleOp(val id: String, val symbol: String) {
    Contains("contains", "∋"),
    Equals("equals", "="),
    GreaterThan("gt", ">"),
    LessThan("lt", "<");

    companion object {
        fun fromId(id: String?): SmartRuleOp =
            entries.firstOrNull { it.id == id } ?: Contains
    }
}

internal data class SmartPlaylistRule(
    val field: SmartRuleField = SmartRuleField.Title,
    val op: SmartRuleOp = SmartRuleOp.Contains,
    val value: String = "",
)

internal data class SmartPlaylist(
    val id: String,
    val name: String,
    val matchAll: Boolean = true,
    val rules: List<SmartPlaylistRule> = emptyList(),
    val limit: Int = 0,
)

internal object SmartPlaylistsStore {
    private const val PREFS_NAME = "sonora_smart_playlists"
    private const val KEY_LISTS = "lists_json"

    fun load(context: Context): List<SmartPlaylist> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LISTS, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").ifBlank { continue }
                    val name = obj.optString("name", "").ifBlank { continue }
                    val matchAll = obj.optBoolean("matchAll", true)
                    val limit = obj.optInt("limit", 0).coerceAtLeast(0)
                    val rulesArr = obj.optJSONArray("rules") ?: JSONArray()
                    val rules = buildList(rulesArr.length()) {
                        for (j in 0 until rulesArr.length()) {
                            val r = rulesArr.optJSONObject(j) ?: continue
                            add(
                                SmartPlaylistRule(
                                    field = SmartRuleField.fromId(r.optString("field")),
                                    op = SmartRuleOp.fromId(r.optString("op")),
                                    value = r.optString("value", ""),
                                ),
                            )
                        }
                    }
                    add(
                        SmartPlaylist(
                            id = id,
                            name = name,
                            matchAll = matchAll,
                            rules = rules,
                            limit = limit,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsert(context: Context, playlist: SmartPlaylist): List<SmartPlaylist> {
        val id = playlist.id.ifBlank { UUID.randomUUID().toString() }
        val normalized = playlist.copy(id = id, name = playlist.name.trim())
        val current = load(context).toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = normalized
        } else {
            current.add(0, normalized)
        }
        persist(context, current)
        return current
    }

    fun delete(context: Context, id: String): List<SmartPlaylist> {
        val current = load(context).filterNot { it.id == id }
        persist(context, current)
        return current
    }

    fun evaluate(
        playlist: SmartPlaylist,
        tracks: List<LocalTrack>,
        playCounts: Map<String, Int>,
    ): List<LocalTrack> {
        val activeRules = playlist.rules.filter { it.value.trim().isNotEmpty() }
        val matched = if (activeRules.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                val count = playCounts[track.contentUri.toString()] ?: playCounts[track.id.toString()] ?: 0
                if (playlist.matchAll) {
                    activeRules.all { matchesRule(it, track, count) }
                } else {
                    activeRules.any { matchesRule(it, track, count) }
                }
            }
        }
        return if (playlist.limit > 0) matched.take(playlist.limit) else matched
    }

    fun fromNavidrome(sp: ServerSmartPlaylist): SmartPlaylist {
        val parsed = runCatching { JSONObject(sp.rulesJson) }.getOrNull()
        val allArr = parsed?.optJSONArray("all")
        val anyArr = parsed?.optJSONArray("any")
        val matchAll = anyArr == null || allArr != null
        val arr = allArr ?: anyArr ?: JSONArray()
        val rules = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val opKey = obj.keys().asSequence().firstOrNull() ?: continue
                val op = when (opKey) {
                    "contains" -> SmartRuleOp.Contains
                    "is" -> SmartRuleOp.Equals
                    "gt" -> SmartRuleOp.GreaterThan
                    "lt" -> SmartRuleOp.LessThan
                    else -> continue
                }
                val inner = obj.optJSONObject(opKey) ?: continue
                val fieldKey = inner.keys().asSequence().firstOrNull() ?: continue
                val field = when (fieldKey) {
                    "title" -> SmartRuleField.Title
                    "artist" -> SmartRuleField.Artist
                    "album" -> SmartRuleField.Album
                    "year" -> SmartRuleField.Year
                    "duration" -> SmartRuleField.DurationSec
                    "playcount" -> SmartRuleField.PlayCount
                    else -> continue
                }
                val value = inner.opt(fieldKey)?.toString().orEmpty()
                add(SmartPlaylistRule(field = field, op = op, value = value))
            }
        }
        val limit = parsed?.optInt("limit", 0)?.coerceAtLeast(0) ?: 0
        return SmartPlaylist(
            id = sp.id,
            name = sp.name,
            matchAll = matchAll,
            rules = rules.ifEmpty { listOf(SmartPlaylistRule()) },
            limit = limit,
        )
    }

    fun toNavidromeRulesJson(playlist: SmartPlaylist): String {
        val arr = JSONArray()
        playlist.rules.filter { it.value.trim().isNotEmpty() }.forEach { rule ->
            val opKey = when (rule.op) {
                SmartRuleOp.Contains -> "contains"
                SmartRuleOp.Equals -> "is"
                SmartRuleOp.GreaterThan -> "gt"
                SmartRuleOp.LessThan -> "lt"
            }
            val fieldKey = when (rule.field) {
                SmartRuleField.Title -> "title"
                SmartRuleField.Artist -> "artist"
                SmartRuleField.Album -> "album"
                SmartRuleField.Year -> "year"
                SmartRuleField.DurationSec -> "duration"
                SmartRuleField.PlayCount -> "playcount"
            }
            val raw = rule.value.trim()
            val inner = JSONObject()
            if (rule.field.isNumeric) {
                inner.put(fieldKey, raw.toLongOrNull() ?: 0L)
            } else {
                inner.put(fieldKey, raw)
            }
            arr.put(JSONObject().put(opKey, inner))
        }
        val root = JSONObject()
        root.put(if (playlist.matchAll) "all" else "any", arr)
        if (playlist.limit > 0) {
            root.put("limit", playlist.limit)
        }
        return root.toString()
    }

    private fun matchesRule(rule: SmartPlaylistRule, track: LocalTrack, playCount: Int): Boolean {
        val needle = rule.value.trim()
        if (rule.field.isNumeric) {
            val target = needle.toLongOrNull() ?: return false
            val actual = when (rule.field) {
                SmartRuleField.Year -> track.year.toLong()
                SmartRuleField.DurationSec -> track.durationMs / 1000L
                SmartRuleField.PlayCount -> playCount.toLong()
                else -> 0L
            }
            return when (rule.op) {
                SmartRuleOp.Contains -> actual.toString().contains(needle)
                SmartRuleOp.Equals -> actual == target
                SmartRuleOp.GreaterThan -> actual > target
                SmartRuleOp.LessThan -> actual < target
            }
        }
        val actual = when (rule.field) {
            SmartRuleField.Title -> track.title
            SmartRuleField.Artist -> track.artist
            SmartRuleField.Album -> track.album
            else -> ""
        }
        return when (rule.op) {
            SmartRuleOp.Contains -> actual.contains(needle, ignoreCase = true)
            SmartRuleOp.Equals -> actual.equals(needle, ignoreCase = true)
            SmartRuleOp.GreaterThan -> actual.compareTo(needle, ignoreCase = true) > 0
            SmartRuleOp.LessThan -> actual.compareTo(needle, ignoreCase = true) < 0
        }
    }

    private fun persist(context: Context, lists: List<SmartPlaylist>) {
        val arr = JSONArray()
        lists.forEach { pl ->
            arr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("matchAll", pl.matchAll)
                    put("limit", pl.limit)
                    put(
                        "rules",
                        JSONArray().apply {
                            pl.rules.forEach { rule ->
                                put(
                                    JSONObject().apply {
                                        put("field", rule.field.id)
                                        put("op", rule.op.id)
                                        put("value", rule.value)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LISTS, arr.toString())
            .apply()
    }
}
