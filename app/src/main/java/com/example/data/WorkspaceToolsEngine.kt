package com.example.data

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipEntryInfo(
    val entryName: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val compressedBytes: Long,
    val lastModified: Long
)

data class FilePropertiesInfo(
    val files: List<File>,
    val title: String,
    val relativePath: String,
    val absolutePath: String,
    val totalFiles: Int,
    val totalFolders: Int,
    val totalBytes: Long,
    val lastModified: Long,
    val mimeHint: String,
    val mediaDurationMs: Long = 0L,
    val mediaResolution: String = "",
    val mediaBitrateKbps: Int = 0,
    val canHash: Boolean = false,
    val md5: String = "",
    val sha256: String = ""
)

data class DuplicateGroup(
    val hashShort: String,
    val sizeBytes: Long,
    val files: List<File>
) {
    val reclaimableBytes: Long get() = sizeBytes * (files.size - 1).coerceAtLeast(0)
}

data class StorageCategoryStat(
    val label: String,
    val bytes: Long,
    val count: Int,
    val colorHex: Long
)

data class StorageBreakdown(
    val totalBytes: Long,
    val totalFiles: Int,
    val categories: List<StorageCategoryStat>,
    val largestFiles: List<File>
)

/**
 * Off-Main-Thread Explorer Power Tools:
 * - Real ZIP compression, archive browsing & Zip-Slip-safe selective/full extraction
 * - File & Media Properties Inspector + MD5/SHA-256 checksum verification
 * - Two-phase SHA-256 Duplicate File Finder (fast size grouping + exact byte hash)
 * - Workspace Storage Analyzer by media category
 */
object WorkspaceToolsEngine {

    suspend fun listZipEntries(zipFile: File): Result<List<ZipEntryInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val result = mutableListOf<ZipEntryInfo>()
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val cleanName = entry.name.trimStart('/')
                    if (cleanName.isNotBlank() && !cleanName.contains("..")) {
                        result += ZipEntryInfo(
                            entryName = cleanName,
                            isDirectory = entry.isDirectory || cleanName.endsWith("/"),
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            compressedBytes = entry.compressedSize.coerceAtLeast(0L),
                            lastModified = entry.time.coerceAtLeast(0L)
                        )
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            result.sortedWith(compareBy<ZipEntryInfo> { !it.isDirectory }.thenBy { it.entryName.lowercase() })
        }
    }

    /**
     * Selectively extracts only the chosen [selectedEntryNames] from [zipFile] into [destDir]
     * with strict Zip-Slip canonical path validation.
     */
    suspend fun extractSelectedZipEntries(
        zipFile: File,
        selectedEntryNames: Set<String>,
        destDir: File
    ): Result<Pair<File, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            require(selectedEntryNames.isNotEmpty()) { "Keine Einträge ausgewählt" }
            val outDir = FileOperations.uniqueTarget(destDir, "${zipFile.nameWithoutExtension}_Auswahl").apply { mkdirs() }
            val canonicalRoot = outDir.canonicalPath + File.separator
            var extractedCount = 0
            val buffer = ByteArray(8192)

            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val normalized = entry.name.trimStart('/')
                    val matchesSelection = selectedEntryNames.any { sel ->
                        normalized == sel || (sel.endsWith("/") && normalized.startsWith(sel))
                    }
                    if (matchesSelection && !entry.isDirectory) {
                        val outFile = File(outDir, normalized)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalRoot) && canonicalOut != outDir.canonicalPath) {
                            error("Unsicherer ZIP-Pfad blockiert: $normalized")
                        }
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                            var read: Int
                            while (zis.read(buffer).also { read = it } != -1) {
                                bos.write(buffer, 0, read)
                            }
                        }
                        extractedCount++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            outDir to extractedCount
        }
    }

    suspend fun inspectFiles(files: List<File>, workspaceRoot: File): FilePropertiesInfo = withContext(Dispatchers.IO) {
        val valid = files.filter { it.exists() }
        if (valid.isEmpty()) {
            return@withContext FilePropertiesInfo(
                files = emptyList(),
                title = "Keine Auswahl",
                relativePath = "",
                absolutePath = "",
                totalFiles = 0,
                totalFolders = 0,
                totalBytes = 0L,
                lastModified = 0L,
                mimeHint = ""
            )
        }

        var fileCount = 0
        var folderCount = 0
        var totalBytes = 0L
        var latestMod = 0L

        valid.forEach { target ->
            if (target.isDirectory) {
                folderCount++
                target.walkTopDown().forEach { child ->
                    if (child.isFile) {
                        fileCount++
                        totalBytes += child.length()
                    } else if (child.absolutePath != target.absolutePath) {
                        folderCount++
                    }
                    if (child.lastModified() > latestMod) latestMod = child.lastModified()
                }
            } else {
                fileCount++
                totalBytes += target.length()
                if (target.lastModified() > latestMod) latestMod = target.lastModified()
            }
        }

        val single = valid.singleOrNull()
        val relPath = single?.let { f ->
            runCatching { "Workspace/${f.relativeTo(workspaceRoot).path}" }.getOrDefault(f.name)
        } ?: "${valid.size} ausgewählte Elemente"

        var durationMs = 0L
        var resolution = ""
        var bitrateKbps = 0
        var mimeHint = if (single == null) "Mehrfachauswahl" else if (single.isDirectory) "Ordner" else ".${single.extension.lowercase().ifBlank { "datei" }}"

        if (single != null && single.isFile) {
            val type = FileOperations.classifyFile(single)
            when (type) {
                MediaType.IMAGE -> {
                    mimeHint = "Bild (${single.extension.uppercase()})"
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(single.absolutePath, opts)
                        if (opts.outWidth > 0 && opts.outHeight > 0) {
                            resolution = "${opts.outWidth} × ${opts.outHeight} px"
                        }
                    }
                }
                MediaType.VIDEO, MediaType.AUDIO -> {
                    mimeHint = if (type == MediaType.VIDEO) "Video (${single.extension.uppercase()})" else "Audio (${single.extension.uppercase()})"
                    val retriever = MediaMetadataRetriever()
                    runCatching {
                        retriever.setDataSource(single.absolutePath)
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        bitrateKbps = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
                        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                        if (w > 0 && h > 0) resolution = "$w × $h px"
                    }
                    runCatching { retriever.release() }
                }
                MediaType.TEXT -> mimeHint = "Text / Dokument (${single.extension.uppercase()})"
                null -> if (single.extension.equals("zip", true)) mimeHint = "ZIP-Archiv"
            }
        }

        FilePropertiesInfo(
            files = valid,
            title = single?.name ?: "${valid.size} Elemente",
            relativePath = relPath,
            absolutePath = single?.absolutePath ?: valid.first().parent.orEmpty(),
            totalFiles = fileCount,
            totalFolders = folderCount,
            totalBytes = totalBytes,
            lastModified = latestMod,
            mimeHint = mimeHint,
            mediaDurationMs = durationMs,
            mediaResolution = resolution,
            mediaBitrateKbps = bitrateKbps,
            canHash = single != null && single.isFile
        )
    }

    suspend fun computeChecksums(file: File): Pair<String, String> = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext "" to ""
        runCatching {
            val md5 = MessageDigest.getInstance("MD5")
            val sha = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(16384)
            FileInputStream(file).use { fis ->
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    md5.update(buf, 0, read)
                    sha.update(buf, 0, read)
                }
            }
            val md5Hex = md5.digest().joinToString("") { "%02x".format(it) }
            val shaHex = sha.digest().joinToString("") { "%02x".format(it) }
            md5Hex to shaHex
        }.getOrDefault("" to "")
    }

    suspend fun zipFiles(sources: List<File>, destDir: File, archiveName: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(sources.isNotEmpty()) { "Keine Dateien ausgewählt" }
                destDir.mkdirs()
                val clean = FileOperations.safeFileName(archiveName).let {
                    if (it.endsWith(".zip", true)) it else "$it.zip"
                }
                val zipFile = FileOperations.uniqueTarget(destDir, clean)
                ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                    val buffer = ByteArray(8192)
                    fun addEntry(file: File, basePrefix: String) {
                        val entryName = if (basePrefix.isEmpty()) file.name else "$basePrefix/${file.name}"
                        if (file.isDirectory) {
                            val children = file.listFiles().orEmpty()
                            if (children.isEmpty()) {
                                zos.putNextEntry(ZipEntry("$entryName/"))
                                zos.closeEntry()
                            } else {
                                children.forEach { child -> addEntry(child, entryName) }
                            }
                        } else if (file.isFile && file.absolutePath != zipFile.absolutePath) {
                            zos.putNextEntry(ZipEntry(entryName))
                            BufferedInputStream(FileInputStream(file)).use { bis ->
                                var read: Int
                                while (bis.read(buffer).also { read = it } != -1) {
                                    zos.write(buffer, 0, read)
                                }
                            }
                            zos.closeEntry()
                        }
                    }
                    sources.forEach { src -> addEntry(src, "") }
                }
                zipFile
            }
        }

    /**
     * Extracts a `.zip` archive safely into a subfolder next to the archive,
     * defending strictly against Zip-Slip directory traversal attacks.
     */
    suspend fun unzipArchive(zipFile: File, parentDir: File): Result<Pair<File, Int>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outDir = FileOperations.uniqueTarget(parentDir, zipFile.nameWithoutExtension).apply { mkdirs() }
                val canonicalRoot = outDir.canonicalPath + File.separator
                var extractedCount = 0
                val buffer = ByteArray(8192)

                ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(outDir, entry.name)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalRoot) && canonicalOut != outDir.canonicalPath) {
                            error("Unsicherer ZIP-Pfad blockiert: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                                var read: Int
                                while (zis.read(buffer).also { read = it } != -1) {
                                    bos.write(buffer, 0, read)
                                }
                            }
                            extractedCount++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                outDir to extractedCount
            }
        }

    suspend fun findDuplicates(workspaceRoot: File): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        if (!workspaceRoot.exists()) return@withContext emptyList()
        val files = workspaceRoot.walkTopDown()
            .onEnter { dir -> dir.name != ".Trash" && dir.name != ".icons" }
            .filter { it.isFile && !it.name.startsWith(".") && it.length() > 0L }
            .toList()

        val sizeGroups = files.groupBy { it.length() }.filterValues { it.size >= 2 }
        val result = mutableListOf<DuplicateGroup>()

        for ((size, candidates) in sizeGroups) {
            val byHash = candidates.groupBy { sha256(it) }
            for ((hash, dupes) in byHash) {
                if (hash.isNotEmpty() && dupes.size >= 2) {
                    result += DuplicateGroup(
                        hashShort = hash.take(10),
                        sizeBytes = size,
                        files = dupes.sortedBy { it.lastModified() }
                    )
                }
            }
        }
        result.sortedByDescending { it.reclaimableBytes }
    }

    suspend fun analyzeStorage(workspaceRoot: File): StorageBreakdown = withContext(Dispatchers.IO) {
        if (!workspaceRoot.exists()) {
            return@withContext StorageBreakdown(0L, 0, emptyList(), emptyList())
        }
        val allFiles = workspaceRoot.walkTopDown()
            .filter { it.isFile }
            .toList()

        var audioBytes = 0L; var audioCount = 0
        var videoBytes = 0L; var videoCount = 0
        var imgBytes = 0L; var imgCount = 0
        var textBytes = 0L; var textCount = 0
        var trashBytes = 0L; var trashCount = 0
        var otherBytes = 0L; var otherCount = 0

        allFiles.forEach { f ->
            val len = f.length()
            val inTrash = f.absolutePath.contains("${File.separator}.Trash${File.separator}")
            if (inTrash) {
                trashBytes += len; trashCount++
            } else {
                when (FileOperations.classifyFile(f)) {
                    MediaType.AUDIO -> { audioBytes += len; audioCount++ }
                    MediaType.VIDEO -> { videoBytes += len; videoCount++ }
                    MediaType.IMAGE -> { imgBytes += len; imgCount++ }
                    MediaType.TEXT -> { textBytes += len; textCount++ }
                    null -> { otherBytes += len; otherCount++ }
                }
            }
        }

        val cats = listOf(
            StorageCategoryStat("Audio", audioBytes, audioCount, 0xFF34D399L),
            StorageCategoryStat("Videos", videoBytes, videoCount, 0xFF38BDF8L),
            StorageCategoryStat("Bilder", imgBytes, imgCount, 0xFFA78BFAL),
            StorageCategoryStat("Texte / MD", textBytes, textCount, 0xFFFBBF24L),
            StorageCategoryStat("Papierkorb", trashBytes, trashCount, 0xFFFB7185L),
            StorageCategoryStat("Sonstige / ZIP", otherBytes, otherCount, 0xFF94A3B8L)
        ).filter { it.count > 0 || it.bytes > 0L }

        val totalBytes = allFiles.sumOf { it.length() }
        val largest = allFiles
            .filterNot { it.absolutePath.contains("${File.separator}.icons${File.separator}") }
            .sortedByDescending { it.length() }
            .take(8)

        StorageBreakdown(
            totalBytes = totalBytes,
            totalFiles = allFiles.size,
            categories = cats,
            largestFiles = largest
        )
    }

    private fun sha256(file: File): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16384)
        FileInputStream(file).use { fis ->
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                md.update(buf, 0, read)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
}
