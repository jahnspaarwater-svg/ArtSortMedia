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

    fun trashRoot(context: Context): File =
        File(workspaceRoot(context), ".Trash").apply { mkdirs() }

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
        query: String,
        foldersFirst: Boolean = true,
        typeFilter: String = "ALL"
    ): List<FsEntry> = withContext(Dispatchers.IO) {
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val q = query.trim().lowercase()
        val isTrashView = dir.name == ".Trash"
        val raw = dir.listFiles().orEmpty()
            .filter { isTrashView || showHidden || !it.name.startsWith(".") }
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
            .filter { entry ->
                if (entry.isDir) return@filter true
                when (typeFilter) {
                    "IMAGE" -> entry.mediaType == MediaType.IMAGE
                    "VIDEO" -> entry.mediaType == MediaType.VIDEO
                    "AUDIO" -> entry.mediaType == MediaType.AUDIO
                    "TEXT" -> entry.mediaType == MediaType.TEXT
                    "M3U" -> entry.file.extension.equals("m3u", true) || entry.file.extension.equals("m3u8", true)
                    "3D" -> {
                        val ln = entry.file.name.lowercase()
                        ln.endsWith(".stl") || ln.endsWith(".obj") || ln.endsWith(".step") ||
                            ln.endsWith(".stp") || ln.endsWith(".cad.json") || ln.endsWith("_preview.gif") || ln.endsWith(".gif")
                    }
                    else -> true
                }
            }

        val comparator: Comparator<FsEntry> = when (sortMode) {
            1 -> compareBy<FsEntry> { it.lastModified }
            2 -> compareBy<FsEntry> { it.sizeBytes }
            3 -> compareBy<FsEntry> { it.mediaType?.ordinal ?: -1 }.thenBy { it.file.name.lowercase() }
            else -> compareBy<FsEntry> { it.file.name.lowercase() }
        }
        val finalComp = if (descending) comparator.reversed() else comparator
        if (foldersFirst) {
            val dirs = raw.filter { it.isDir }.sortedWith(finalComp)
            val files = raw.filter { !it.isDir }.sortedWith(finalComp)
            dirs + files
        } else {
            raw.sortedWith(finalComp)
        }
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

    enum class FileConflictPolicy {
        OVERWRITE,
        RENAME,
        SKIP
    }

    data class DashboardSummary(
        val totalBytes: Long = 0L,
        val totalFiles: Int = 0,
        val imageCount: Int = 0,
        val imageBytes: Long = 0L,
        val videoCount: Int = 0,
        val videoBytes: Long = 0L,
        val audioCount: Int = 0,
        val audioBytes: Long = 0L,
        val textCount: Int = 0,
        val textBytes: Long = 0L,
        val archiveCount: Int = 0,
        val archiveBytes: Long = 0L,
        val playlistCount: Int = 0,
        val recentCount: Int = 0,
        val largeCount: Int = 0
    )

    suspend fun computeDashboardSummary(rootDir: File): DashboardSummary = withContext(Dispatchers.IO) {
        if (!rootDir.exists()) return@withContext DashboardSummary()
        val now = System.currentTimeMillis()
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        val largeThreshold = 5L * 1024L * 1024L

        var totalBytes = 0L
        var totalFiles = 0
        var imageCount = 0; var imageBytes = 0L
        var videoCount = 0; var videoBytes = 0L
        var audioCount = 0; var audioBytes = 0L
        var textCount = 0; var textBytes = 0L
        var archiveCount = 0; var archiveBytes = 0L
        var playlistCount = 0
        var recentCount = 0
        var largeCount = 0

        rootDir.walkTopDown()
            .onEnter { dir -> dir.name != ".Trash" && dir.name != ".icons" }
            .filter { it.isFile && !it.name.startsWith(".") }
            .forEach { f ->
                val len = f.length()
                val ext = f.extension.lowercase()
                totalFiles++
                totalBytes += len
                if (now - f.lastModified() <= sevenDaysMs) recentCount++
                if (len >= largeThreshold) largeCount++
                when {
                    ext == "zip" || ext == "rar" || ext == "7z" || ext == "tar" || ext == "gz" -> {
                        archiveCount++; archiveBytes += len
                    }
                    ext == "m3u" || ext == "m3u8" -> {
                        playlistCount++
                        textCount++; textBytes += len
                    }
                    else -> when (classifyFile(f)) {
                        MediaType.IMAGE -> { imageCount++; imageBytes += len }
                        MediaType.VIDEO -> { videoCount++; videoBytes += len }
                        MediaType.AUDIO -> { audioCount++; audioBytes += len }
                        MediaType.TEXT -> { textCount++; textBytes += len }
                        null -> Unit
                    }
                }
            }

        DashboardSummary(
            totalBytes = totalBytes,
            totalFiles = totalFiles,
            imageCount = imageCount,
            imageBytes = imageBytes,
            videoCount = videoCount,
            videoBytes = videoBytes,
            audioCount = audioCount,
            audioBytes = audioBytes,
            textCount = textCount,
            textBytes = textBytes,
            archiveCount = archiveCount,
            archiveBytes = archiveBytes,
            playlistCount = playlistCount,
            recentCount = recentCount,
            largeCount = largeCount
        )
    }

    /**
     * Recursive deep search across [searchRoot] with query, type/smart category,
     * minimum size, and recency filters.
     */
    suspend fun deepSearchEntries(
        searchRoot: File,
        sortMode: Int,
        descending: Boolean,
        showHidden: Boolean,
        query: String,
        typeFilter: String = "ALL",
        minSizeBytes: Long = 0L,
        maxAgeDays: Int = 0
    ): List<FsEntry> = withContext(Dispatchers.IO) {
        if (!searchRoot.exists() || !searchRoot.isDirectory) return@withContext emptyList()
        val q = query.trim().lowercase()
        val now = System.currentTimeMillis()
        val maxAgeMs = if (maxAgeDays > 0) maxAgeDays.toLong() * 24L * 60L * 60L * 1000L else 0L
        val largeThreshold = 5L * 1024L * 1024L
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L

        val raw = searchRoot.walkTopDown()
            .onEnter { dir ->
                dir.absolutePath == searchRoot.absolutePath ||
                    (dir.name != ".Trash" && dir.name != ".icons" && (showHidden || !dir.name.startsWith(".")))
            }
            .filter { it.absolutePath != searchRoot.absolutePath }
            .filter { showHidden || !it.name.startsWith(".") }
            .filter { f ->
                // In smart category views or size/date filters, return files only
                if (typeFilter != "ALL" || minSizeBytes > 0L || maxAgeDays > 0) f.isFile else true
            }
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
            .filter { entry ->
                if (minSizeBytes > 0L && entry.sizeBytes < minSizeBytes) return@filter false
                if (maxAgeMs > 0L && (now - entry.lastModified) > maxAgeMs) return@filter false
                if (entry.isDir) return@filter typeFilter == "ALL"
                val ext = entry.file.extension.lowercase()
                when (typeFilter) {
                    "IMAGE" -> entry.mediaType == MediaType.IMAGE
                    "VIDEO" -> entry.mediaType == MediaType.VIDEO
                    "AUDIO" -> entry.mediaType == MediaType.AUDIO
                    "TEXT" -> entry.mediaType == MediaType.TEXT
                    "M3U" -> ext == "m3u" || ext == "m3u8"
                    "3D" -> {
                        val ln = entry.file.name.lowercase()
                        ln.endsWith(".stl") || ln.endsWith(".obj") || ln.endsWith(".step") ||
                            ln.endsWith(".stp") || ln.endsWith(".cad.json") || ln.endsWith("_preview.gif") || ln.endsWith(".gif")
                    }
                    "ARCHIVE" -> ext in setOf("zip", "rar", "7z", "tar", "gz")
                    "RECENT" -> (now - entry.lastModified) <= sevenDaysMs
                    "LARGE" -> entry.sizeBytes >= largeThreshold
                    else -> true
                }
            }
            .toList()

        val comparator: Comparator<FsEntry> = when {
            typeFilter == "RECENT" -> compareByDescending<FsEntry> { it.lastModified }
            typeFilter == "LARGE" -> compareByDescending<FsEntry> { it.sizeBytes }
            else -> {
                val base: Comparator<FsEntry> = when (sortMode) {
                    1 -> compareBy<FsEntry> { it.lastModified }
                    2 -> compareBy<FsEntry> { it.sizeBytes }
                    3 -> compareBy<FsEntry> { it.mediaType?.ordinal ?: -1 }.thenBy { it.file.name.lowercase() }
                    else -> compareBy<FsEntry> { it.file.name.lowercase() }
                }
                if (descending) base.reversed() else base
            }
        }
        raw.sortedWith(comparator)
    }

    fun findTransferConflicts(sources: List<File>, destDir: File, isMove: Boolean): List<Pair<File, File>> {
        return sources.mapNotNull { src ->
            val target = File(destDir, src.name)
            val sameFile = runCatching { src.canonicalPath == target.canonicalPath }.getOrDefault(false)
            if (target.exists() && !(sameFile && !isMove)) {
                src to target
            } else null
        }
    }

    suspend fun executeTransferWithPolicies(
        sources: List<File>,
        destDir: File,
        isMove: Boolean,
        policies: Map<String, FileConflictPolicy>,
        defaultPolicy: FileConflictPolicy = FileConflictPolicy.RENAME
    ): OpResult = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        var ok = 0
        var skipped = 0
        var failed = 0
        for (src in sources) {
            runCatching {
                val rawTarget = File(destDir, src.name)
                val sameFile = runCatching { src.canonicalPath == rawTarget.canonicalPath }.getOrDefault(false)
                if (sameFile && isMove) {
                    skipped++
                    return@runCatching
                }
                val policy = policies[src.absolutePath] ?: defaultPolicy
                val target: File = when {
                    !rawTarget.exists() -> rawTarget
                    sameFile && !isMove -> uniqueTarget(destDir, src.name)
                    policy == FileConflictPolicy.SKIP -> {
                        skipped++
                        return@runCatching
                    }
                    policy == FileConflictPolicy.OVERWRITE -> {
                        if (rawTarget.isDirectory) rawTarget.deleteRecursively()
                        rawTarget
                    }
                    else -> uniqueTarget(destDir, src.name)
                }

                if (isMove) {
                    if (target.exists() && policy == FileConflictPolicy.OVERWRITE) target.deleteRecursively()
                    if (!src.renameTo(target)) {
                        if (src.isDirectory) src.copyRecursively(target, overwrite = true)
                        else src.copyTo(target, overwrite = true)
                        src.deleteRecursively()
                    }
                } else {
                    if (src.isDirectory) src.copyRecursively(target, overwrite = true)
                    else src.copyTo(target, overwrite = true)
                }
                ok++
            }.onFailure { failed++ }
        }
        val verb = if (isMove) "verschoben" else "kopiert"
        val parts = buildList {
            if (ok > 0) add("$ok $verb")
            if (skipped > 0) add("$skipped übersprungen")
            if (failed > 0) add("$failed fehlgeschlagen")
        }
        OpResult(ok, failed, parts.joinToString(", ").ifBlank { "Keine Änderungen" })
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
     * Creates any file (.txt, .md, .m3u, .json, .csv, or custom extension) directly in [parent].
     */
    suspend fun createNewFile(
        parent: File,
        rawName: String,
        extension: String,
        initialContent: String = ""
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            parent.mkdirs()
            val cleanBase = safeFileName(rawName)
            val cleanExt = extension.trim().removePrefix(".")
            val finalName = if (cleanExt.isNotBlank() && !cleanBase.endsWith(".$cleanExt", ignoreCase = true)) {
                "$cleanBase.$cleanExt"
            } else cleanBase
            val target = uniqueTarget(parent, finalName)
            val content = when {
                initialContent.isNotEmpty() -> initialContent
                finalName.endsWith(".m3u", true) -> "#EXTM3U\n"
                finalName.endsWith(".json", true) -> "{\n  \"name\": \"$cleanBase\"\n}\n"
                finalName.endsWith(".csv", true) -> "Name,Notiz\n"
                else -> ""
            }
            target.writeText(content)
            target
        }
    }

    /**
     * Moves files safely into `SwipeDeckWorkspace/.Trash/` so they can be restored anytime.
     */
    suspend fun moveToTrash(context: Context, targets: List<File>): OpResult = withContext(Dispatchers.IO) {
        val trash = trashRoot(context)
        var ok = 0
        var failed = 0
        for (src in targets) {
            runCatching {
                val dest = uniqueTarget(trash, src.name)
                if (!src.renameTo(dest)) {
                    if (src.isDirectory) src.copyRecursively(dest, overwrite = false)
                    else src.copyTo(dest, overwrite = false)
                    src.deleteRecursively()
                }
            }.onSuccess { ok++ }.onFailure { failed++ }
        }
        OpResult(ok, failed, if (failed == 0) "$ok in Papierkorb verschoben" else "$ok in Papierkorb, $failed fehlgeschlagen")
    }

    /**
     * Restores files from `.Trash` back to the workspace root (or media subfolder by file type).
     */
    suspend fun restoreFromTrash(context: Context, targets: List<File>): OpResult = withContext(Dispatchers.IO) {
        val root = workspaceRoot(context)
        var ok = 0
        var failed = 0
        for (src in targets) {
            runCatching {
                val subDir = if (src.isDirectory) root else when (classifyFile(src)) {
                    MediaType.IMAGE -> File(root, "Bilder")
                    MediaType.VIDEO -> File(root, "Videos")
                    MediaType.AUDIO -> File(root, "Audio")
                    MediaType.TEXT -> if (src.extension.equals("m3u", true)) File(root, "Playlists") else File(root, "Texte")
                    null -> root
                }.apply { mkdirs() }
                val dest = uniqueTarget(subDir, src.name)
                if (!src.renameTo(dest)) {
                    if (src.isDirectory) src.copyRecursively(dest, overwrite = false)
                    else src.copyTo(dest, overwrite = false)
                    src.deleteRecursively()
                }
            }.onSuccess { ok++ }.onFailure { failed++ }
        }
        OpResult(ok, failed, if (failed == 0) "$ok wiederhergestellt" else "$ok wiederhergestellt, $failed fehlgeschlagen")
    }

    suspend fun emptyTrash(context: Context): OpResult = withContext(Dispatchers.IO) {
        val trash = trashRoot(context)
        val items = trash.listFiles().orEmpty().toList()
        deleteFiles(items)
    }

    /**
     * Batch renames multiple files with optional prefix, find/replace, and sequential numbering.
     */
    suspend fun batchRenameFiles(
        files: List<File>,
        prefix: String,
        findText: String,
        replaceText: String,
        addNumbering: Boolean,
        startNumber: Int = 1
    ): OpResult = withContext(Dispatchers.IO) {
        var ok = 0
        var failed = 0
        files.forEachIndexed { idx, file ->
            runCatching {
                val parent = file.parentFile ?: error("Kein Elternordner")
                val dot = if (!file.isDirectory) file.name.lastIndexOf('.') else -1
                val stem = if (dot > 0) file.name.substring(0, dot) else file.name
                val ext = if (dot > 0) file.name.substring(dot) else ""
                val replaced = if (findText.isNotEmpty()) stem.replace(findText, replaceText) else stem
                val numPart = if (addNumbering) String.format("%02d_", startNumber + idx) else ""
                val newName = safeFileName("$numPart$prefix$replaced$ext")
                if (newName != file.name) {
                    val dest = uniqueTarget(parent, newName)
                    if (!file.renameTo(dest)) error("Umbenennen fehlgeschlagen")
                }
            }.onSuccess { ok++ }.onFailure { failed++ }
        }
        OpResult(ok, failed, if (failed == 0) "$ok Dateien umbenannt" else "$ok umbenannt, $failed fehlgeschlagen")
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

                AssignmentAction.MOVE -> {
                    val moveRes = executeMoveToPlaylistFolder(context, media, playlist, duplicatePolicy)
                    moveRes.getOrThrow().message
                }

                else -> "Verknüpft"
            }
        }
    }

    data class MoveToPlaylistResult(
        val message: String,
        val newUriString: String?,
        val newFolderPath: String?,
        val newName: String?
    )

    suspend fun executeMoveToPlaylistFolder(
        context: Context,
        media: MediaFileEntity,
        playlist: MediaCollectionEntity,
        duplicatePolicy: DuplicatePolicy
    ): Result<MoveToPlaylistResult> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = playlistFolderFor(context, playlist.name, playlist.folderPath)
            val uri = Uri.parse(media.uriString)
            val srcFile = if (uri.scheme == "file" && uri.path != null) File(uri.path!!) else null

            // Already inside target folder?
            if (srcFile != null && srcFile.parentFile?.canonicalPath == destDir.canonicalPath) {
                return@runCatching MoveToPlaylistResult(
                    message = "Bereits in „${playlist.name}“",
                    newUriString = null,
                    newFolderPath = null,
                    newName = null
                )
            }

            val rawTarget = File(destDir, safeFileName(media.name))
            val target = when {
                !rawTarget.exists() -> rawTarget
                duplicatePolicy == DuplicatePolicy.SKIP -> return@runCatching MoveToPlaylistResult(
                    message = "Bereits in „${playlist.name}“ vorhanden",
                    newUriString = null,
                    newFolderPath = null,
                    newName = null
                )
                duplicatePolicy == DuplicatePolicy.OVERWRITE -> rawTarget
                else -> uniqueTarget(destDir, safeFileName(media.name))
            }

            if (srcFile != null && srcFile.exists()) {
                val renamed = srcFile.renameTo(target)
                if (!renamed) {
                    srcFile.copyTo(target, overwrite = true)
                    runCatching { srcFile.delete() }
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Quelldatei nicht lesbar")
                // Best-effort cleanup of original content URI if owned/writable
                runCatching { context.contentResolver.delete(uri, null, null) }
            }

            MoveToPlaylistResult(
                message = "In „${playlist.name}“ verschoben",
                newUriString = Uri.fromFile(target).toString(),
                newFolderPath = destDir.absolutePath,
                newName = target.name
            )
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
