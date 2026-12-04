package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class SourceRecoveryReport(
    val title: String,
    val totalChecked: Int,
    val copiedCount: Int = 0,
    val skippedCount: Int = 0,
    val autoRepairedCount: Int = 0,
    val stillMissingCount: Int = 0,
    val outputFolderPath: String? = null,
    val repairedEntries: List<String> = emptyList(),
    val missingEntries: List<String> = emptyList()
)

/**
 * Automatic Missing-Source Finder, M3U/Library Auto-Repair Engine, and
 * 1-Click Playlist-to-Copies Converter.
 *
 * When a source file referenced by an `.m3u` playlist or Room media record is missing
 * (e.g., moved to another folder or slightly renamed), this engine automatically scans
 * the entire SwipeDeckWorkspace recursively:
 *  - Stage 1: Exact case-insensitive filename match
 *  - Stage 2: Normalized fuzzy stem match (ignoring leading numbers like `01_`, spaces, punctuation) + same extension/media type
 */
object PlaylistRecoveryEngine {

    private fun buildWorkspaceIndex(workspaceRoot: File): List<File> {
        if (!workspaceRoot.exists()) return emptyList()
        return workspaceRoot.walkTopDown()
            .onEnter { dir -> dir.name != ".Trash" && dir.name != ".icons" }
            .filter { it.isFile && !it.name.startsWith(".") }
            .toList()
    }

    private fun normalizeStem(name: String): String {
        val stem = name.substringBeforeLast('.')
        // Strip leading numbering like "01_", "02 - ", "1. "
        val noLeadingNum = stem.replace(Regex("^\\s*\\d+[\\s._-]+"), "")
        return noLeadingNum.lowercase().replace(Regex("[^a-z0-9äöüß]"), "")
    }

    /**
     * Attempts to automatically locate a missing file anywhere inside the workspace
     * or known Room entries.
     */
    fun findBestSourceMatch(
        missingRawPathOrName: String,
        expectedSizeBytes: Long = 0L,
        expectedMediaType: MediaType? = null,
        workspaceFiles: List<File>
    ): File? {
        val cleanName = missingRawPathOrName
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
        if (cleanName.isBlank()) return null

        // Stage 1: Exact case-insensitive filename match
        val exactMatches = workspaceFiles.filter { it.name.equals(cleanName, ignoreCase = true) }
        if (exactMatches.isNotEmpty()) {
            return if (expectedSizeBytes > 0L) {
                exactMatches.minByOrNull { abs(it.length() - expectedSizeBytes) }
            } else {
                exactMatches.first()
            }
        }

        // Stage 2: Normalized stem match + compatible extension or MediaType
        val targetNorm = normalizeStem(cleanName)
        if (targetNorm.length < 2) return null
        val targetExt = cleanName.substringAfterLast('.', "").lowercase()
        val targetType = expectedMediaType ?: FileOperations.classifyFile(File(cleanName))

        val fuzzyCandidates = workspaceFiles.filter { candidate ->
            val candNorm = normalizeStem(candidate.name)
            val nameSimilar = candNorm == targetNorm ||
                (targetNorm.length >= 4 && (candNorm.contains(targetNorm) || targetNorm.contains(candNorm)))
            if (!nameSimilar) return@filter false

            val extMatch = targetExt.isNotEmpty() && candidate.extension.equals(targetExt, ignoreCase = true)
            val typeMatch = targetType != null && FileOperations.classifyFile(candidate) == targetType
            extMatch || typeMatch
        }

        if (fuzzyCandidates.isEmpty()) return null
        return fuzzyCandidates.minWithOrNull(
            compareByDescending<File> { normalizeStem(it.name) == targetNorm }
                .thenByDescending { targetExt.isNotEmpty() && it.extension.equals(targetExt, ignoreCase = true) }
                .thenBy { if (expectedSizeBytes > 0L) abs(it.length() - expectedSizeBytes) else 0L }
        )
    }

    /**
     * Resolves an M3U line to an existing File if present on disk.
     */
    private fun resolveExistingM3uEntry(m3uParentDir: File, rawLine: String): File? {
        val trimmed = rawLine.trim()
        if (trimmed.isBlank() || trimmed.startsWith("#")) return null

        if (trimmed.startsWith("file://")) {
            val path = Uri.parse(trimmed).path
            if (path != null) {
                val f = File(path)
                if (f.exists() && f.isFile) return f
            }
        }
        val direct = File(trimmed)
        if (direct.isAbsolute && direct.exists() && direct.isFile) return direct

        val rel = File(m3uParentDir, trimmed).canonicalFile
        if (rel.exists() && rel.isFile) return rel

        return null
    }

    private fun formatM3uPath(m3uParentDir: File, file: File, relative: Boolean): String {
        if (relative) {
            runCatching { return file.relativeTo(m3uParentDir).path }
        }
        return file.absolutePath
    }

    /**
     * Scans an `.m3u` playlist file, automatically locates any missing/moved source files
     * across the workspace, rewrites repaired paths cleanly, and returns a full report.
     */
    suspend fun repairM3uFile(
        context: Context,
        m3uFile: File,
        m3uRelative: Boolean
    ): SourceRecoveryReport = withContext(Dispatchers.IO) {
        if (!m3uFile.exists()) {
            return@withContext SourceRecoveryReport(
                title = "Playlist nicht gefunden",
                totalChecked = 0,
                stillMissingCount = 1,
                missingEntries = listOf(m3uFile.name)
            )
        }
        val parentDir = m3uFile.parentFile ?: FileOperations.playlistsRoot(context)
        val index = buildWorkspaceIndex(FileOperations.workspaceRoot(context))
        val lines = m3uFile.readLines()
        val updatedLines = mutableListOf<String>()

        var total = 0
        var repaired = 0
        var missing = 0
        val repairedDetails = mutableListOf<String>()
        val missingNames = mutableListOf<String>()
        var modified = false

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                updatedLines.add(line)
                continue
            }
            total++
            val existing = resolveExistingM3uEntry(parentDir, trimmed)
            if (existing != null) {
                updatedLines.add(line)
            } else {
                val found = findBestSourceMatch(trimmed, workspaceFiles = index)
                if (found != null) {
                    val newPath = formatM3uPath(parentDir, found, m3uRelative)
                    updatedLines.add(newPath)
                    repaired++
                    modified = true
                    repairedDetails.add("${trimmed.substringAfterLast('/')} → ${found.parentFile?.name}/${found.name}")
                } else {
                    updatedLines.add(line)
                    missing++
                    missingNames.add(trimmed.substringAfterLast('/'))
                }
            }
        }

        if (modified) {
            m3uFile.writeText(updatedLines.joinToString("\n") + "\n")
        }

        SourceRecoveryReport(
            title = "M3U-Prüfung: ${m3uFile.name}",
            totalChecked = total,
            autoRepairedCount = repaired,
            stillMissingCount = missing,
            repairedEntries = repairedDetails,
            missingEntries = missingNames
        )
    }

    /**
     * Converts any `.m3u` playlist file into a real folder of file copies.
     * If a source is missing and [autoRepairMissing] is true, automatically locates it across
     * the workspace and repairs the `.m3u` path in-place while copying!
     */
    suspend fun convertM3uToCopies(
        context: Context,
        m3uFile: File,
        destDir: File,
        addTrackNumbers: Boolean,
        duplicatePolicy: DuplicatePolicy,
        autoRepairMissing: Boolean,
        m3uRelative: Boolean
    ): SourceRecoveryReport = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        val parentDir = m3uFile.parentFile ?: FileOperations.playlistsRoot(context)
        val index = if (autoRepairMissing) buildWorkspaceIndex(FileOperations.workspaceRoot(context)) else emptyList()
        val lines = if (m3uFile.exists()) m3uFile.readLines() else emptyList()
        val updatedLines = mutableListOf<String>()

        var total = 0
        var copied = 0
        var skipped = 0
        var repaired = 0
        var missing = 0
        val repairedDetails = mutableListOf<String>()
        val missingNames = mutableListOf<String>()
        var m3uModified = false
        var trackIndex = 1

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                updatedLines.add(line)
                continue
            }
            total++
            var sourceFile = resolveExistingM3uEntry(parentDir, trimmed)
            if (sourceFile == null && autoRepairMissing) {
                sourceFile = findBestSourceMatch(trimmed, workspaceFiles = index)
                if (sourceFile != null) {
                    repaired++
                    m3uModified = true
                    updatedLines.add(formatM3uPath(parentDir, sourceFile, m3uRelative))
                    repairedDetails.add("${trimmed.substringAfterLast('/')} → ${sourceFile.parentFile?.name}/${sourceFile.name}")
                } else {
                    updatedLines.add(line)
                }
            } else {
                updatedLines.add(line)
            }

            if (sourceFile == null) {
                missing++
                missingNames.add(trimmed.substringAfterLast('/'))
                continue
            }

            val baseName = FileOperations.safeFileName(sourceFile.name)
            val numberedName = if (addTrackNumbers) String.format("%02d_%s", trackIndex, baseName) else baseName
            trackIndex++

            val copyOutcome = copySingleFileWithPolicy(sourceFile, destDir, numberedName, duplicatePolicy)
            when (copyOutcome) {
                1 -> copied++
                0 -> skipped++
                else -> {
                    missing++
                    missingNames.add(sourceFile.name)
                }
            }
        }

        if (m3uModified) {
            runCatching { m3uFile.writeText(updatedLines.joinToString("\n") + "\n") }
        }

        SourceRecoveryReport(
            title = "Playlist → Kopien (${m3uFile.nameWithoutExtension})",
            totalChecked = total,
            copiedCount = copied,
            skippedCount = skipped,
            autoRepairedCount = repaired,
            stillMissingCount = missing,
            outputFolderPath = destDir.absolutePath,
            repairedEntries = repairedDetails,
            missingEntries = missingNames
        )
    }

    /**
     * Converts any App Playlist/Collection (Room memberships) into real file copies in [destDir],
     * automatically finding & repairing moved local source files if needed!
     */
    suspend fun convertCollectionToCopies(
        context: Context,
        dao: SwipeDeckDao,
        collection: MediaCollectionEntity,
        members: List<MediaFileEntity>,
        destDir: File,
        addTrackNumbers: Boolean,
        duplicatePolicy: DuplicatePolicy,
        autoRepairMissing: Boolean
    ): SourceRecoveryReport = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        val index = if (autoRepairMissing) buildWorkspaceIndex(FileOperations.workspaceRoot(context)) else emptyList()

        var copied = 0
        var skipped = 0
        var repaired = 0
        var missing = 0
        val repairedDetails = mutableListOf<String>()
        val missingNames = mutableListOf<String>()

        members.forEachIndexed { idx, media ->
            val uri = Uri.parse(media.uriString)
            val baseName = FileOperations.safeFileName(media.name)
            val targetName = if (addTrackNumbers) String.format("%02d_%s", idx + 1, baseName) else baseName

            if (uri.scheme == "file" && uri.path != null) {
                var srcFile = File(uri.path!!)
                if (!srcFile.exists() && autoRepairMissing) {
                    val found = findBestSourceMatch(
                        missingRawPathOrName = media.name,
                        expectedSizeBytes = media.sizeBytes,
                        expectedMediaType = media.mediaType,
                        workspaceFiles = index
                    )
                    if (found != null) {
                        srcFile = found
                        repaired++
                        repairedDetails.add("${media.name} → ${found.parentFile?.name}/${found.name}")
                        // Auto-repair the Room entity URI too!
                        dao.updateFile(
                            media.copy(
                                uriString = Uri.fromFile(found).toString(),
                                folderPath = found.parentFile?.absolutePath ?: media.folderPath,
                                sizeBytes = found.length()
                            )
                        )
                    }
                }
                if (!srcFile.exists()) {
                    missing++
                    missingNames.add(media.name)
                    return@forEachIndexed
                }
                when (copySingleFileWithPolicy(srcFile, destDir, targetName, duplicatePolicy)) {
                    1 -> copied++
                    0 -> skipped++
                    else -> {
                        missing++
                        missingNames.add(media.name)
                    }
                }
            } else {
                // Content URI (SAF / Photo Picker)
                val rawTarget = File(destDir, targetName)
                val finalTarget = when {
                    !rawTarget.exists() -> rawTarget
                    duplicatePolicy == DuplicatePolicy.SKIP -> {
                        skipped++
                        return@forEachIndexed
                    }
                    duplicatePolicy == DuplicatePolicy.OVERWRITE -> rawTarget
                    else -> FileOperations.uniqueTarget(destDir, targetName)
                }
                val ok = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        finalTarget.outputStream().use { out -> inp.copyTo(out) }
                    } ?: error("Nicht lesbar")
                    true
                }.getOrDefault(false)
                if (ok) copied++ else {
                    // Fallback: try locating a local workspace copy with same filename!
                    val fallback = if (autoRepairMissing) {
                        findBestSourceMatch(media.name, media.sizeBytes, media.mediaType, index)
                    } else null
                    if (fallback != null && copySingleFileWithPolicy(fallback, destDir, targetName, duplicatePolicy) == 1) {
                        repaired++
                        copied++
                        repairedDetails.add("${media.name} → ${fallback.parentFile?.name}/${fallback.name}")
                    } else {
                        missing++
                        missingNames.add(media.name)
                    }
                }
            }
        }

        SourceRecoveryReport(
            title = "Playlist → Kopien (${collection.name})",
            totalChecked = members.size,
            copiedCount = copied,
            skippedCount = skipped,
            autoRepairedCount = repaired,
            stillMissingCount = missing,
            outputFolderPath = destDir.absolutePath,
            repairedEntries = repairedDetails,
            missingEntries = missingNames
        )
    }

    /**
     * Global 1-tap health check & auto-repair across ALL Room media records and ALL `.m3u` files
     * inside the SwipeDeckWorkspace.
     */
    suspend fun repairEntireWorkspaceAndLibrary(
        context: Context,
        dao: SwipeDeckDao,
        m3uRelative: Boolean
    ): SourceRecoveryReport = withContext(Dispatchers.IO) {
        val root = FileOperations.workspaceRoot(context)
        val index = buildWorkspaceIndex(root)
        val allRoomFiles = dao.getAllFilesSync()

        var total = 0
        var repaired = 0
        var missing = 0
        val repairedDetails = mutableListOf<String>()
        val missingNames = mutableListOf<String>()

        // 1. Check & auto-relink all local file:// Room entries
        for (media in allRoomFiles) {
            val uri = Uri.parse(media.uriString)
            if (uri.scheme != "file" || uri.path == null) continue
            total++
            val f = File(uri.path!!)
            if (!f.exists()) {
                val found = findBestSourceMatch(media.name, media.sizeBytes, media.mediaType, index)
                if (found != null) {
                    dao.updateFile(
                        media.copy(
                            uriString = Uri.fromFile(found).toString(),
                            folderPath = found.parentFile?.absolutePath ?: media.folderPath,
                            sizeBytes = found.length()
                        )
                    )
                    repaired++
                    repairedDetails.add("Mediathek: ${media.name} → ${found.parentFile?.name}/${found.name}")
                } else {
                    missing++
                    missingNames.add("Mediathek: ${media.name}")
                }
            }
        }

        // 2. Check & auto-repair every .m3u file in workspace
        val m3uFiles = index.filter { it.extension.equals("m3u", true) || it.extension.equals("m3u8", true) }
        for (m3u in m3uFiles) {
            val rep = repairM3uFile(context, m3u, m3uRelative)
            total += rep.totalChecked
            repaired += rep.autoRepairedCount
            missing += rep.stillMissingCount
            repairedDetails.addAll(rep.repairedEntries.map { "${m3u.name}: $it" })
            missingNames.addAll(rep.missingEntries.map { "${m3u.name}: $it" })
        }

        SourceRecoveryReport(
            title = "Automatische Quellprüfung & Reparatur",
            totalChecked = total,
            autoRepairedCount = repaired,
            stillMissingCount = missing,
            repairedEntries = repairedDetails,
            missingEntries = missingNames
        )
    }

    /** Returns: 1 = copied, 0 = skipped, -1 = failed */
    private fun copySingleFileWithPolicy(
        src: File,
        destDir: File,
        targetName: String,
        duplicatePolicy: DuplicatePolicy
    ): Int {
        val rawTarget = File(destDir, targetName)
        val finalTarget = when {
            !rawTarget.exists() -> rawTarget
            duplicatePolicy == DuplicatePolicy.SKIP -> return 0
            duplicatePolicy == DuplicatePolicy.OVERWRITE -> rawTarget
            else -> FileOperations.uniqueTarget(destDir, targetName)
        }
        return runCatching {
            src.copyTo(finalTarget, overwrite = true)
            1
        }.getOrDefault(-1)
    }
}
