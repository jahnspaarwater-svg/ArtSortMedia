package com.example.data

import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class FileMetadataPayload(
    val tags: List<String> = emptyList(),
    val note: String = "",
    val rating: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class BatchTagMode(val label: String) {
    ADD("Hinzufügen"),
    REMOVE("Entfernen"),
    REPLACE("Ersetzen")
}

enum class BatchNoteMode(val label: String) {
    KEEP("Unverändert"),
    OVERWRITE("Überschreiben"),
    APPEND("Anhängen")
}

/**
 * Persists hashtags, notes & ratings directly alongside / inside local media files:
 * - Writes real EXIF metadata (UserComment + ImageDescription) into JPEG files via ExifInterface.
 * - Maintains a clean hidden `.swipedeck_meta.json` index per directory so every file type
 *   (Video, Audio, PNG, WebP, Text, Markdown, PDF, etc.) preserves its tags & info on disk.
 */
object FileMetadataEngine {

    private const val META_INDEX_FILENAME = ".swipedeck_meta.json"

    fun parseTagsCsv(csv: String): List<String> {
        if (csv.isBlank()) return emptyList()
        return csv.split(',', ' ', '\n', ';')
            .map { normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    fun normalizeTag(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("#")
            .replace(Regex("[^\\p{L}\\p{N}_-]"), "")
        return if (cleaned.isBlank()) "" else "#$cleaned"
    }

    fun formatTagsCsv(tags: Collection<String>): String {
        return tags
            .map { normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .joinToString(",")
    }

    fun resolveDiskFile(uriString: String): File? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme != "file" || uri.path.isNullOrBlank()) return null
        return File(uri.path!!).takeIf { it.exists() && it.isFile }
    }

    suspend fun writeMetadataToDisk(
        file: File,
        payload: FileMetadataPayload,
        writeExifForJpeg: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext false
        var success = false

        // 1. Real EXIF embed for JPEG images
        val ext = file.extension.lowercase()
        if (writeExifForJpeg && (ext == "jpg" || ext == "jpeg")) {
            runCatching {
                val exif = ExifInterface(file.absolutePath)
                val tagsStr = payload.tags.joinToString(" ")
                val combined = buildString {
                    if (tagsStr.isNotBlank()) append(tagsStr)
                    if (payload.note.isNotBlank()) {
                        if (isNotEmpty()) append(" | ")
                        append(payload.note.trim())
                    }
                    if (payload.rating > 0) {
                        if (isNotEmpty()) append(" | ")
                        append("★${payload.rating}/5")
                    }
                }
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, combined)
                exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, combined)
                exif.saveAttributes()
                success = true
            }
        }

        // 2. Universal hidden per-folder sidecar index `.swipedeck_meta.json` (works for all file types)
        val parent = file.parentFile
        if (parent != null && parent.exists() && parent.canWrite()) {
            runCatching {
                val indexFile = File(parent, META_INDEX_FILENAME)
                val root = if (indexFile.exists()) {
                    runCatching { JSONObject(indexFile.readText()) }.getOrElse { JSONObject() }
                } else {
                    JSONObject()
                }
                if (payload.tags.isEmpty() && payload.note.isBlank() && payload.rating <= 0) {
                    root.remove(file.name)
                } else {
                    val entry = JSONObject().apply {
                        put("tags", JSONArray(payload.tags))
                        put("note", payload.note.trim())
                        put("rating", payload.rating.coerceIn(0, 5))
                        put("updatedAt", payload.updatedAt)
                    }
                    root.put(file.name, entry)
                }
                indexFile.writeText(root.toString(2))
                success = true
            }
        }
        success
    }

    suspend fun readMetadataFromDisk(file: File): FileMetadataPayload? = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext null
        val parent = file.parentFile
        if (parent != null) {
            val indexFile = File(parent, META_INDEX_FILENAME)
            if (indexFile.exists()) {
                val parsed = runCatching {
                    val root = JSONObject(indexFile.readText())
                    val entry = root.optJSONObject(file.name) ?: return@runCatching null
                    val arr = entry.optJSONArray("tags")
                    val tags = buildList {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val t = normalizeTag(arr.optString(i))
                                if (t.isNotEmpty()) add(t)
                            }
                        }
                    }
                    FileMetadataPayload(
                        tags = tags,
                        note = entry.optString("note", ""),
                        rating = entry.optInt("rating", 0).coerceIn(0, 5),
                        updatedAt = entry.optLong("updatedAt", file.lastModified())
                    )
                }.getOrNull()
                if (parsed != null) return@withContext parsed
            }
        }

        // Fallback: try reading EXIF comment on JPEG
        val ext = file.extension.lowercase()
        if (ext == "jpg" || ext == "jpeg") {
            return@withContext runCatching {
                val exif = ExifInterface(file.absolutePath)
                val comment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT)
                    ?: exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)
                    ?: return@runCatching null
                if (comment.isBlank()) return@runCatching null
                val tags = Regex("#[\\p{L}\\p{N}_-]+").findAll(comment).map { it.value }.distinct().toList()
                FileMetadataPayload(tags = tags, note = comment.trim())
            }.getOrNull()
        }
        null
    }

    suspend fun renameSidecarKey(oldFile: File, newFile: File) = withContext(Dispatchers.IO) {
        val parent = oldFile.parentFile ?: return@withContext
        val indexFile = File(parent, META_INDEX_FILENAME)
        if (!indexFile.exists()) return@withContext
        runCatching {
            val root = JSONObject(indexFile.readText())
            val entry = root.optJSONObject(oldFile.name) ?: return@runCatching
            root.remove(oldFile.name)
            root.put(newFile.name, entry)
            indexFile.writeText(root.toString(2))
        }
    }
}
