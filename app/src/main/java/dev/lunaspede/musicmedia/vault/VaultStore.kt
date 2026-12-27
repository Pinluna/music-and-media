package dev.lunaspede.musicmedia.vault

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

enum class VaultMediaType { IMAGE, VIDEO, AUDIO }

data class VaultItem(
    val id: String,
    val type: VaultMediaType,
    val displayName: String,
    val mimeType: String,
    val size: Long,
    val durationMs: Long,
    val dateAdded: Long,
    val originalUri: String,
    val vaultFileName: String
) {
    fun file(context: Context): File = File(VaultStore.dir(context, type), vaultFileName)
    fun uri(context: Context): Uri = file(context).toUri()
}

class VaultStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)

    fun hasPin(): Boolean = prefs.getString("pin_hash", null) != null

    fun setPin(pin: String) {
        prefs.edit().putString("pin_hash", hash(pin)).apply()
    }

    fun verifyPin(pin: String): Boolean = prefs.getString("pin_hash", null) == hash(pin)

    fun biometricEnabled(): Boolean = prefs.getBoolean("biometric_enabled", true)
    fun setBiometricEnabled(enabled: Boolean) { prefs.edit().putBoolean("biometric_enabled", enabled).apply() }

    fun items(): List<VaultItem> {
        val arr = JSONArray(prefs.getString("items", "[]") ?: "[]")
        val out = mutableListOf<VaultItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = runCatching { VaultMediaType.valueOf(o.optString("type")) }.getOrNull() ?: continue
            out.add(
                VaultItem(
                    id = o.optString("id"),
                    type = type,
                    displayName = o.optString("name"),
                    mimeType = o.optString("mime"),
                    size = o.optLong("size"),
                    durationMs = o.optLong("duration"),
                    dateAdded = o.optLong("date"),
                    originalUri = o.optString("originalUri"),
                    vaultFileName = o.optString("file")
                )
            )
        }
        return out.sortedByDescending { it.dateAdded }
    }

    fun add(item: VaultItem) {
        val list = items().toMutableList()
        list.removeAll { it.id == item.id }
        list.add(0, item)
        save(list)
    }

    fun remove(id: String): VaultItem? {
        val list = items().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val item = if (idx >= 0) list.removeAt(idx) else null
        save(list)
        return item
    }

    private fun save(items: List<VaultItem>) {
        val arr = JSONArray()
        items.forEach { v ->
            arr.put(JSONObject().apply {
                put("id", v.id)
                put("type", v.type.name)
                put("name", v.displayName)
                put("mime", v.mimeType)
                put("size", v.size)
                put("duration", v.durationMs)
                put("date", v.dateAdded)
                put("originalUri", v.originalUri)
                put("file", v.vaultFileName)
            })
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    companion object {
        fun dir(context: Context, type: VaultMediaType): File {
            val root = File(context.filesDir, "vault")
            val sub = when (type) {
                VaultMediaType.IMAGE -> "images"
                VaultMediaType.VIDEO -> "videos"
                VaultMediaType.AUDIO -> "audio"
            }
            return File(root, sub).also { it.mkdirs() }
        }

        fun importFromUri(
            context: Context,
            source: Uri,
            displayName: String,
            mimeType: String,
            type: VaultMediaType
        ): File? {
            return try {
                val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "item" }
                val out = File(dir(context, type), "${System.currentTimeMillis()}_${UUID.randomUUID()}_$safeName")
                context.contentResolver.openInputStream(source)?.use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                } ?: return null
                out
            } catch (_: Exception) {
                null
            }
        }

        fun hash(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
