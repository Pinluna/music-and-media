package dev.lunaspede.musicmedia.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MusicRepository(private val context: Context) {

    suspend fun loadTracks(): List<Track> = withContext(Dispatchers.IO) {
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
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 60000"
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val tracks = mutableListOf<Track>()
        resolver.query(collection, projection, selection, null, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val folderCol = c.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val albumId = c.getLong(albumIdCol)
                val contentUri = ContentUris.withAppendedId(collection, id)
                val artUri = ContentUris.withAppendedId(
                    android.net.Uri.parse("content://media/external/audio/albumart"),
                    albumId
                )
                tracks.add(
                    Track(
                        id = id,
                        title = c.getString(titleCol) ?: "Unknown",
                        artist = c.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist",
                        album = c.getString(albumCol)?.takeIf { it.isNotBlank() } ?: "Unknown album",
                        albumId = albumId,
                        durationMs = c.getLong(durCol),
                        contentUri = contentUri,
                        albumArtUri = artUri,
                        dateAdded = c.getLong(dateCol),
                        folderName = (if (folderCol >= 0) c.getString(folderCol) else null)?.takeIf { it.isNotBlank() } ?: "Music"
                    )
                )
            }
        }
        tracks
    }

    fun buildAlbums(tracks: List<Track>): List<Album> {
        return tracks.groupBy { it.albumId }.map { (id, list) ->
            val first = list.first()
            Album(
                id = id,
                name = first.album,
                artist = first.artist,
                artUri = first.albumArtUri,
                trackCount = list.size
            )
        }.sortedBy { it.name.lowercase() }
    }

    fun buildArtists(tracks: List<Track>): List<Artist> {
        return tracks.groupBy { it.artist }.map { (name, list) ->
            Artist(
                id = name.hashCode().toLong(),
                name = name,
                trackCount = list.size,
                albumCount = list.map { it.albumId }.distinct().size
            )
        }.sortedBy { it.name.lowercase() }
    }
}
