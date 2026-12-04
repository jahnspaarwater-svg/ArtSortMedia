package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FsEntry(
    val file: File,
    val isDir: Boolean,
    val mediaType: MediaType?,
    val sizeBytes: Long,
    val lastModified: Long,
    val childCount: Int = 0
)

data class OpResult(
    val ok: Int,
    val failed: Int,
    val message: String
)

/**
 * Real off-Main filesystem operations for the full File Manager ("Vollmanager wie CX")
 * and Playlist = Folder assignment backend (real copies + <Playlistname>.m3u files).
 */
object FileOperations {

    fun workspaceRoot(context: Context): File =
        File(context.filesDir, "SwipeDeckWorkspace").apply { mkdirs() }

    fun playlistsRoot(context: Context): File =
        File(workspaceRoot(context), "Playlists").apply { mkdirs() }

    fun safeFileName(name: String): String =
        name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "Unbenannt" }

    fun playlistFolderFor(context: Context, playlistName: String, customPath: String = ""): File {
        val dir = if (customPath.isNotBlank()) File(customPath) else File(playlistsRoot(context), safeFileName(playlistName))
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun m3uFileFor(playlistDir: File, playlistName: String): File =
        File(playlistDir, "${safeFileName(playlistName)}.m3u")

    fun classifyFile(file: File): MediaType? {
        val ext = file.extension.lowercase()
        return when (ext) {
            "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp" -> MediaType.IMAGE
            "mp4", "mkv", "webm", "mov", "avi", "3gp", "clip" -> MediaType.VIDEO
            "mp3", "wav", "ogg", "m4a", "flac", "aac", "opus" -> MediaType.AUDIO
            "txt", "md", "json", "csv", "log", "xml", "m3u" -> MediaType.TEXT
            else -> null
        }
    }

    suspend fun listEntries(
        dir: File,
        sortMode: Int,
        descending: Boolean,
        showHidden: Boolean,
        query: String
    ): List<FsEntry> = withContext(Dispatchers.IO) {
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val q = query.trim().lowercase()
        val raw = dir.listFiles().orEmpty()
            .filter { showHidden || !it.name.startsWith(".") }
            .filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .map { f ->
                FsEntry(
                    file = f,
                    isDir = f.isDirectory,
                    mediaType = if (f.isDirectory) null else classifyFile(f),
                    sizeBytes = if (f.isDirectory) 0L else f.length(),
                    lastModified = f.lastModified(),
                    childCount = if (f.isDirectory) f.listFiles()?.size ?: 0 else 0
                )
            }

        val comparator: Comparator<FsEntry> = when (sortMode) {
            1 -> compareBy<FsEntry> { it.lastModified }
            2 -> compareBy<FsEntry> { it.sizeBytes }
            3 -> compareBy<FsEntry> { it.mediaType?.ordinal ?: -1 }.thenBy { it.file.name.lowercase() }
            else -> compareBy<FsEntry> { it.file.name.lowercase() }
        }
        val finalComp = if (descending) comparator.reversed() else comparator
        val dirs = raw.filter { it.isDir }.sortedWith(finalComp)
        val files = raw.filter { !it.isDir }.sortedWith(finalComp)
        dirs + files
    }

    fun uniqueTarget(dir: File, originalName: String): File {
        var candidate = File(dir, originalName)
        if (!candidate.exists()) return candidate
        val dot = originalName.lastIndexOf('.')
        val base = if (dot > 0) originalName.substring(0, dot) else originalName
        val ext = if (dot > 0) originalName.substring(dot) else ""
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    suspend fun copyFiles(sources: List<File>, destDir: File): OpResult = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        var ok = 0
        var failed = 0
        for (src in sources) {
            runCatching {
                val target = uniqueTarget(destDir, src.name)
                if (src.isDirectory) src.copyRecursively(target, overwrite = false)
                else src.copyTo(target, overwrite = false)
            }.onSuccess { ok++ }.onFailure { failed++ }
        }
        OpResult(ok, failed, if (failed == 0) "$ok kopiert" else "$ok kopiert, $failed fehlgeschlagen")
    }

    suspend fun moveFiles(sources: List<File>, destDir: File): OpResult = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        var ok = 0
        var failed = 0
        for (src in sources) {
            runCatching {
                val target = uniqueTarget(destDir, src.name)
                if (!src.renameTo(target)) {
                    if (src.isDirectory) src.copyRecursively(target, overwrite = false)
                    else src.copyTo(target, overwrite = false)
                    src.deleteRecursively()
                }
            }.onSuccess { ok++ }.onFailure { failed++ }
        }
        OpResult(ok, failed, if (failed == 0) "$ok verschoben" else "$ok verschoben, $failed fehlgeschlagen")
    }

    suspend fun deleteFiles(targets: List<File>): OpResult = withContext(Dispatchers.IO) {
        var ok = 0
        var failed = 0
        for (f in targets) {
            if (runCatching { f.deleteRecursively() }.getOrDefault(false)) ok++ else failed++
        }
        OpResult(ok, failed, if (failed == 0) "$ok gelöscht" else "$ok gelöscht, $failed fehlgeschlagen")
    }

    suspend fun renameFile(file: File, newName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = safeFileName(newName)
            val dest = File(file.parentFile ?: return@runCatching file, clean)
            if (file.renameTo(dest)) dest else error("Umbenennen fehlgeschlagen")
        }
    }

    suspend fun createFolder(parent: File, name: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(parent, safeFileName(name))
            if (dir.exists() || dir.mkdirs()) dir else error("Ordner konnte nicht erstellt werden")
        }
    }

    /**
     * Two-layer Playlist = Folder assignment executor (fixes Z1, Z2, Z4, Z5).
     */
    suspend fun executeAssignToDisk(
        context: Context,
        media: MediaFileEntity,
        playlist: MediaCollectionEntity,
        duplicatePolicy: DuplicatePolicy,
        m3uRelative: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val action = playlist.assignmentAction
            if (action == AssignmentAction.REFERENCE || action == AssignmentAction.UNSET) {
                return@runCatching "Verknüpft mit „${playlist.name}“"
            }

            val destDir = playlistFolderFor(context, playlist.name, playlist.folderPath)
            val uri = Uri.parse(media.uriString)

            when (action) {
                AssignmentAction.M3U -> {
                    val m3u = m3uFileFor(destDir, playlist.name)
                    val entryPath = resolveM3uEntry(destDir, media, m3uRelative)
                    val existingLines = if (m3u.exists()) m3u.readLines().toMutableList() else mutableListOf("#EXTM3U")
                    if (existingLines.none { it.trim() == entryPath }) {
                        existingLines.add("#EXTINF:${(media.durationMs / 1000L).coerceAtLeast(-1)},${media.name}")
                        existingLines.add(entryPath)
                        m3u.writeText(existingLines.joinToString("\n") + "\n")
                    }
                    "In ${m3u.name} eingetragen"
                }

                AssignmentAction.COPY -> {
                    val rawTarget = File(destDir, safeFileName(media.name))
                    val target = when {
                        !rawTarget.exists() -> rawTarget
                        duplicatePolicy == DuplicatePolicy.SKIP -> return@runCatching "Bereits in „${playlist.name}“ vorhanden"
                        duplicatePolicy == DuplicatePolicy.OVERWRITE -> rawTarget
                        else -> uniqueTarget(destDir, safeFileName(media.name))
                    }
                    if (uri.scheme == "file" && uri.path != null) {
                        File(uri.path!!).copyTo(target, overwrite = true)
                    } else {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            target.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("Quelldatei nicht lesbar")
                    }
                    "Kopie in „${playlist.name}“ gespeichert"
                }

                else -> "Verknüpft"
            }
        }
    }

    suspend fun executeUnassignFromDisk(
        context: Context,
        media: MediaFileEntity,
        playlist: MediaCollectionEntity,
        deleteCopyIfPresent: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = playlistFolderFor(context, playlist.name, playlist.folderPath)
            // Always clean M3U entry if present
            val m3u = m3uFileFor(destDir, playlist.name)
            if (m3u.exists()) {
                val lines = m3u.readLines()
                val filtered = mutableListOf<String>()
                var i = 0
                while (i < lines.size) {
                    val line = lines[i]
                    val nextLine = lines.getOrNull(i + 1)
                    val matchesThis = line.contains(media.name) || (nextLine != null && nextLine.contains(media.name))
                    if (line.startsWith("#EXTINF:") && nextLine != null && nextLine.contains(media.name)) {
                        i += 2
                    } else if (!line.startsWith("#") && matchesThis) {
                        i += 1
                    } else {
                        filtered.add(line)
                        i += 1
                    }
                }
                m3u.writeText(filtered.joinToString("\n") + "\n")
            }

            if (deleteCopyIfPresent) {
                val copyFile = File(destDir, safeFileName(media.name))
                if (copyFile.exists()) {
                    copyFile.delete()
                    return@runCatching "Aus „${playlist.name}“ inkl. Kopie entfernt"
                }
            }
            "Aus „${playlist.name}“ entfernt"
        }
    }

    fun copyExistsInPlaylist(context: Context, media: MediaFileEntity, playlist: MediaCollectionEntity): Boolean {
        if (playlist.assignmentAction != AssignmentAction.COPY) return false
        val destDir = File(
            playlist.folderPath.ifBlank { File(playlistsRoot(context), safeFileName(playlist.name)).absolutePath }
        )
        return File(destDir, safeFileName(media.name)).exists()
    }

    private fun resolveM3uEntry(playlistDir: File, media: MediaFileEntity, relative: Boolean): String {
        val uri = Uri.parse(media.uriString)
        if (relative && uri.scheme == "file" && uri.path != null) {
            val srcFile = File(uri.path!!)
            runCatching {
                return srcFile.relativeTo(playlistDir).path
            }
        }
        return uri.path ?: media.uriString
    }
}
