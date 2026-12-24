package dev.lunaspede.musicmedia.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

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

    fun folderMode(): Boolean = prefs.getBoolean("folder_mode", false)
    fun setFolderMode(on: Boolean) { prefs.edit().putBoolean("folder_mode", on).apply() }

    // Playlists: name -> list of track ids
    fun playlists(): Map<String, List<Long>> {
        val json = prefs.getString("playlists", "{}") ?: "{}"
        val obj = JSONObject(json)
        val map = linkedMapOf<String, List<Long>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val arr = obj.getJSONArray(name)
            val ids = (0 until arr.length()).map { arr.getLong(it) }
            map[name] = ids
        }
        return map
    }

    fun savePlaylists(map: Map<String, List<Long>>) {
        val obj = JSONObject()
        map.forEach { (name, ids) ->
            val arr = JSONArray()
            ids.forEach { arr.put(it) }
            obj.put(name, arr)
        }
        prefs.edit().putString("playlists", obj.toString()).apply()
    }

    fun addToPlaylist(name: String, trackId: Long): Boolean {
        val map = playlists().toMutableMap()
        val list = (map[name] ?: emptyList()).toMutableList()
        if (list.contains(trackId)) return false
        list.add(trackId)
        map[name] = list
        savePlaylists(map)
        return true
    }

    fun removeFromPlaylist(name: String, trackId: Long) {
        val map = playlists().toMutableMap()
        map[name] = (map[name] ?: emptyList()).filter { it != trackId }
        savePlaylists(map)
    }

    fun deletePlaylist(name: String) {
        val map = playlists().toMutableMap()
        map.remove(name)
        savePlaylists(map)
    }

    fun renamePlaylist(old: String, new: String) {
        val map = playlists().toMutableMap()
        val list = map.remove(old) ?: emptyList()
        if (new.isNotBlank()) map[new] = list
        savePlaylists(map)
    }

    // Recently played (track id -> timestamp, most recent first)
    fun recentlyPlayed(): List<Long> {
        val arr = JSONArray(prefs.getString("recent_played", "[]") ?: "[]")
        return (0 until arr.length()).map { arr.getLong(it) }
    }

    fun recordPlayed(id: Long) {
        val list = recentlyPlayed().toMutableList()
        list.remove(id)
        list.add(0, id)
        val arr = JSONArray()
        list.take(100).forEach { arr.put(it) }
        prefs.edit().putString("recent_played", arr.toString()).apply()
        val counts = playCounts().toMutableMap()
        counts[id.toString()] = (counts[id.toString()] ?: 0) + 1
        prefs.edit().putString("play_counts", JSONObject(counts).toString()).apply()
    }

    fun playCounts(): Map<String, Int> {
        val obj = JSONObject(prefs.getString("play_counts", "{}") ?: "{}")
        val map = mutableMapOf<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.getInt(k)
        }
        return map
    }

    // Equalizer
    fun eqEnabled(): Boolean = prefs.getBoolean("eq_enabled", false)
    fun setEqEnabled(on: Boolean) { prefs.edit().putBoolean("eq_enabled", on).apply() }
    fun eqBands(): List<Int> {
        val arr = JSONArray(prefs.getString("eq_bands", "[0,0,0,0,0]") ?: "[0,0,0,0,0]")
        return (0 until arr.length()).map { arr.getInt(it) }
    }
    fun setEqBands(bands: List<Int>) {
        val arr = JSONArray()
        bands.forEach { arr.put(it) }
        prefs.edit().putString("eq_bands", arr.toString()).apply()
    }
    fun eqPreset(): String = prefs.getString("eq_preset", "Flat") ?: "Flat"
    fun setEqPreset(name: String) { prefs.edit().putString("eq_preset", name).apply() }

    // Playback speed & sleep timer
    fun playbackSpeed(): Float = prefs.getFloat("playback_speed", 1f)
    fun setPlaybackSpeed(speed: Float) { prefs.edit().putFloat("playback_speed", speed).apply() }
    fun sleepTimerEndMs(): Long = prefs.getLong("sleep_end_ms", 0L)
    fun setSleepTimerEndMs(end: Long) { prefs.edit().putLong("sleep_end_ms", end).apply() }
}
