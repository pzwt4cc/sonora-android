package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import org.json.JSONArray

internal object SearchHistoryStore {
    private const val PREFS_NAME = "sonora_search_history"
    private const val KEY_PREFIX = "history_"
    private const val MAX_ITEMS = 20

    fun load(context: Context, scope: String): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(keyFor(scope), null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, scope: String, query: String): List<String> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return load(context, scope)
        val updated = buildList {
            add(trimmed)
            load(context, scope).forEach { existing ->
                if (!existing.equals(trimmed, ignoreCase = true) && size < MAX_ITEMS) {
                    add(existing)
                }
            }
        }
        persist(context, scope, updated)
        return updated
    }

    fun remove(context: Context, scope: String, query: String): List<String> {
        val updated = load(context, scope).filterNot { it.equals(query, ignoreCase = true) }
        persist(context, scope, updated)
        return updated
    }

    fun clear(context: Context, scope: String): List<String> {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyFor(scope))
            .apply()
        return emptyList()
    }

    private fun persist(context: Context, scope: String, items: List<String>) {
        val arr = JSONArray()
        items.take(MAX_ITEMS).forEach { arr.put(it) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyFor(scope), arr.toString())
            .apply()
    }

    private fun keyFor(scope: String): String =
        "$KEY_PREFIX${scope.ifBlank { "local" }}"
}
