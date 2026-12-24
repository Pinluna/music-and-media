package dev.lunaspede.musicmedia.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MusicRepository(private val context: Context) {

    suspend fun loadTracks(): List<Track> = withContext(Dispatchers.IO) {
        val genreMap = loadGenreMap()
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.BUCKET_DISPLAY_NAME
        )
        // Include all local audio longer than 30s (music, podcasts, voice notes), excluding tiny UI sounds
        val selection = "${MediaStore.Audio.Media.DURATION} >= 30000 AND ${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val tracks = mutableListOf<Track>()
        try {
            resolver.query(collection, projection, selection, null, sort)?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dateCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val folderCol = c.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                if (idCol < 0) return@use
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val albumId = if (albumIdCol >= 0) c.getLong(albumIdCol) else 0L
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val artUri = ContentUris.withAppendedId(
                        android.net.Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )
                    val genre = genreMap[id] ?: ""
                    tracks.add(
                        Track(
                            id = id,
                            title = c.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown",
                            artist = c.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist",
                            album = c.getString(albumCol)?.takeIf { it.isNotBlank() } ?: "Unknown album",
                            albumId = albumId,
                            durationMs = if (durCol >= 0) c.getLong(durCol) else 0L,
                            contentUri = contentUri,
                            albumArtUri = artUri,
                            dateAdded = if (dateCol >= 0) c.getLong(dateCol) else 0L,
                            folderName = (if (folderCol >= 0) c.getString(folderCol) else null)?.takeIf { it.isNotBlank() } ?: "Music",
                            genre = genre
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        tracks
    }

    private fun loadGenreMap(): Map<Long, String> {
        val map = mutableMapOf<Long, String>()
        try {
            val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
            context.contentResolver.query(genresUri, arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null)?.use { gc ->
                val idIdx = gc.getColumnIndex(MediaStore.Audio.Genres._ID)
                val nameIdx = gc.getColumnIndex(MediaStore.Audio.Genres.NAME)
                while (gc.moveToNext()) {
                    val gid = gc.getLong(idIdx)
                    val gname = gc.getString(nameIdx) ?: continue
                    if (gname.isBlank()) continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", gid)
                    context.contentResolver.query(membersUri, arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID), null, null, null)?.use { mc ->
                        val aidIdx = mc.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                        if (aidIdx >= 0) while (mc.moveToNext()) map[mc.getLong(aidIdx)] = gname
                    }
                }
            }
        } catch (_: Exception) { }
        return map
    }

    fun buildAlbums(tracks: List<Track>): List<Album> {
        return tracks.groupBy { it.albumId }.map { (id, list) ->
            val first = list.first()
            Album(id = id, name = first.album, artist = first.artist, artUri = first.albumArtUri, trackCount = list.size)
        }.sortedBy { it.name.lowercase() }
    }

    fun buildArtists(tracks: List<Track>): List<Artist> {
        return tracks.groupBy { it.artist }.map { (name, list) ->
            Artist(id = name.hashCode().toLong(), name = name, trackCount = list.size, albumCount = list.map { it.albumId }.distinct().size)
        }.sortedBy { it.name.lowercase() }
    }

    fun buildGenres(tracks: List<Track>): List<Pair<String, List<Track>>> {
        return tracks.filter { it.genre.isNotBlank() }
            .groupBy { it.genre }
            .toList()
            .sortedBy { it.first.lowercase() }
    }
}
