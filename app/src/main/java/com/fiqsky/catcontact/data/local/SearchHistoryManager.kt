package com.fiqsky.catcontact.data.local

import android.content.Context
import android.content.SharedPreferences
import com.fiqsky.catcontact.data.model.SearchHistoryItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class SearchHistoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val listType = object : TypeToken<List<SearchHistoryItem>>() {}.type

    fun getHistory(): List<SearchHistoryItem> {
        val rawJson = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return try {
            gson.fromJson<List<SearchHistoryItem>>(rawJson, listType)
                ?.take(MAX_HISTORY_ITEMS)
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addOrUpdate(item: SearchHistoryItem): List<SearchHistoryItem> {
        val current = getHistory().toMutableList()
        current.removeAll { it.normalizedPhone == item.normalizedPhone }
        current.add(0, item)
        val trimmed = current.take(MAX_HISTORY_ITEMS)
        prefs.edit().putString(KEY_HISTORY_JSON, gson.toJson(trimmed)).apply()
        return trimmed
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY_JSON).apply()
    }

    private companion object {
        const val PREFS_NAME = "cekkontak_search_history"
        const val KEY_HISTORY_JSON = "history_items"
        const val MAX_HISTORY_ITEMS = 10
    }
}
