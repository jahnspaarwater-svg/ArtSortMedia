package com.example.data

import android.content.ComponentCallbacks2
import android.content.Context
import com.example.media.MemoryPressureGuard
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class StorageBucketInfo(
    val id: String,
    val label: String,
    val bytes: Long,
    val fileCount: Int,
    val accentHex: Long
)

data class StorageAuditReport(
    val buckets: List<StorageBucketInfo>,
    val totalWorkspaceBytes: Long,
    val cacheBytes: Long
)

data class DeltaBackupResult(
    val zipFile: File?,
    val changedFiles: Int,
    val skippedUnchanged: Int,
    val sizeKb: Long,
    val message: String
)

data class VaultNoteSummary(
    val file: File,
    val title: String,
    val updatedAt: Long,
    val sizeBytes: Long
)

/**
 * Lightweight System Resource Profiler, Incremental Delta Backup Engine,
 * and Zero-Permission PIN-Locked Private Vault.
 * Uses strictly bounded 16 KB stream buffers and zero persistent heap caches.
 */
object ResourceVaultAndDeltaBackupEngine {

    private const val VAULT_META_FILE = "swipedeck_vault_meta.json"
    private const val DELTA_MANIFEST_NAME = "delta_manifest.json"
    private const val VAULT_SALT = "SwipeDeckVault_v1_"

    // =========================================================================
    // 1. PER-MINI-APP STORAGE & CACHE PROFILER + 1-TAP CLEANER
    // =========================================================================

    fun auditStorage(context: Context, workspaceRoot: File): StorageAuditReport {
        val cacheBytes = dirStats(context.cacheDir).first
        val buckets = mutableListOf<StorageBucketInfo>()

        fun addDirBucket(id: String, label: String, dir: File, accent: Long) {
            val (b, c) = dirStats(dir)
            buckets.add(StorageBucketInfo(id, label, b, c, accent))
        }

        addDirBucket("cache", "App-Cache & Thumbnails", context.cacheDir, 0xFF34D399L)
        addDirBucket("cad", "3D-CAD & Baupläne", File(workspaceRoot, "CAD"), 0xFF2DD4BFL)
        addDirBucket("studio", "Multi-Track Exporte", File(workspaceRoot, "StudioExports"), 0xFFEC4899L)
        addDirBucket("notes", "Notizen & Kapitel", File(workspaceRoot, "Notes"), 0xFF818CF8L)
        addDirBucket("backups", "Backups & Delta-ZIPs", File(workspaceRoot, "Backups"), 0xFF38BDF8L)
        addDirBucket("vault", "Privat-Tresor (.nomedia)", File(workspaceRoot, "PrivateVault"), 0xFFF59E0BL)

        val totalWs = dirStats(workspaceRoot).first
        val accountedWs = buckets.filter { it.id != "cache" }.sumOf { it.bytes }
        val otherBytes = (totalWs - accountedWs).coerceAtLeast(0L)
        if (otherBytes > 0L) {
            buckets.add(StorageBucketInfo("other", "Weitere Medien & Projekte", otherBytes, 0, 0xFF94A3B8L))
        }

        return StorageAuditReport(
            buckets = buckets.sortedByDescending { it.bytes },
            totalWorkspaceBytes = totalWs,
            cacheBytes = cacheBytes
        )
    }

    fun cleanCachesAndFreeRam(context: Context): Long {
        val before = dirStats(context.cacheDir).first
        context.cacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        MemoryPressureGuard.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        val after = dirStats(context.cacheDir).first
        return (before - after).coerceAtLeast(0L)
    }

    private fun dirStats(dir: File): Pair<Long, Int> {
        if (!dir.exists()) return 0L to 0
        var bytes = 0L
        var count = 0
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            val children = cur.listFiles() ?: continue
            for (f in children) {
                if (f.isDirectory) stack.add(f)
                else {
                    bytes += f.length()
                    count++
                }
            }
        }
        return bytes to count
    }

    // =========================================================================
    // 2. INCREMENTAL DELTA BACKUP (ONLY CHANGED / NEW FILES -> FAST & TINY!)
    // =========================================================================

    fun runIncrementalDeltaBackup(workspaceRoot: File): DeltaBackupResult {
        val backupDir = File(workspaceRoot, "Backups").apply { mkdirs() }
        val manifestFile = File(backupDir, DELTA_MANIFEST_NAME)
        val prevManifest = if (manifestFile.exists()) {
            runCatching { JSONObject(manifestFile.readText()) }.getOrElse { JSONObject() }
        } else JSONObject()

        val newManifest = JSONObject()
        val changedFiles = mutableListOf<Pair<File, String>>()
        var skipped = 0

        val stack = ArrayDeque<File>()
        if (workspaceRoot.exists()) stack.add(workspaceRoot)
        val rootPath = workspaceRoot.absolutePath.trimEnd('/') + "/"

        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (f in children) {
                // Skip backup folder itself to avoid recursive zip bloat
                if (f.isDirectory) {
                    if (f.name.equals("Backups", ignoreCase = true)) continue
                    stack.add(f)
                } else {
                    val rel = f.absolutePath.removePrefix(rootPath)
                    val stamp = "${f.lastModified()}:${f.length()}"
                    newManifest.put(rel, stamp)
                    if (prevManifest.optString(rel) != stamp) {
                        changedFiles.add(f to rel)
                    } else {
                        skipped++
                    }
                }
            }
        }

        if (changedFiles.isEmpty()) {
            return DeltaBackupResult(
                zipFile = null,
                changedFiles = 0,
                skippedUnchanged = skipped,
                sizeKb = 0L,
                message = "Alles aktuell! 0 geänderte Dateien ($skipped unverändert übersprungen)."
            )
        }

        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val zipFile = File(backupDir, "SwipeDeck_Delta_$ts.zip")
        val copyBuf = ByteArray(16 * 1024) // Single reusable 16 KB buffer

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile), 32 * 1024)).use { zos ->
            for ((file, relPath) in changedFiles) {
                runCatching {
                    zos.putNextEntry(ZipEntry(relPath))
                    FileInputStream(file).use { fis ->
                        while (true) {
                            val r = fis.read(copyBuf)
                            if (r <= 0) break
                            zos.write(copyBuf, 0, r)
                        }
                    }
                    zos.closeEntry()
                }
            }
        }
        manifestFile.writeText(newManifest.toString())

        val sizeKb = (zipFile.length() / 1024L).coerceAtLeast(1L)
        return DeltaBackupResult(
            zipFile = zipFile,
            changedFiles = changedFiles.size,
            skippedUnchanged = skipped,
            sizeKb = sizeKb,
            message = "Delta-Backup fertig: ${changedFiles.size} neue/geänderte Dateien ($sizeKb KB), $skipped übersprungen."
        )
    }

    fun listDeltaBackups(workspaceRoot: File): List<File> {
        val dir = File(workspaceRoot, "Backups")
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    // =========================================================================
    // 3. ZERO-PERMISSION PIN-LOCKED PRIVATE VAULT (.nomedia + SHA-256 PIN)
    // =========================================================================

    fun hasVaultPin(context: Context): Boolean {
        val f = File(context.applicationContext.filesDir, VAULT_META_FILE)
        return f.exists() && runCatching { JSONObject(f.readText()).optString("pinHash").isNotBlank() }.getOrDefault(false)
    }

    fun setVaultPin(context: Context, pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length < 4) return false
        val hash = sha256(VAULT_SALT + clean)
        val obj = JSONObject().put("pinHash", hash).put("updatedAt", System.currentTimeMillis())
        File(context.applicationContext.filesDir, VAULT_META_FILE).writeText(obj.toString())
        return true
    }

    fun verifyVaultPin(context: Context, pin: String): Boolean {
        val f = File(context.applicationContext.filesDir, VAULT_META_FILE)
        if (!f.exists()) return false
        val saved = runCatching { JSONObject(f.readText()).optString("pinHash") }.getOrDefault("")
        return saved.isNotBlank() && saved == sha256(VAULT_SALT + pin.trim())
    }

    private fun vaultDir(workspaceRoot: File): File {
        val dir = File(workspaceRoot, "PrivateVault").apply { mkdirs() }
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun listVaultNotes(workspaceRoot: File): List<VaultNoteSummary> {
        val dir = vaultDir(workspaceRoot)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".vault") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                VaultNoteSummary(
                    file = f,
                    title = f.name.removeSuffix(".vault").replace('_', ' '),
                    updatedAt = f.lastModified(),
                    sizeBytes = f.length()
                )
            }
            ?: emptyList()
    }

    fun saveVaultNote(workspaceRoot: File, pin: String, title: String, content: String): File {
        val dir = vaultDir(workspaceRoot)
        val safe = title.trim().replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]"), "_").take(32).ifBlank { "Privat_${System.currentTimeMillis() % 10000}" }
        val out = File(dir, "$safe.vault")
        val keyBytes = sha256Bytes(VAULT_SALT + pin.trim())
        val plain = content.toByteArray(Charsets.UTF_8)
        out.writeBytes(xorStream(plain, keyBytes))
        return out
    }

    fun readVaultNote(file: File, pin: String): String {
        if (!file.exists()) return ""
        val keyBytes = sha256Bytes(VAULT_SALT + pin.trim())
        return String(xorStream(file.readBytes(), keyBytes), Charsets.UTF_8)
    }

    fun deleteVaultNote(file: File) {
        runCatching { file.delete() }
    }

    private fun xorStream(data: ByteArray, key: ByteArray): ByteArray {
        val out = ByteArray(data.size)
        for (i in data.indices) {
            out[i] = (data[i].toInt() xor key[i % key.size].toInt()).toByte()
        }
        return out
    }

    private fun sha256Bytes(input: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))

    private fun sha256(input: String): String =
        sha256Bytes(input).joinToString("") { "%02x".format(it) }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
        else -> String.format(Locale.GERMANY, "%.1f MB", bytes / (1024f * 1024f))
    }
}
