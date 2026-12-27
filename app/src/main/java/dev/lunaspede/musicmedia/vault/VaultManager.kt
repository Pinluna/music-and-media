package dev.lunaspede.musicmedia.vault

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import dev.lunaspede.musicmedia.data.MediaItem
import dev.lunaspede.musicmedia.data.MediaType
import dev.lunaspede.musicmedia.data.Track
import java.io.File

object VaultManager {
    fun vaultItemFromMedia(item: MediaItem, file: File): VaultItem {
        val type = when (item.type) {
            MediaType.IMAGE -> VaultMediaType.IMAGE
            MediaType.VIDEO -> VaultMediaType.VIDEO
        }
        return VaultItem(
            id = "m_${item.id}_${System.currentTimeMillis()}",
            type = type,
            displayName = item.displayName,
            mimeType = item.mimeType,
            size = file.length(),
            durationMs = item.durationMs,
            dateAdded = System.currentTimeMillis(),
            originalUri = item.uri.toString(),
            vaultFileName = file.name
        )
    }

    fun vaultItemFromTrack(track: Track, file: File): VaultItem {
        return VaultItem(
            id = "a_${track.id}_${System.currentTimeMillis()}",
            type = VaultMediaType.AUDIO,
            displayName = track.title + guessExt(track.contentUri.toString(), file.name),
            mimeType = guessAudioMime(file.name),
            size = file.length(),
            durationMs = track.durationMs,
            dateAdded = System.currentTimeMillis(),
            originalUri = track.contentUri.toString(),
            vaultFileName = file.name
        )
    }

    fun hideMedia(context: Context, item: MediaItem, store: VaultStore): VaultItem? {
        val type = if (item.type == MediaType.IMAGE) VaultMediaType.IMAGE else VaultMediaType.VIDEO
        val copied = VaultStore.importFromUri(context, item.uri, item.displayName, item.mimeType, type) ?: return null
        val vaultItem = vaultItemFromMedia(item, copied)
        store.add(vaultItem)
        return vaultItem
    }

    fun hideTrack(context: Context, track: Track, store: VaultStore): VaultItem? {
        val name = (track.title.ifBlank { "audio" }) + ".m4a"
        val copied = VaultStore.importFromUri(context, track.contentUri, name, "audio/*", VaultMediaType.AUDIO) ?: return null
        val vaultItem = vaultItemFromTrack(track, copied)
        store.add(vaultItem)
        return vaultItem
    }

    fun restore(context: Context, item: VaultItem, store: VaultStore): Boolean {
        return try {
            val file = item.file(context)
            if (!file.exists()) { store.remove(item.id); return false }
            val ok = when (item.type) {
                VaultMediaType.IMAGE, VaultMediaType.VIDEO -> restoreMedia(context, item, file)
                VaultMediaType.AUDIO -> restoreAudio(context, item, file)
            }
            if (ok) {
                file.delete()
                store.remove(item.id)
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    fun deleteForever(context: Context, item: VaultItem, store: VaultStore) {
        runCatching { item.file(context).delete() }
        store.remove(item.id)
    }

    private fun restoreMedia(context: Context, item: VaultItem, file: File): Boolean {
        val collection = if (item.type == VaultMediaType.IMAGE) {
            if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else {
            if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Music & Media")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(collection, values) ?: return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("No output stream")
            if (Build.VERSION.SDK_INT >= 29) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
            }
            true
        } catch (_: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            false
        }
    }

    private fun restoreAudio(context: Context, item: VaultItem, file: File): Boolean {
        val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Music/Music & Media")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(collection, values) ?: return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("No output stream")
            if (Build.VERSION.SDK_INT >= 29) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
            }
            true
        } catch (_: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            false
        }
    }

    private fun guessAudioMime(name: String): String = when {
        name.endsWith(".mp3", true) -> "audio/mpeg"
        name.endsWith(".m4a", true) -> "audio/mp4"
        name.endsWith(".wav", true) -> "audio/wav"
        name.endsWith(".flac", true) -> "audio/flac"
        name.endsWith(".ogg", true) -> "audio/ogg"
        else -> "audio/*"
    }

    private fun guessExt(uri: String, fileName: String): String {
        val n = fileName.lowercase()
        return when {
            n.contains(".") -> ""
            uri.endsWith(".mp3", true) -> ".mp3"
            uri.endsWith(".m4a", true) -> ".m4a"
            uri.endsWith(".wav", true) -> ".wav"
            uri.endsWith(".flac", true) -> ".flac"
            else -> ""
        }
    }
}
