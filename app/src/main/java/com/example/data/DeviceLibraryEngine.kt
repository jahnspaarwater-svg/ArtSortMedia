package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DetectedStorageVolume(
    val id: String,
    val label: String,
    val isRemovable: Boolean,
    val freeBytes: Long,
    val totalBytes: Long,
    val appAccessibleDir: File?
)

data class LinkedDeviceFolder(
    val treeUri: Uri,
    val displayName: String,
    val canWrite: Boolean,
    val persistedAt: Long
)

data class LibraryAlbumGroup(
    val key: String,
    val label: String,
    val isDeviceFolder: Boolean,
    val itemCount: Int,
    val coverUris: List<String>
)

/**
 * Play-Policy compliant Device Storage & Library Detector (Zero broad storage permissions!).
 * - Automatically detects storage volumes (Internal + SD/USB via StorageManager & getExternalFilesDirs)
 * - Automatically discovers all permanently persisted SAF device folders (DCIM, Pictures, Downloads, Music…)
 * - Groups all library media into gallery albums with cover mosaics.
 */
object DeviceLibraryEngine {

    suspend fun detectStorageVolumes(context: Context): List<DetectedStorageVolume> = withContext(Dispatchers.IO) {
        val result = mutableListOf<DetectedStorageVolume>()
        val extDirs = context.getExternalFilesDirs(null).orEmpty().filterNotNull()
        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && storageManager != null) {
            storageManager.storageVolumes.forEachIndexed { index, vol ->
                val label = runCatching { vol.getDescription(context) }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: if (vol.isPrimary) "Interner Speicher" else "SD-Karte / USB"
                val appDir = extDirs.getOrNull(index)
                val statPath = when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vol.directory != null -> vol.directory!!
                    vol.isPrimary -> Environment.getDataDirectory()
                    appDir != null -> appDir
                    else -> null
                }
                val (free, total) = computeSpace(statPath)
                result += DetectedStorageVolume(
                    id = vol.uuid ?: "primary_$index",
                    label = label,
                    isRemovable = vol.isRemovable,
                    freeBytes = free,
                    totalBytes = total,
                    appAccessibleDir = appDir
                )
            }
        }

        if (result.isEmpty()) {
            val (free, total) = computeSpace(Environment.getDataDirectory())
            result += DetectedStorageVolume(
                id = "primary_0",
                label = "Interner Speicher",
                isRemovable = false,
                freeBytes = free,
                totalBytes = total,
                appAccessibleDir = extDirs.firstOrNull() ?: context.filesDir
            )
        }
        result
    }

    fun getPersistedDeviceFolders(context: Context): List<LinkedDeviceFolder> {
        val perms = runCatching { context.contentResolver.persistedUriPermissions }.getOrDefault(emptyList())
        return perms
            .filter { it.isReadPermission }
            .mapNotNull { perm ->
                val uri = perm.uri
                val isTree = runCatching { DocumentsContract.isTreeUri(uri) }.getOrDefault(false)
                if (!isTree) return@mapNotNull null
                val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
                val rawLabel = docId.substringAfterLast(':').ifBlank { docId.ifBlank { "Geräte-Ordner" } }
                val cleanLabel = rawLabel.trim('/')
                    .ifBlank { "Gerätespeicher" }
                LinkedDeviceFolder(
                    treeUri = uri,
                    displayName = cleanLabel,
                    canWrite = perm.isWritePermission,
                    persistedAt = perm.persistedTime
                )
            }
            .distinctBy { it.treeUri.toString() }
            .sortedByDescending { it.persistedAt }
    }

    fun buildLibraryAlbums(allFiles: List<MediaFileEntity>): List<LibraryAlbumGroup> {
        if (allFiles.isEmpty()) return emptyList()
        return allFiles
            .groupBy { normalizeAlbumKey(it.folderPath) }
            .map { (key, files) ->
                val isDevice = key.startsWith("Gerät/")
                val label = key.removePrefix("Gerät/").substringAfterLast('/').ifBlank { key }
                val covers = files
                    .sortedByDescending { it.lastModified }
                    .mapNotNull { f ->
                        when {
                            !f.previewUriString.isNullOrBlank() -> f.previewUriString
                            f.mediaType == MediaType.IMAGE -> f.uriString
                            f.mediaType == MediaType.VIDEO -> f.uriString
                            else -> null
                        }
                    }
                    .take(4)
                LibraryAlbumGroup(
                    key = key,
                    label = if (isDevice) "📱 $label" else label,
                    isDeviceFolder = isDevice,
                    itemCount = files.size,
                    coverUris = covers
                )
            }
            .sortedWith(compareByDescending<LibraryAlbumGroup> { it.isDeviceFolder }.thenByDescending { it.itemCount })
    }

    fun normalizeAlbumKey(folderPath: String): String {
        if (folderPath.isBlank()) return "Workspace"
        if (folderPath.startsWith("Gerät/")) return folderPath
        val name = File(folderPath).name
        return name.ifBlank { "Workspace" }
    }

    private fun computeSpace(dir: File?): Pair<Long, Long> {
        if (dir == null || !dir.exists()) return 0L to 0L
        return runCatching {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes to stat.totalBytes
        }.getOrDefault(0L to 0L)
    }
}
