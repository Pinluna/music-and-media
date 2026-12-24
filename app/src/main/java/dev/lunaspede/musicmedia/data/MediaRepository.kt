package dev.lunaspede.musicmedia.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MediaRepository(private val context: Context) {

    suspend fun loadAllMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val images = queryImages()
        val videos = queryVideos()
        (images + videos).sortedByDescending { it.sortKey() }
    }

    private fun MediaItem.sortKey(): Long {
        // DATE_TAKEN is millis for images, sometimes 0; fall back to DATE_ADDED (seconds)
        return if (dateTaken > 0) dateTaken else dateAdded * 1000L
    }

    private fun queryImages(): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.SIZE
        )
        val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        try { context.contentResolver.query(collection, projection, null, null, sort)?.use { c ->
            val idC = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameC = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val takenC = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val addedC = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val mimeC = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val wC = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val hC = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val bucketIdC = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameC = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val sizeC = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            while (c.moveToNext()) {
                val id = c.getLong(idC)
                items.add(
                    MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        displayName = c.getString(nameC) ?: "",
                        dateTaken = c.getLong(takenC),
                        dateAdded = c.getLong(addedC),
                        mimeType = c.getString(mimeC) ?: "image/*",
                        width = c.getInt(wC),
                        height = c.getInt(hC),
                        durationMs = 0,
                        bucketId = c.getString(bucketIdC) ?: "0",
                        bucketName = c.getString(bucketNameC) ?: "Pictures",
                        size = c.getLong(sizeC),
                        type = MediaType.IMAGE
                    )
                )
            }
        } } catch (_: Exception) { }
        return items
    }

    private fun queryVideos(): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.SIZE
        )
        val sort = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        try { context.contentResolver.query(collection, projection, null, null, sort)?.use { c ->
            val idC = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val takenC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
            val addedC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val mimeC = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val wC = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val hC = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val durC = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val bucketIdC = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameC = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val sizeC = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            while (c.moveToNext()) {
                val id = c.getLong(idC)
                items.add(
                    MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        displayName = c.getString(nameC) ?: "",
                        dateTaken = c.getLong(takenC),
                        dateAdded = c.getLong(addedC),
                        mimeType = c.getString(mimeC) ?: "video/*",
                        width = c.getInt(wC),
                        height = c.getInt(hC),
                        durationMs = c.getLong(durC),
                        bucketId = c.getString(bucketIdC) ?: "0",
                        bucketName = c.getString(bucketNameC) ?: "Videos",
                        size = c.getLong(sizeC),
                        type = MediaType.VIDEO
                    )
                )
            }
        } } catch (_: Exception) { }
        return items
    }

    fun groupByDay(items: List<MediaItem>): List<DaySection> {
        val cal = Calendar.getInstance()
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val labelFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val labelYearFmt = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())

        val grouped = linkedMapOf<String, MutableList<MediaItem>>()
        for (item in items) {
            val t = if (item.dateTaken > 0) item.dateTaken else item.dateAdded * 1000L
            val key = keyFmt.format(Date(t))
            grouped.getOrPut(key) { mutableListOf() }.add(item)
        }

        return grouped.map { (key, list) ->
            val date = keyFmt.parse(key) ?: Date()
            cal.time = date
            val label = when {
                sameDay(cal, today) -> "Today"
                sameDay(cal, yesterday) -> "Yesterday"
                cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> labelFmt.format(date)
                else -> labelYearFmt.format(date)
            }
            DaySection(label = label, key = key, items = list)
        }
    }

    fun buildBuckets(items: List<MediaItem>): List<MediaBucket> {
        val groups = linkedMapOf<String, MutableList<MediaItem>>()
        for (item in items) groups.getOrPut(item.bucketId) { mutableListOf() }.add(item)
        return groups.map { (id, list) ->
            val sorted = list.sortedByDescending { if (it.dateTaken > 0) it.dateTaken else it.dateAdded * 1000L }
            MediaBucket(
                id = id,
                name = sorted.first().bucketName,
                coverUri = sorted.first().uri,
                count = list.size
            )
        }.sortedByDescending { it.count }
    }

    private fun sameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
