package ru.kivi.dom

import android.content.Context

class FavoritesStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): MutableList<String> {
        val raw = prefs.getString(KEY, null) ?: return mutableListOf()
        return raw.split('\n').filter { it.isNotEmpty() }.toMutableList()
    }

    fun save(keys: List<String>) {
        prefs.edit().putString(KEY, keys.joinToString("\n")).apply()
    }

    private companion object {
        const val PREFS = "dom_favorites"
        const val KEY = "favorites"
    }
}
