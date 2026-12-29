package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class RadioStationItem(
    val id: String,
    val name: String,
    val streamUrl: String,
    val homepageUrl: String? = null,
    val isServerStation: Boolean = false,
)

internal object RadioStationsStore {
    private const val PREFS_NAME = "sonora_radio_stations"
    private const val KEY_STATIONS = "custom_stations_json"

    fun load(context: Context): List<RadioStationItem> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STATIONS, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    val streamUrl = obj.optString("streamUrl").trim()
                    if (id.isEmpty() || name.isEmpty() || streamUrl.isEmpty()) continue
                    val homepage = obj.optString("homepageUrl").trim().ifEmpty { null }
                    add(
                        RadioStationItem(
                            id = id,
                            name = name,
                            streamUrl = streamUrl,
                            homepageUrl = homepage,
                            isServerStation = false,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, stations: List<RadioStationItem>) {
        val arr = JSONArray()
        stations.filter { !it.isServerStation }.forEach { s ->
            val obj = JSONObject()
            obj.put("id", s.id)
            obj.put("name", s.name)
            obj.put("streamUrl", s.streamUrl)
            if (!s.homepageUrl.isNullOrBlank()) {
                obj.put("homepageUrl", s.homepageUrl)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STATIONS, arr.toString())
            .apply()
    }

    fun upsert(
        context: Context,
        id: String?,
        name: String,
        streamUrl: String,
        homepageUrl: String?,
    ): List<RadioStationItem> {
        val cleanName = name.trim()
        val cleanUrl = streamUrl.trim()
        if (cleanName.isEmpty() || !isAllowedHttpUrl(cleanUrl)) return load(context)
        val cleanHome = homepageUrl?.trim()?.ifEmpty { null }
        val current = load(context).toMutableList()
        val targetId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val item = RadioStationItem(
            id = targetId,
            name = cleanName,
            streamUrl = cleanUrl,
            homepageUrl = cleanHome,
            isServerStation = false,
        )
        val idx = current.indexOfFirst { it.id == targetId }
        if (idx >= 0) current[idx] = item else current.add(item)
        save(context, current)
        return current
    }

    fun delete(context: Context, id: String): List<RadioStationItem> {
        val updated = load(context).filterNot { it.id == id }
        save(context, updated)
        return updated
    }
}

internal fun isAllowedHttpUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    val scheme = android.net.Uri.parse(trimmed).scheme?.lowercase()
    return scheme == "http" || scheme == "https"
}
