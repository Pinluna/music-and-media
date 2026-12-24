package dev.lunaspede.musicmedia.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LyricLine(val timeMs: Long, val text: String)

object LyricsReader {
    private val tag = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")

    suspend fun load(context: Context, track: Track): List<LyricLine> = withContext(Dispatchers.IO) {
        val path = pathFor(context, track.id)
        val sidecar = if (path != null) findLrc(File(path), track) else null
        if (sidecar != null) {
            val lines = parseLrc(sidecar.readText(Charsets.UTF_8))
            if (lines.isNotEmpty()) return@withContext lines
        }
        val embedded = readEmbedded(context, track)
        if (embedded != null) {
            val lines = parseLrc(embedded)
            if (lines.isNotEmpty()) return@withContext lines
            return@withContext embedded.lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("[") }
                .mapIndexed { i, s -> LyricLine(i * 4000L, s) }
                .toList()
        }
        emptyList()
    }

    private fun pathFor(context: Context, id: Long): String? {
        return try {
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            context.contentResolver.query(
                uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null
            )?.use { c ->
                val i = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            }
        } catch (_: Exception) { null }
    }

    private fun findLrc(file: File, track: Track): File? {
        val dir = file.parentFile ?: return null
        val candidates = try {
            dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".lrc") }?.toList() ?: emptyList()
        } catch (_: Exception) { return null }
        val cleanTitle = sanitize(track.title)
        val cleanArtist = sanitize(track.artist)
        return candidates.firstOrNull { f ->
            val name = sanitize(f.name.removeSuffix(".lrc"))
            name == cleanTitle || name == "$cleanArtist $cleanTitle" ||
                (cleanTitle.length >= 4 && name.contains(cleanTitle))
        } ?: candidates.firstOrNull { f ->
            val name = sanitize(f.name.removeSuffix(".lrc"))
            cleanTitle.length >= 4 && cleanTitle.contains(name) && name.length >= 4
        }
    }

    private fun sanitize(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun readEmbedded(context: Context, track: Track): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, track.contentUri)
            @Suppress("DEPRECATION")
            retriever.extractMetadata(27) // METADATA_KEY_LYRICS (API 28+)
        } catch (_: Exception) { null } finally {
            runCatching { retriever.release() }
        }
    }

    fun parseLrc(raw: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val matches = tag.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = line.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val frac = m.groupValues[3] ?: "0"
                val millis = when (frac.length) {
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.toLong()
                }
                out.add(LyricLine(min * 60_000 + sec * 1000 + millis, text))
            }
        }
        return out.sortedBy { it.timeMs }
    }
}
