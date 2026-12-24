package dev.lunaspede.musicmedia.data

import android.content.Context

class MusicPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("music_prefs", Context.MODE_PRIVATE)

    fun favoriteIds(): Set<String> = prefs.getStringSet("fav_ids", emptySet()) ?: emptySet()

    fun isFavorite(id: Long): Boolean = favoriteIds().contains(id.toString())

    fun toggleFavorite(id: Long) {
        val set = favoriteIds().toMutableSet()
        val key = id.toString()
        if (!set.add(key)) set.remove(key)
        prefs.edit().putStringSet("fav_ids", set).apply()
    }

    fun sortMode(): String = prefs.getString("sort_mode", "title") ?: "title"
    fun setSortMode(mode: String) { prefs.edit().putString("sort_mode", mode).apply() }
}
