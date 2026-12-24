package dev.lunaspede.musicmedia.data

import android.net.Uri

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val contentUri: Uri,
    val albumArtUri: Uri?,
    val dateAdded: Long,
    val folderName: String = "Music",
    val genre: String = ""
)

data class Album(
    val id: Long,
    val name: String,
    val artist: String,
    val artUri: Uri?,
    val trackCount: Int
)

data class Artist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int
)

enum class MediaType { IMAGE, VIDEO }

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val dateTaken: Long, // millis
    val dateAdded: Long, // seconds
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val bucketId: String,
    val bucketName: String,
    val size: Long,
    val type: MediaType
)

data class MediaBucket(
    val id: String,
    val name: String,
    val coverUri: Uri?,
    val count: Int
)

data class DaySection(
    val label: String,
    val key: String, // yyyy-MM-dd
    val items: List<MediaItem>
)
