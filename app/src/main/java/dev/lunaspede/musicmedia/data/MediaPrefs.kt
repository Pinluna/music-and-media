package dev.lunaspede.musicmedia.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class MediaPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("media_prefs", Context.MODE_PRIVATE)

    fun mediaKey(item: MediaItem): String = "${item.type.name}_${item.id}"

    fun favoriteKeys(): Set<String> = prefs.getStringSet("media_favs", emptySet()) ?: emptySet()
    fun isFavorite(item: MediaItem): Boolean = favoriteKeys().contains(mediaKey(item))
    fun toggleFavorite(item: MediaItem) {
        val set = favoriteKeys().toMutableSet()
        val key = mediaKey(item)
        if (!set.add(key)) set.remove(key)
        prefs.edit().putStringSet("media_favs", set).apply()
    }

    fun groupBy(): String = prefs.getString("media_group", "day") ?: "day"
    fun setGroupBy(mode: String) { prefs.edit().putString("media_group", mode).apply() }
    fun sortOrder(): String = prefs.getString("media_sort", "desc") ?: "desc"
    fun setSortOrder(order: String) { prefs.edit().putString("media_sort", order).apply() }
    fun sortBy(): String = prefs.getString("media_sort_by", "date") ?: "date"
    fun setSortBy(by: String) { prefs.edit().putString("media_sort_by", by).apply() }

    fun slideshowSeconds(): Int = prefs.getInt("slideshow_sec", 3)
    fun setSlideshowSeconds(sec: Int) { prefs.edit().putInt("slideshow_sec", sec).apply() }

    // Trash entries stored as JSON: key -> {path, mime, name, type, originalUri, date}
    data class TrashEntry(
        val key: String,
        val path: String,
        val mime: String,
        val name: String,
        val type: MediaType,
        val dateAdded: Long
    )

    fun trash(): List<TrashEntry> {
        val arr = JSONArray(prefs.getString("trash", "[]") ?: "[]")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TrashEntry(
                key = o.getString("key"),
                path = o.getString("path"),
                mime = o.getString("mime"),
                name = o.getString("name"),
                type = if (o.getString("type") == "VIDEO") MediaType.VIDEO else MediaType.IMAGE,
                dateAdded = o.getLong("date")
            )
        }
    }

    fun addTrash(entry: TrashEntry) {
        val list = trash().toMutableList()
        list.removeAll { it.key == entry.key }
        list.add(0, entry)
        saveTrash(list)
    }

    fun removeTrash(key: String) {
        saveTrash(trash().filter { it.key != key })
    }

    fun clearTrash() { prefs.edit().putString("trash", "[]").apply() }

    private fun saveTrash(list: List<TrashEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            val o = JSONObject().apply {
                put("key", e.key); put("path", e.path); put("mime", e.mime)
                put("name", e.name); put("type", e.type.name); put("date", e.dateAdded)
            }
            arr.put(o)
        }
        prefs.edit().putString("trash", arr.toString()).apply()
    }
}
