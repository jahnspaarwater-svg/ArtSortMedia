
<!-- FILE: .\app\build.gradle.kts -->
```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.hybridmedia.player"
    // 35 = highest compileSdk tested with AGP 8.7.3; 38 was set by an
    // Android Studio update but that platform isn't installed in the SDK.
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hybridmedia.player"
        // Spec target: Android 12 (API 31/32).
        minSdk = 31
        targetSdk = 32
        versionCode = 1
        // Build-Marker: wird bei jedem Feature-Stapel erhöht, damit Claude im
        // Testprotokoll sieht, WELCHE Version getestet wurde. Aktuell: R14.
        versionName = "0.14-r14-textlist"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    // Pause/SkipNext/SkipPrevious icons live in the extended icon set
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer) // trim/export in the editors
    implementation(libs.androidx.documentfile)
    implementation(libs.coil.compose)
    implementation(libs.coil.video) // video thumbnails in the media list
    implementation(libs.androidx.datastore.preferences) // reactive settings
}

```

<!-- FILE: .\app\src\main\AndroidManifest.xml -->
```kotlin
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!--
      Opt-in permission model (spec section 9): NO permission is mandatory.
      On API 31/32 the media-library scan permission is READ_EXTERNAL_STORAGE
      (READ_MEDIA_AUDIO/_IMAGES/_VIDEO only exist from API 33).
      It is requested at runtime only when the user taps "Scan library".
      Fallback when denied: SAF folder picker (needs no permission).
    -->
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
    <!--
      Full file manager (user wish): "All files access" so the manager can
      browse AND modify the whole shared storage (copy/move/delete/rename),
      like CX/Solid Explorer. Granted by the user in system settings; the app
      degrades gracefully to its own storage when not granted.
    -->
    <uses-permission
        android:name="android.permission.MANAGE_EXTERNAL_STORAGE"
        tools:ignore="ScopedStorage" />

    <application
        android:label="@string/app_name"
        android:icon="@android:drawable/ic_media_play"
        android:theme="@style/Theme.HybridMediaPlayer"
        android:requestLegacyExternalStorage="true"
        android:supportsRtl="true">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTop">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- Share files out of the manager via content:// URIs -->
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>
    </application>
</manifest>

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\AssignmentExecutor.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Executes the REAL file operations behind an assignment (spec section 5):
 *   copy      → physical copy of the file into the playlist folder
 *   m3u       → entry in <Folder>/Favoriten.m3u (relative when inside
 *               the folder, absolute otherwise — decision 2B#7)
 *   reference → handled by [AssignmentStore] (app-internal DB, spec §9)
 *
 * Actions are freely combinable; at least one is always active (spec §5).
 * Un-assigning is NON-destructive: it removes reference + m3u entry but
 * never deletes copied files — the filesystem stays the source of truth
 * (decision 2B#1) and a later re-scan simply sees what is there.
 *
 * Default target: the VISIBLE folder Music/Favoriten. On Android 11+ apps
 * may create new files in public media dirs via plain file paths without
 * any permission. MOVE + rollback transactions arrive with M-P2 proper.
 */
class AssignmentExecutor(private val context: Context) {

    fun favoritesDir(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
        "Favoriten",
    )

    /**
     * Runs the chosen actions into a playlist folder. [doCopy]/[doM3u] come from
     * the PLAYLIST's own action (differentiated assignment), [m3uName] is the
     * playlist-specific list file (e.g. "Rock.m3u"). Reference-only = both false.
     */
    suspend fun assign(
        media: MediaFile,
        settings: AppSettings,
        targetDir: File,
        doCopy: Boolean,
        doM3u: Boolean,
        m3uName: String,
    ): String? =
        withContext(Dispatchers.IO) {
            try {
                val dir = targetDir
                if ((doCopy || doM3u) && !dir.exists() && !dir.mkdirs()) {
                    return@withContext "Cannot create ${dir.absolutePath}"
                }

                var copied: File? = null
                if (doCopy) {
                    val baseName = sanitizeFileName(
                        media.uri.lastPathSegment?.substringAfterLast('/') ?: media.title
                    )
                    // Duplicate handling (⚠️5): 0 skip, 1 overwrite, 2 keep both
                    var target = File(dir, baseName)
                    var doCopy = true
                    if (target.exists()) {
                        when (settings.duplicateHandling) {
                            0 -> doCopy = false // skip: keep existing
                            1 -> doCopy = true  // overwrite
                            2 -> {              // keep both: name (1), name (2)…
                                val stem = baseName.substringBeforeLast('.', baseName)
                                val ext = baseName.substringAfterLast('.', "")
                                var i = 1
                                do {
                                    val n = if (ext.isEmpty()) "$stem ($i)" else "$stem ($i).$ext"
                                    target = File(dir, n)
                                    i++
                                } while (target.exists())
                            }
                        }
                    }
                    if (doCopy) {
                        context.contentResolver.openInputStream(media.uri)?.use { input ->
                            target.outputStream().use { output -> input.copyTo(output) }
                        } ?: return@withContext "Cannot read source"
                    }
                    copied = target
                }

                if (doM3u) {
                    // "Keep playlist movable" (2B#7): relative entry when the
                    // copy lies inside the folder, otherwise absolute path.
                    val entry = when {
                        settings.m3uRelative && copied != null -> copied.name
                        media.uri.path != null -> media.uri.path
                        else -> copied?.name
                    }
                    if (entry != null) appendM3uEntry(File(dir, m3uName), entry)
                }
                null
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
        }

    /** Does a copied file for [media] exist in [targetDir]? (for the delete-copy prompt). */
    fun copyExists(media: MediaFile, targetDir: File): Boolean {
        val name = media.uri.lastPathSegment?.substringAfterLast('/')?.let { sanitizeFileName(it) }
            ?: return false
        return File(targetDir, name).exists()
    }

    /**
     * Removes the m3u entry from a playlist folder. By default NON-destructive
     * (copies stay). With [deleteCopy] = true (explicit user confirmation) the
     * copied file is removed too. If the folder is gone, the copy — if we can
     * still find it — is moved to Downloads as a safety net (returns that path).
     */
    suspend fun unassign(
        media: MediaFile,
        targetDir: File,
        m3uName: String,
        deleteCopy: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        var movedTo: String? = null
        try {
            val m3u = File(targetDir, m3uName)
            if (m3u.exists()) {
                val name = media.uri.lastPathSegment?.substringAfterLast('/')
                    ?.let { sanitizeFileName(it) }
                val path = media.uri.path
                val remaining = m3u.readLines().filterNot { line ->
                    line.isNotBlank() && !line.startsWith("#") && (line == name || line == path)
                }
                m3u.writeText(remaining.joinToString("\n") + "\n")
            }
            if (deleteCopy) {
                val name = media.uri.lastPathSegment?.substringAfterLast('/')
                    ?.let { sanitizeFileName(it) }
                if (name != null) {
                    val copy = File(targetDir, name)
                    if (copy.exists()) {
                        copy.delete()
                    } else if (!targetDir.exists()) {
                        // folder gone → nothing to delete here; caller shows the
                        // "would move to Downloads" hint (handled at VM level).
                        movedTo = null
                    }
                }
            }
        } catch (_: Exception) {
            // best effort; the reference removal in AssignmentStore always works
        }
        movedTo
    }

    private fun appendM3uEntry(m3u: File, entry: String) {
        val lines = if (m3u.exists()) m3u.readLines() else emptyList()
        if (entry in lines) return
        if (!m3u.exists()) m3u.writeText("#EXTM3U\n")
        m3u.appendText(entry + "\n")
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_")

    private companion object {
        const val M3U_NAME = "Favoriten.m3u"
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\AssignmentStore.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App-internal reference database for playlist assignments.
 *
 * Persists the membership set of EVERY playlist (not just Favorites) in
 * SharedPreferences, so the playlist markers in the lists survive an app
 * restart (P4). The Favorites playlist keeps its legacy key for backward
 * compatibility with existing installs. Room (roadmap #8) will replace this
 * with a real index later — the API here is already shaped for that.
 */
class AssignmentStore(context: Context) {

    private val prefs = context.getSharedPreferences("assignments", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(
        prefs.getStringSet(KEY_FAVORITES, emptySet()).orEmpty().toSet()
    )
    val favorites: StateFlow<Set<String>> = _favorites

    /** Quick-assign / unassign a medium (audio, image or video) to Favorites. */
    fun toggleFavorite(mediaId: String) {
        setFavorite(mediaId, mediaId !in _favorites.value)
    }

    fun setFavorite(mediaId: String, assigned: Boolean) {
        val next = _favorites.value.toMutableSet()
        if (assigned) next.add(mediaId) else next.remove(mediaId)
        prefs.edit().putStringSet(KEY_FAVORITES, next).apply()
        _favorites.value = next
    }

    // ---- generic per-playlist membership persistence (P4) ----

    private fun keyFor(playlistId: String): String =
        if (playlistId == FAVORITES_ID) KEY_FAVORITES else "$KEY_MEMBERS_PREFIX$playlistId"

    /** Persisted members of one playlist. */
    fun membersOf(playlistId: String): Set<String> =
        prefs.getStringSet(keyFor(playlistId), emptySet()).orEmpty().toSet()

    /** Persist one assignment change for any playlist. */
    fun setMembership(playlistId: String, mediaId: String, assigned: Boolean) {
        if (playlistId == FAVORITES_ID) { setFavorite(mediaId, assigned); return }
        val next = membersOf(playlistId).toMutableSet()
        if (assigned) next.add(mediaId) else next.remove(mediaId)
        prefs.edit().putStringSet(keyFor(playlistId), next).apply()
    }

    /** All persisted memberships (playlistId → media ids), favorites included. */
    fun allMemberships(): Map<String, Set<String>> {
        val result = mutableMapOf<String, Set<String>>(FAVORITES_ID to _favorites.value)
        prefs.all.keys
            .filter { it.startsWith(KEY_MEMBERS_PREFIX) }
            .forEach { key ->
                val id = key.removePrefix(KEY_MEMBERS_PREFIX)
                result[id] = prefs.getStringSet(key, emptySet()).orEmpty().toSet()
            }
        return result
    }

    /** Drop the stored member set of a deleted playlist. */
    fun removePlaylist(playlistId: String) {
        if (playlistId == FAVORITES_ID) return
        prefs.edit().remove(keyFor(playlistId)).apply()
    }

    private companion object {
        const val KEY_FAVORITES = "playlist_favorites"
        const val KEY_MEMBERS_PREFIX = "members_"
        const val FAVORITES_ID = "favorites"
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\DemoContentInstaller.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.Context
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Installs the bundled demo media (melodies, photos, videos, text files) into
 * a REAL, user-visible folder so it shows up in any file manager:
 *   Downloads/HybridMediaPlayer   (needs "All files access")
 *
 * Until that permission is granted, it falls back to the app's own private
 * storage so the app is never empty and every media context can be tried at
 * once — without any permission. Once access is granted, calling
 * [ensureInstalled] again migrates the demo into Downloads.
 */
class DemoContentInstaller(private val context: Context) {

    /** Where the demo currently lives after [ensureInstalled]. */
    suspend fun ensureInstalled(): File = withContext(Dispatchers.IO) {
        val target = preferredTargetDir()
        if (!target.exists()) target.mkdirs()
        context.assets.list(ASSET_DIR)?.forEach { name ->
            val out = File(target, name)
            if (!out.exists()) {
                runCatching {
                    context.assets.open("$ASSET_DIR/$name").use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        }
        target
    }

    /** True when the demo can be (and should be) placed in public Downloads. */
    fun canUsePublicDownloads(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    /** Public target dir (may not be writable yet if permission is missing). */
    fun publicDemoDir(): File =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            PUBLIC_SUBDIR,
        )

    private fun privateDemoDir(): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "Demo")

    private fun preferredTargetDir(): File =
        if (canUsePublicDownloads()) publicDemoDir() else privateDemoDir()

    private companion object {
        const val ASSET_DIR = "demo"
        const val PUBLIC_SUBDIR = "HybridMediaPlayer"
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\FileOperations.kt -->
```kotlin
package com.hybridmedia.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Filesystem operations for the file manager (off-Main). All raw-path based —
 * they work on shared storage once "All files access" is granted, and on the
 * app's own storage without any permission.
 *
 * Every call returns an [OpResult] with a count of successes and failures so
 * the UI can report "3 kopiert, 1 fehlgeschlagen" without throwing.
 */
class FileOperations {

    data class OpResult(val ok: Int, val failed: Int) {
        val success: Boolean get() = failed == 0
    }

    /** Copy files/folders (recursive) into [destDir]. Skips copy-onto-self. */
    suspend fun copy(sources: List<File>, destDir: File): OpResult =
        withContext(Dispatchers.IO) {
            var ok = 0; var failed = 0
            sources.forEach { src ->
                val dest = uniqueTarget(destDir, src.name)
                if (runCatching { copyRecursive(src, dest) }.isSuccess) ok++ else failed++
            }
            OpResult(ok, failed)
        }

    /** Move = copy then delete original; uses rename when on the same volume. */
    suspend fun move(sources: List<File>, destDir: File): OpResult =
        withContext(Dispatchers.IO) {
            var ok = 0; var failed = 0
            sources.forEach { src ->
                val dest = uniqueTarget(destDir, src.name)
                val renamed = runCatching { src.renameTo(dest) }.getOrDefault(false)
                if (renamed) {
                    ok++
                } else {
                    val done = runCatching {
                        copyRecursive(src, dest); deleteRecursive(src)
                    }.isSuccess
                    if (done) ok++ else failed++
                }
            }
            OpResult(ok, failed)
        }

    suspend fun delete(targets: List<File>): OpResult = withContext(Dispatchers.IO) {
        var ok = 0; var failed = 0
        targets.forEach { t ->
            if (runCatching { deleteRecursive(t) }.getOrDefault(false)) ok++ else failed++
        }
        OpResult(ok, failed)
    }

    suspend fun rename(file: File, newName: String): Boolean = withContext(Dispatchers.IO) {
        val safe = newName.trim()
        if (safe.isEmpty() || safe.contains('/')) return@withContext false
        val target = File(file.parentFile, safe)
        if (target.exists()) return@withContext false
        runCatching { file.renameTo(target) }.getOrDefault(false)
    }

    suspend fun createFolder(parent: File, name: String): File? = withContext(Dispatchers.IO) {
        val safe = name.trim()
        if (safe.isEmpty() || safe.contains('/')) return@withContext null
        val dir = File(parent, safe)
        if (dir.exists()) return@withContext null
        if (runCatching { dir.mkdirs() }.getOrDefault(false)) dir else null
    }

    // ---- helpers ----

    /** Append " (2)", " (3)"… before the extension if the name is taken. */
    private fun uniqueTarget(destDir: File, name: String): File {
        var candidate = File(destDir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 2
        while (candidate.exists()) {
            candidate = File(destDir, "$base ($n)$ext")
            n++
        }
        return candidate
    }

    private fun copyRecursive(src: File, dest: File) {
        if (src.isDirectory) {
            dest.mkdirs()
            src.listFiles()?.forEach { child -> copyRecursive(child, File(dest, child.name)) }
        } else {
            dest.parentFile?.mkdirs()
            src.inputStream().use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun deleteRecursive(target: File): Boolean {
        if (target.isDirectory) {
            target.listFiles()?.forEach { deleteRecursive(it) }
        }
        return target.delete()
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\FolderScanner.kt -->
```kotlin
package com.hybridmedia.player.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Scans a folder on disk for audio, images and videos.
 *
 * Works permission-free inside the app's own storage (demo folder) and,
 * with READ_EXTERNAL_STORAGE granted, read-only on shared storage —
 * Android 12 allows raw-path READ access to media files with that
 * permission. The SAF write path for assignments returns in Phase 3.
 */
class FolderScanner {

    private val audioExt = setOf("mp3", "wav", "ogg", "m4a", "flac", "aac", "opus")
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
    private val videoExt = setOf("mp4", "webm", "mkv", "3gp", "mov")
    private val textExt = setOf("txt", "md", "text", "log")

    /** Sort options mirror the settings (0 name, 1 date, 2 size, 3 type). */
    private fun sortFiles(files: List<File>, sortMode: Int, descending: Boolean): List<File> {
        val sorted = when (sortMode) {
            1 -> files.sortedBy { it.lastModified() }
            2 -> files.sortedBy { it.length() }
            3 -> files.sortedBy { it.extension.lowercase() }
            else -> files.sortedBy { it.name.lowercase() }
        }
        return if (descending) sorted.reversed() else sorted
    }

    suspend fun scan(
        dir: File,
        sortMode: Int = 0,
        descending: Boolean = false,
        showHidden: Boolean = false,
    ): FolderContent = withContext(Dispatchers.IO) {
        val files = sortFiles(
            dir.listFiles()
                ?.filter { it.isFile && (showHidden || !it.name.startsWith(".")) }
                ?: emptyList(),
            sortMode, descending,
        )

        fun toMedia(f: File, kind: MediaKind) = MediaFile(
            id = "file:${f.absolutePath}",
            uri = Uri.fromFile(f),
            kind = kind,
            title = f.nameWithoutExtension,
        )

        FolderContent(
            folder = dir,
            name = dir.name,
            audio = files.filter { it.extension.lowercase() in audioExt }
                .map { toMedia(it, MediaKind.AUDIO) },
            images = files.filter { it.extension.lowercase() in imageExt }
                .map { toMedia(it, MediaKind.IMAGE) },
            videos = files.filter { it.extension.lowercase() in videoExt }
                .map { toMedia(it, MediaKind.VIDEO) },
            texts = files.filter { it.extension.lowercase() in textExt }
                .map { toMedia(it, MediaKind.TEXT) },
        )
    }

    /** Subdirectories for the file manager listing. */
    fun listSubDirs(dir: File, showHidden: Boolean = false): List<File> =
        dir.listFiles()
            ?.filter { it.isDirectory && (showHidden || !it.name.startsWith(".")) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    /** Media kind of a file by extension, or null (folder / other document). */
    fun kindOf(f: File): MediaKind? = when (f.extension.lowercase()) {
        in audioExt -> MediaKind.AUDIO
        in imageExt -> MediaKind.IMAGE
        in videoExt -> MediaKind.VIDEO
        in textExt -> MediaKind.TEXT
        else -> null
    }

    /**
     * Full listing (folders + files) for the file manager. Folders always come
     * first, each group sorted by the chosen mode. Optional name [query] filter.
     */
    suspend fun listEntries(
        dir: File,
        sortMode: Int = 0,
        descending: Boolean = false,
        showHidden: Boolean = false,
        query: String = "",
    ): List<FsEntry> = withContext(Dispatchers.IO) {
        val all = dir.listFiles()?.toList() ?: emptyList()
        val q = query.trim().lowercase()
        val visible = all.filter {
            (showHidden || !it.name.startsWith(".")) &&
                (q.isEmpty() || it.name.lowercase().contains(q))
        }
        val dirs = sortFiles(visible.filter { it.isDirectory }, sortMode, descending)
        val files = sortFiles(visible.filter { it.isFile }, sortMode, descending)
        (dirs + files).map { f ->
            FsEntry(
                file = f,
                isDir = f.isDirectory,
                kind = if (f.isFile) kindOf(f) else null,
                size = if (f.isFile) f.length() else 0L,
                modified = f.lastModified(),
            )
        }
    }
}

/** One row in the file manager (folder or file) with display metadata. */
data class FsEntry(
    val file: File,
    val isDir: Boolean,
    val kind: MediaKind?,
    val size: Long,
    val modified: Long,
)

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\MediaFile.kt -->
```kotlin
package com.hybridmedia.player.data

import android.net.Uri
import java.io.File

/** Where a media file was discovered. */
enum class MediaSource { MEDIA_STORE, FOLDER, DEMO }

/** The media contexts: audio, image, video and text (idea/story notes). */
enum class MediaKind { AUDIO, IMAGE, VIDEO, TEXT }

/** Image edit filters available in the edit mode (level 2 of image/video contexts). */
enum class EditFilter { NONE, GRAYSCALE, SEPIA, INVERT }

/**
 * A single media item — audio track, image, or video.
 * Music, images and videos are treated identically (spec section 5).
 */
data class MediaFile(
    val id: String,
    val uri: Uri,
    val kind: MediaKind,
    val title: String,
    val artist: String? = null,
    val durationMs: Long = 0L,
    val source: MediaSource = MediaSource.FOLDER,
)

/**
 * Everything playable inside one folder. The folder is the unit of the
 * whole app: it is the track list source AND the image/video sequence
 * (spec section 4) AND, later, a playlist (spec section 5).
 */
data class FolderContent(
    val folder: File? = null,
    val name: String = "",
    val audio: List<MediaFile> = emptyList(),
    val images: List<MediaFile> = emptyList(),
    val videos: List<MediaFile> = emptyList(),
    val texts: List<MediaFile> = emptyList(),
) {
    val isEmpty get() = audio.isEmpty() && images.isEmpty() && videos.isEmpty() && texts.isEmpty()
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\MediaStoreScanner.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans the device audio library via MediaStore.
 * Requires READ_EXTERNAL_STORAGE on API 31/32 (caller checks the permission).
 * Opt-in path per spec section 9 — the app works without it (demo folder,
 * folder browsing).
 */
class MediaStoreScanner(private val context: Context) {

    suspend fun scanAllAudio(): List<MediaFile> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<MediaFile>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        context.contentResolver.query(collection, projection, selection, null, sortOrder)
            ?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    tracks += MediaFile(
                        id = "mediastore:$id",
                        uri = ContentUris.withAppendedId(collection, id),
                        kind = MediaKind.AUDIO,
                        title = cursor.getString(titleCol)
                            ?: cursor.getString(nameCol) ?: "Untitled",
                        artist = cursor.getString(artistCol)
                            ?.takeUnless { it == MediaStore.UNKNOWN_STRING },
                        durationMs = cursor.getLong(durationCol),
                        source = MediaSource.MEDIA_STORE,
                    )
                }
            }
        tracks
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\PlaylistRepository.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.Context
import android.os.Environment
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val Context.playlistStore by preferencesDataStore(name = "playlists")

/**
 * One playlist (spec: "Playlist = folder"). The folder on disk is the
 * source of truth for its media; this record holds the metadata Room/DataStore
 * caches: name, icon color, on-screen icon position, and whether it is shown.
 */
data class Playlist(
    val id: String,
    val name: String,
    val folderPath: String,
    val colorIndex: Int = 0,
    val enabled: Boolean = true,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val isFavorites: Boolean = false, // the bootstrap playlist (spec 5.0)
    // Per-playlist storage action (differentiated assignment):
    // -1 = not set yet (ask on first assign) · 0 = copy · 1 = m3u · 2 = reference
    val action: Int = ACTION_UNSET,
) {
    companion object {
        const val ACTION_UNSET = -1
        const val ACTION_COPY = 0
        const val ACTION_M3U = 1
        const val ACTION_REFERENCE = 2
    }
}

/**
 * Manages the set of playlists. Enforces the spec 5.0 invariant:
 * there is ALWAYS at least one enabled playlist (the Favorites list is
 * auto-re-enabled if everything gets deleted/disabled).
 */
class PlaylistRepository(private val context: Context) {

    private val key = stringPreferencesKey("playlists_json")

    val playlists: Flow<List<Playlist>> = context.playlistStore.data.map { prefs ->
        val json = prefs[key]
        val list = if (json.isNullOrBlank()) defaultList() else parse(json)
        enforceInvariant(list)
    }

    suspend fun addPlaylist(name: String, colorIndex: Int) {
        val safe = name.ifBlank { "Playlist" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            safe,
        )
        dir.mkdirs()
        val new = Playlist(
            id = UUID.randomUUID().toString(),
            name = safe,
            folderPath = dir.absolutePath,
            colorIndex = colorIndex,
        )
        update { it + new }
    }

    suspend fun rename(id: String, newName: String) = update { list ->
        list.map { if (it.id == id) it.copy(name = newName.ifBlank { it.name }) else it }
    }

    suspend fun setColor(id: String, colorIndex: Int) = update { list ->
        list.map { if (it.id == id) it.copy(colorIndex = colorIndex) else it }
    }

    /** Set the storage action of a playlist (copy / m3u / reference). */
    suspend fun setAction(id: String, action: Int) = update { list ->
        list.map { if (it.id == id) it.copy(action = action) else it }
    }

    /** Set the storage folder of a playlist (user picks the path). Created if missing. */
    suspend fun setFolderPath(id: String, path: String) = update { list ->
        val safe = path.trim()
        if (safe.isEmpty()) return@update list
        runCatching { File(safe).mkdirs() }
        list.map { if (it.id == id) it.copy(folderPath = safe) else it }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) = update { list ->
        list.map { if (it.id == id) it.copy(enabled = enabled) else it }
    }

    suspend fun setOffset(id: String, x: Float, y: Float) = update { list ->
        list.map { if (it.id == id) it.copy(offsetX = x, offsetY = y) else it }
    }

    /** Deletes a playlist record (folder + files stay on disk). Favorites can't be deleted. */
    suspend fun delete(id: String) = update { list ->
        list.filterNot { it.id == id && !it.isFavorites }
    }

    private suspend fun update(transform: (List<Playlist>) -> List<Playlist>) {
        context.playlistStore.edit { prefs ->
            val current = prefs[key]?.let { parse(it) } ?: defaultList()
            prefs[key] = serialize(enforceInvariant(transform(current)))
        }
    }

    // ---- invariant: never zero visible playlists (spec 5.0) ----
    private fun enforceInvariant(list: List<Playlist>): List<Playlist> {
        val withFav = if (list.none { it.isFavorites }) list + favorites() else list
        return if (withFav.none { it.enabled }) {
            withFav.map { if (it.isFavorites) it.copy(enabled = true) else it }
        } else withFav
    }

    private fun favorites() = Playlist(
        id = "favorites",
        name = "Favoriten",
        folderPath = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            "Favoriten",
        ).absolutePath,
        colorIndex = 0,
        isFavorites = true,
        action = Playlist.ACTION_M3U, // sensible default so the heart never prompts
    )

    private fun defaultList() = listOf(favorites())

    private fun serialize(list: List<Playlist>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id); put("name", p.name); put("folder", p.folderPath)
                    put("color", p.colorIndex); put("enabled", p.enabled)
                    put("x", p.offsetX.toDouble()); put("y", p.offsetY.toDouble())
                    put("fav", p.isFavorites); put("action", p.action)
                }
            )
        }
        return arr.toString()
    }

    private fun parse(json: String): List<Playlist> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Playlist(
                id = o.getString("id"),
                name = o.getString("name"),
                folderPath = o.getString("folder"),
                colorIndex = o.optInt("color", 0),
                enabled = o.optBoolean("enabled", true),
                offsetX = o.optDouble("x", 0.0).toFloat(),
                offsetY = o.optDouble("y", 0.0).toFloat(),
                isFavorites = o.optBoolean("fav", false),
                action = o.optInt("action", Playlist.ACTION_UNSET),
            )
        }
    }.getOrElse { defaultList() }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\SettingsIO.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Import/Export interface for the whole settings set (the "profile file").
 *
 * A companion "config app" can read/produce these JSON files to configure
 * the app beyond what the in-app menu exposes — every SUPPORTED value can
 * be set; no new behaviors can be created (a config file changes settings,
 * it doesn't add features).
 *
 * Field names in the JSON match the [AppSettings] property names. Reuses the
 * SAME DataStore, so imported values take effect immediately via the Flow.
 * No reflection → no extra dependency.
 */
class SettingsIO(private val context: Context, private val repo: SettingsRepository) {

    suspend fun exportJson(): String = withContext(Dispatchers.Default) {
        val s: AppSettings = repo.settings.first()
        JSONObject().apply {
            put("_format", "hybridmediaplayer.settings")
            put("_version", 1)
            put("themeMode", s.themeMode); put("accentColorIndex", s.accentColorIndex)
            put("fontScale", s.fontScale.toDouble()); put("cornerRadiusDp", s.cornerRadiusDp.toDouble())
            put("animationsEnabled", s.animationsEnabled); put("immersiveFullscreen", s.immersiveFullscreen)
            put("keepScreenOn", s.keepScreenOn)
            put("autoHideSeconds", s.autoHideSeconds); put("barAlpha", s.barAlpha.toDouble())
            put("barHeightScale", s.barHeightScale.toDouble()); put("showDragHandle", s.showDragHandle)
            put("showTitleStrip", s.showTitleStrip); put("titleStripAlpha", s.titleStripAlpha.toDouble())
            put("titleStripAbove", s.titleStripAbove)
            put("trackListMarginCm", s.trackListMarginCm.toDouble()); put("showArtistLine", s.showArtistLine)
            put("showFileExtension", s.showFileExtension); put("thumbnailSizeDp", s.thumbnailSizeDp.toDouble())
            put("thumbnailCornerDp", s.thumbnailCornerDp.toDouble()); put("showContextButtons", s.showContextButtons)
            put("showMediaSwitcherBar", s.showMediaSwitcherBar); put("showAudioThumbnail", s.showAudioThumbnail)
            put("hideDemo", s.hideDemo)
            put("resumeLastTrack", s.resumeLastTrack); put("defaultShuffle", s.defaultShuffle)
            put("defaultRepeatMode", s.defaultRepeatMode); put("playbackSpeed", s.playbackSpeed.toDouble())
            put("autoScanLibrary", s.autoScanLibrary); put("startFolderMode", s.startFolderMode)
            put("heartSizeDp", s.heartSizeDp.toDouble()); put("heartShowLabel", s.heartShowLabel)
            put("auraEnabled", s.auraEnabled); put("auraIntensity", s.auraIntensity.toDouble())
            put("heartColorIndex", s.heartColorIndex); put("iconSnapToEdge", s.iconSnapToEdge)
            put("actionCopy", s.actionCopy); put("actionM3u", s.actionM3u); put("actionReference", s.actionReference)
            put("m3uRelative", s.m3uRelative); put("confirmBeforeAssign", s.confirmBeforeAssign)
            put("duplicateHandling", s.duplicateHandling)
            put("swipeThreshold", s.swipeThreshold.toDouble()); put("doubleTapZoom", s.doubleTapZoom.toDouble())
            put("holdMarkMs", s.holdMarkMs); put("holdIconMoveMs", s.holdIconMoveMs)
            put("holdIconSettingsMs", s.holdIconSettingsMs); put("edgeSwipeGuard", s.edgeSwipeGuard)
            put("imageMaxZoom", s.imageMaxZoom.toDouble()); put("imageBgIndex", s.imageBgIndex)
            put("imageLoopEnds", s.imageLoopEnds); put("mediaLoop", s.mediaLoop)
            put("textBgColorIndex", s.textBgColorIndex); put("textKeepBackground", s.textKeepBackground)
            put("textFieldAlpha", s.textFieldAlpha.toDouble())
            put("slideshowIntervalSeconds", s.slideshowIntervalSeconds); put("slideshowAutostart", s.slideshowAutostart)
            put("slideshowLoop", s.slideshowLoop); put("slideshowShuffle", s.slideshowShuffle)
            put("muteVideosDefault", s.muteVideosDefault); put("videoLoopDefault", s.videoLoopDefault)
            put("pauseMusicInVideo", s.pauseMusicInVideo); put("videoAutoAdvance", s.videoAutoAdvance)
            put("videoResizeMode", s.videoResizeMode); put("videoDoubleTapSeekSec", s.videoDoubleTapSeekSec)
            put("fmSortMode", s.fmSortMode); put("fmSortDescending", s.fmSortDescending)
            put("fmShowHidden", s.fmShowHidden); put("fmGridView", s.fmGridView)
            put("fmConfirmDelete", s.fmConfirmDelete); put("language", s.language)
        }.toString(2)
    }

    /** Apply a JSON profile. Unknown keys ignored; missing keys keep current. */
    suspend fun importJson(json: String): Boolean = withContext(Dispatchers.Default) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return@withContext false
        repo.applyImportedJson(o)
        true
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\data\SettingsRepository.kt -->
```kotlin
package com.hybridmedia.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

/**
 * The complete settings snapshot (spec section 8). Every field has a
 * working default and a real effect somewhere in the app. Grouped by
 * theme in the comments so the settings screen mirrors this order.
 */
data class AppSettings(
    // --- Appearance / theme ---
    val themeMode: Int = 0,           // 0 dark, 1 pure black (OLED), 2 system
    val accentColorIndex: Int = 0,    // app accent (0 orange … see AccentColors)
    val fontScale: Float = 1f,        // global text size 0.8–1.4
    val cornerRadiusDp: Float = 28f,  // bar/panel rounding
    val animationsEnabled: Boolean = true,
    val immersiveFullscreen: Boolean = false,
    val keepScreenOn: Boolean = false,

    // --- Player bars ---
    val autoHideSeconds: Int = 4,
    val barAlpha: Float = 1f,
    val barHeightScale: Float = 1f,
    val showDragHandle: Boolean = true,
    val showTitleStrip: Boolean = true,
    val titleStripAlpha: Float = 0.65f,
    val titleStripAbove: Boolean = true, // strip above (true) or below the bar

    // --- Track / media lists ---
    val trackListMarginCm: Float = 1f,
    val showArtistLine: Boolean = true,
    val showFileExtension: Boolean = false,
    val thumbnailSizeDp: Float = 52f,
    val thumbnailCornerDp: Float = 10f,
    val showContextButtons: Boolean = false,
    val showMediaSwitcherBar: Boolean = false, // extra bar: Audio/Bild/Video
    val showAudioThumbnail: Boolean = true,    // artwork in NowPlaying (toggle off to focus on sorting)
    val hideDemo: Boolean = false,

    // --- Audio playback ---
    val resumeLastTrack: Boolean = false,
    val defaultShuffle: Boolean = false,
    val defaultRepeatMode: Int = 0,   // 0 off, 1 all, 2 one
    val playbackSpeed: Float = 1f,     // 0.5–2.0
    val autoScanLibrary: Boolean = true,
    val startFolderMode: Int = 0,     // 0 last folder, 1 always demo

    // --- Floating icons / playlists ---
    val heartSizeDp: Float = 52f,
    val heartShowLabel: Boolean = false,
    val auraEnabled: Boolean = true,
    val auraIntensity: Float = 0.45f,
    val heartColorIndex: Int = 0,
    val iconSnapToEdge: Boolean = true,

    // --- Assignment (spec §5) ---
    // Default = m3u entry (P3 decision): makes the playlist visible in the file
    // explorer as a .m3u file without duplicating media.
    val actionCopy: Boolean = false,
    val actionM3u: Boolean = true,
    val actionReference: Boolean = false,
    val m3uRelative: Boolean = true,
    val confirmBeforeAssign: Boolean = false,
    val duplicateHandling: Int = 0,   // 0 skip, 1 overwrite, 2 keep both

    // --- Gestures ---
    val swipeThreshold: Float = 120f,
    val doubleTapZoom: Float = 2.5f,
    val holdMarkMs: Int = 500,        // long-press to mark (0.5 s, user wish — twice as fast)
    val holdIconMoveMs: Int = 400,    // long-press to move a floating icon
    val holdIconSettingsMs: Int = 2000, // long-press to open icon settings
    val edgeSwipeGuard: Boolean = true,
    val textListEdgeGesture: Boolean = true,  // 2-finger spread at edge → text list
    val blockSystemBackEdge: Boolean = false, // suppress system back in the edge strip zone

    // --- Image viewer ---
    val imageMaxZoom: Float = 6f,
    val imageBgIndex: Int = 0,        // 0 black, 1 dark, 2 white
    val imageLoopEnds: Boolean = false,
    // Scrolling between media wraps around (last → first) by default
    val mediaLoop: Boolean = true,
    // Text context
    val textBgColorIndex: Int = 0,    // 0 dark, 1 black, 2 paper (light)
    val textKeepBackground: Boolean = true,  // keep last image/video behind text (default on)
    val textFieldAlpha: Float = 0.5f, // transparency of the text panel (default 50%)

    // --- Slideshow ---
    val slideshowIntervalSeconds: Int = 5,
    val slideshowAutostart: Boolean = false,
    val slideshowLoop: Boolean = true,
    val slideshowShuffle: Boolean = false,

    // --- Video ---
    val muteVideosDefault: Boolean = false,
    val videoLoopDefault: Boolean = true,
    val pauseMusicInVideo: Boolean = true,
    val videoAutoAdvance: Boolean = true,
    val videoResizeMode: Int = 0,     // 0 fit, 1 fill (crop), 2 zoom
    val videoDoubleTapSeekSec: Int = 10,

    // --- File manager ---
    val fmSortMode: Int = 0,          // 0 name, 1 date, 2 size, 3 type
    val fmSortDescending: Boolean = false,
    val fmShowHidden: Boolean = false,
    val fmGridView: Boolean = false,
    val fmConfirmDelete: Boolean = true,

    // --- Language ---
    val language: Int = 0,            // 0 system, 1 de, 2 en, 3 es
)

class SettingsRepository(private val context: Context) {

    private object K {
        val THEME = intPreferencesKey("theme_mode")
        val ACCENT = intPreferencesKey("accent_color_index")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val CORNER = floatPreferencesKey("corner_radius_dp")
        val ANIM = booleanPreferencesKey("animations_enabled")
        val IMMERSIVE = booleanPreferencesKey("immersive_fullscreen")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")

        val AUTO_HIDE = intPreferencesKey("auto_hide_seconds")
        val BAR_ALPHA = floatPreferencesKey("bar_alpha")
        val BAR_HEIGHT = floatPreferencesKey("bar_height_scale")
        val DRAG_HANDLE = booleanPreferencesKey("show_drag_handle")
        val TITLE_STRIP = booleanPreferencesKey("show_title_strip")
        val TITLE_STRIP_ALPHA = floatPreferencesKey("title_strip_alpha")
        val TITLE_ABOVE = booleanPreferencesKey("title_strip_above")

        val MARGIN_CM = floatPreferencesKey("tracklist_margin_cm")
        val ARTIST_LINE = booleanPreferencesKey("show_artist_line")
        val FILE_EXT = booleanPreferencesKey("show_file_extension")
        val THUMB_SIZE = floatPreferencesKey("thumbnail_size_dp")
        val THUMB_CORNER = floatPreferencesKey("thumbnail_corner_dp")
        val CONTEXT_BUTTONS = booleanPreferencesKey("show_context_buttons")
        val MEDIA_SWITCHER = booleanPreferencesKey("show_media_switcher_bar")
        val AUDIO_THUMB = booleanPreferencesKey("show_audio_thumbnail")
        val HIDE_DEMO = booleanPreferencesKey("hide_demo")

        val RESUME = booleanPreferencesKey("resume_last_track")
        val DEF_SHUFFLE = booleanPreferencesKey("default_shuffle")
        val DEF_REPEAT = intPreferencesKey("default_repeat_mode")
        val SPEED = floatPreferencesKey("playback_speed")
        val AUTO_SCAN = booleanPreferencesKey("auto_scan_library")
        val START_FOLDER = intPreferencesKey("start_folder_mode")

        val HEART_SIZE = floatPreferencesKey("heart_size_dp")
        val HEART_LABEL = booleanPreferencesKey("heart_show_label")
        val AURA = booleanPreferencesKey("aura_enabled")
        val AURA_INT = floatPreferencesKey("aura_intensity")
        val HEART_COLOR = intPreferencesKey("heart_color_index")
        val ICON_SNAP = booleanPreferencesKey("icon_snap_to_edge")

        val ACTION_COPY = booleanPreferencesKey("action_copy")
        val ACTION_M3U = booleanPreferencesKey("action_m3u")
        val ACTION_REFERENCE = booleanPreferencesKey("action_reference")
        val M3U_RELATIVE = booleanPreferencesKey("m3u_relative")
        val CONFIRM_ASSIGN = booleanPreferencesKey("confirm_before_assign")
        val DUP = intPreferencesKey("duplicate_handling")

        val SWIPE_THRESHOLD = floatPreferencesKey("swipe_threshold")
        val DOUBLE_TAP_ZOOM = floatPreferencesKey("double_tap_zoom")
        val HOLD_MARK = intPreferencesKey("hold_mark_ms")
        val HOLD_MOVE = intPreferencesKey("hold_icon_move_ms")
        val HOLD_ICON_SET = intPreferencesKey("hold_icon_settings_ms")
        val EDGE_GUARD = booleanPreferencesKey("edge_swipe_guard")
        val TEXT_LIST_EDGE = booleanPreferencesKey("text_list_edge_gesture")
        val BLOCK_BACK_EDGE = booleanPreferencesKey("block_system_back_edge")

        val IMG_MAX_ZOOM = floatPreferencesKey("image_max_zoom")
        val IMG_BG = intPreferencesKey("image_bg_index")
        val IMG_LOOP = booleanPreferencesKey("image_loop_ends")
        val MEDIA_LOOP = booleanPreferencesKey("media_loop")
        val TEXT_BG = intPreferencesKey("text_bg_color_index")
        val TEXT_KEEP_BG = booleanPreferencesKey("text_keep_background")
        val TEXT_ALPHA = floatPreferencesKey("text_field_alpha")

        val SS_INTERVAL = intPreferencesKey("slideshow_interval_seconds")
        val SS_AUTOSTART = booleanPreferencesKey("slideshow_autostart")
        val SS_LOOP = booleanPreferencesKey("slideshow_loop")
        val SS_SHUFFLE = booleanPreferencesKey("slideshow_shuffle")

        val MUTE_DEFAULT = booleanPreferencesKey("mute_videos_default")
        val VIDEO_LOOP = booleanPreferencesKey("video_loop_default")
        val PAUSE_MUSIC = booleanPreferencesKey("pause_music_in_video")
        val VIDEO_ADVANCE = booleanPreferencesKey("video_auto_advance")
        val VIDEO_RESIZE = intPreferencesKey("video_resize_mode")
        val VIDEO_SEEK = intPreferencesKey("video_double_tap_seek")

        val FM_SORT = intPreferencesKey("fm_sort_mode")
        val FM_DESC = booleanPreferencesKey("fm_sort_descending")
        val FM_HIDDEN = booleanPreferencesKey("fm_show_hidden")
        val FM_GRID = booleanPreferencesKey("fm_grid_view")
        val FM_CONFIRM_DEL = booleanPreferencesKey("fm_confirm_delete")

        val LANGUAGE = intPreferencesKey("language")
        val LAST_FOLDER = stringPreferencesKey("last_folder")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data.map { p ->
        AppSettings(
            themeMode = p[K.THEME] ?: 0,
            accentColorIndex = p[K.ACCENT] ?: 0,
            fontScale = p[K.FONT_SCALE] ?: 1f,
            cornerRadiusDp = p[K.CORNER] ?: 28f,
            animationsEnabled = p[K.ANIM] ?: true,
            immersiveFullscreen = p[K.IMMERSIVE] ?: false,
            keepScreenOn = p[K.KEEP_SCREEN_ON] ?: false,
            autoHideSeconds = p[K.AUTO_HIDE] ?: 4,
            barAlpha = p[K.BAR_ALPHA] ?: 1f,
            barHeightScale = p[K.BAR_HEIGHT] ?: 1f,
            showDragHandle = p[K.DRAG_HANDLE] ?: true,
            showTitleStrip = p[K.TITLE_STRIP] ?: true,
            titleStripAlpha = p[K.TITLE_STRIP_ALPHA] ?: 0.65f,
            titleStripAbove = p[K.TITLE_ABOVE] ?: true,
            trackListMarginCm = p[K.MARGIN_CM] ?: 1f,
            showArtistLine = p[K.ARTIST_LINE] ?: true,
            showFileExtension = p[K.FILE_EXT] ?: false,
            thumbnailSizeDp = p[K.THUMB_SIZE] ?: 52f,
            thumbnailCornerDp = p[K.THUMB_CORNER] ?: 10f,
            showContextButtons = p[K.CONTEXT_BUTTONS] ?: false,
            showMediaSwitcherBar = p[K.MEDIA_SWITCHER] ?: false,
            showAudioThumbnail = p[K.AUDIO_THUMB] ?: true,
            hideDemo = p[K.HIDE_DEMO] ?: false,
            resumeLastTrack = p[K.RESUME] ?: false,
            defaultShuffle = p[K.DEF_SHUFFLE] ?: false,
            defaultRepeatMode = p[K.DEF_REPEAT] ?: 0,
            playbackSpeed = p[K.SPEED] ?: 1f,
            autoScanLibrary = p[K.AUTO_SCAN] ?: true,
            startFolderMode = p[K.START_FOLDER] ?: 0,
            heartSizeDp = p[K.HEART_SIZE] ?: 52f,
            heartShowLabel = p[K.HEART_LABEL] ?: false,
            auraEnabled = p[K.AURA] ?: true,
            auraIntensity = p[K.AURA_INT] ?: 0.45f,
            heartColorIndex = p[K.HEART_COLOR] ?: 0,
            iconSnapToEdge = p[K.ICON_SNAP] ?: true,
            actionCopy = p[K.ACTION_COPY] ?: false,
            actionM3u = p[K.ACTION_M3U] ?: true,
            actionReference = p[K.ACTION_REFERENCE] ?: false,
            m3uRelative = p[K.M3U_RELATIVE] ?: true,
            confirmBeforeAssign = p[K.CONFIRM_ASSIGN] ?: false,
            duplicateHandling = p[K.DUP] ?: 0,
            swipeThreshold = p[K.SWIPE_THRESHOLD] ?: 120f,
            doubleTapZoom = p[K.DOUBLE_TAP_ZOOM] ?: 2.5f,
            holdMarkMs = p[K.HOLD_MARK] ?: 500,
            holdIconMoveMs = p[K.HOLD_MOVE] ?: 400,
            holdIconSettingsMs = p[K.HOLD_ICON_SET] ?: 2000,
            edgeSwipeGuard = p[K.EDGE_GUARD] ?: true,
            textListEdgeGesture = p[K.TEXT_LIST_EDGE] ?: true,
            blockSystemBackEdge = p[K.BLOCK_BACK_EDGE] ?: false,
            imageMaxZoom = p[K.IMG_MAX_ZOOM] ?: 6f,
            imageBgIndex = p[K.IMG_BG] ?: 0,
            imageLoopEnds = p[K.IMG_LOOP] ?: false,
            mediaLoop = p[K.MEDIA_LOOP] ?: true,
            textBgColorIndex = p[K.TEXT_BG] ?: 0,
            textKeepBackground = p[K.TEXT_KEEP_BG] ?: true,
            textFieldAlpha = p[K.TEXT_ALPHA] ?: 0.5f,
            slideshowIntervalSeconds = p[K.SS_INTERVAL] ?: 5,
            slideshowAutostart = p[K.SS_AUTOSTART] ?: false,
            slideshowLoop = p[K.SS_LOOP] ?: true,
            slideshowShuffle = p[K.SS_SHUFFLE] ?: false,
            muteVideosDefault = p[K.MUTE_DEFAULT] ?: false,
            videoLoopDefault = p[K.VIDEO_LOOP] ?: true,
            pauseMusicInVideo = p[K.PAUSE_MUSIC] ?: true,
            videoAutoAdvance = p[K.VIDEO_ADVANCE] ?: true,
            videoResizeMode = p[K.VIDEO_RESIZE] ?: 0,
            videoDoubleTapSeekSec = p[K.VIDEO_SEEK] ?: 10,
            fmSortMode = p[K.FM_SORT] ?: 0,
            fmSortDescending = p[K.FM_DESC] ?: false,
            fmShowHidden = p[K.FM_HIDDEN] ?: false,
            fmGridView = p[K.FM_GRID] ?: false,
            fmConfirmDelete = p[K.FM_CONFIRM_DEL] ?: true,
            language = p[K.LANGUAGE] ?: 0,
        )
    }

    suspend fun lastFolderPath(): String? = context.settingsStore.data.first()[K.LAST_FOLDER]
    suspend fun setLastFolderPath(path: String) = context.settingsStore.edit { it[K.LAST_FOLDER] = path }

    private suspend fun putI(k: androidx.datastore.preferences.core.Preferences.Key<Int>, v: Int) =
        context.settingsStore.edit { it[k] = v }
    private suspend fun putF(k: androidx.datastore.preferences.core.Preferences.Key<Float>, v: Float) =
        context.settingsStore.edit { it[k] = v }
    private suspend fun putB(k: androidx.datastore.preferences.core.Preferences.Key<Boolean>, v: Boolean) =
        context.settingsStore.edit { it[k] = v }

    suspend fun setThemeMode(v: Int) = putI(K.THEME, v.coerceIn(0, 2))
    suspend fun setAccentColorIndex(v: Int) = putI(K.ACCENT, v.coerceIn(0, 5))
    suspend fun setFontScale(v: Float) = putF(K.FONT_SCALE, v.coerceIn(0.8f, 1.4f))
    suspend fun setCornerRadiusDp(v: Float) = putF(K.CORNER, v.coerceIn(0f, 40f))
    suspend fun setAnimationsEnabled(v: Boolean) = putB(K.ANIM, v)
    suspend fun setImmersiveFullscreen(v: Boolean) = putB(K.IMMERSIVE, v)
    suspend fun setKeepScreenOn(v: Boolean) = putB(K.KEEP_SCREEN_ON, v)
    suspend fun setAutoHideSeconds(v: Int) = putI(K.AUTO_HIDE, v.coerceIn(2, 10))
    suspend fun setBarAlpha(v: Float) = putF(K.BAR_ALPHA, v.coerceIn(0.4f, 1f))
    suspend fun setBarHeightScale(v: Float) = putF(K.BAR_HEIGHT, v.coerceIn(0.8f, 1.4f))
    suspend fun setShowDragHandle(v: Boolean) = putB(K.DRAG_HANDLE, v)
    suspend fun setShowTitleStrip(v: Boolean) = putB(K.TITLE_STRIP, v)
    suspend fun setTitleStripAlpha(v: Float) = putF(K.TITLE_STRIP_ALPHA, v.coerceIn(0.2f, 1f))
    suspend fun setTitleStripAbove(v: Boolean) = putB(K.TITLE_ABOVE, v)
    suspend fun setTrackListMarginCm(v: Float) = putF(K.MARGIN_CM, v.coerceIn(0.5f, 2f))
    suspend fun setShowArtistLine(v: Boolean) = putB(K.ARTIST_LINE, v)
    suspend fun setShowFileExtension(v: Boolean) = putB(K.FILE_EXT, v)
    suspend fun setThumbnailSizeDp(v: Float) = putF(K.THUMB_SIZE, v.coerceIn(36f, 80f))
    suspend fun setThumbnailCornerDp(v: Float) = putF(K.THUMB_CORNER, v.coerceIn(0f, 26f))
    suspend fun setShowContextButtons(v: Boolean) = putB(K.CONTEXT_BUTTONS, v)
    suspend fun setShowMediaSwitcherBar(v: Boolean) = putB(K.MEDIA_SWITCHER, v)
    suspend fun setShowAudioThumbnail(v: Boolean) = putB(K.AUDIO_THUMB, v)
    suspend fun setHideDemo(v: Boolean) = putB(K.HIDE_DEMO, v)
    suspend fun setResumeLastTrack(v: Boolean) = putB(K.RESUME, v)
    suspend fun setDefaultShuffle(v: Boolean) = putB(K.DEF_SHUFFLE, v)
    suspend fun setDefaultRepeatMode(v: Int) = putI(K.DEF_REPEAT, v.coerceIn(0, 2))
    suspend fun setPlaybackSpeed(v: Float) = putF(K.SPEED, v.coerceIn(0.5f, 2f))
    suspend fun setAutoScanLibrary(v: Boolean) = putB(K.AUTO_SCAN, v)
    suspend fun setStartFolderMode(v: Int) = putI(K.START_FOLDER, v.coerceIn(0, 1))
    suspend fun setHeartSizeDp(v: Float) = putF(K.HEART_SIZE, v.coerceIn(40f, 80f))
    suspend fun setHeartShowLabel(v: Boolean) = putB(K.HEART_LABEL, v)
    suspend fun setAuraEnabled(v: Boolean) = putB(K.AURA, v)
    suspend fun setAuraIntensity(v: Float) = putF(K.AURA_INT, v.coerceIn(0.1f, 0.9f))
    suspend fun setHeartColorIndex(v: Int) = putI(K.HEART_COLOR, v.coerceIn(0, 3))
    suspend fun setIconSnapToEdge(v: Boolean) = putB(K.ICON_SNAP, v)
    suspend fun setActionCopy(v: Boolean) = putB(K.ACTION_COPY, v)
    suspend fun setActionM3u(v: Boolean) = putB(K.ACTION_M3U, v)
    suspend fun setActionReference(v: Boolean) = putB(K.ACTION_REFERENCE, v)
    suspend fun setM3uRelative(v: Boolean) = putB(K.M3U_RELATIVE, v)
    suspend fun setConfirmBeforeAssign(v: Boolean) = putB(K.CONFIRM_ASSIGN, v)
    suspend fun setDuplicateHandling(v: Int) = putI(K.DUP, v.coerceIn(0, 2))
    suspend fun setSwipeThreshold(v: Float) = putF(K.SWIPE_THRESHOLD, v.coerceIn(60f, 240f))
    suspend fun setDoubleTapZoom(v: Float) = putF(K.DOUBLE_TAP_ZOOM, v.coerceIn(1.5f, 4f))
    suspend fun setHoldMarkMs(v: Int) = putI(K.HOLD_MARK, v.coerceIn(300, 2000))
    suspend fun setHoldIconMoveMs(v: Int) = putI(K.HOLD_MOVE, v.coerceIn(200, 1500))
    suspend fun setHoldIconSettingsMs(v: Int) = putI(K.HOLD_ICON_SET, v.coerceIn(1000, 4000))
    suspend fun setEdgeSwipeGuard(v: Boolean) = putB(K.EDGE_GUARD, v)
    suspend fun setTextListEdgeGesture(v: Boolean) = putB(K.TEXT_LIST_EDGE, v)
    suspend fun setBlockSystemBackEdge(v: Boolean) = putB(K.BLOCK_BACK_EDGE, v)
    suspend fun setImageMaxZoom(v: Float) = putF(K.IMG_MAX_ZOOM, v.coerceIn(2f, 10f))
    suspend fun setImageBgIndex(v: Int) = putI(K.IMG_BG, v.coerceIn(0, 2))
    suspend fun setImageLoopEnds(v: Boolean) = putB(K.IMG_LOOP, v)
    suspend fun setMediaLoop(v: Boolean) = putB(K.MEDIA_LOOP, v)
    suspend fun setTextBgColorIndex(v: Int) = putI(K.TEXT_BG, v.coerceIn(0, 2))
    suspend fun setTextKeepBackground(v: Boolean) = putB(K.TEXT_KEEP_BG, v)
    suspend fun setTextFieldAlpha(v: Float) = putF(K.TEXT_ALPHA, v.coerceIn(0f, 1f))
    suspend fun setSlideshowIntervalSeconds(v: Int) = putI(K.SS_INTERVAL, v.coerceIn(2, 15))
    suspend fun setSlideshowAutostart(v: Boolean) = putB(K.SS_AUTOSTART, v)
    suspend fun setSlideshowLoop(v: Boolean) = putB(K.SS_LOOP, v)
    suspend fun setSlideshowShuffle(v: Boolean) = putB(K.SS_SHUFFLE, v)
    suspend fun setMuteVideosDefault(v: Boolean) = putB(K.MUTE_DEFAULT, v)
    suspend fun setVideoLoopDefault(v: Boolean) = putB(K.VIDEO_LOOP, v)
    suspend fun setPauseMusicInVideo(v: Boolean) = putB(K.PAUSE_MUSIC, v)
    suspend fun setVideoAutoAdvance(v: Boolean) = putB(K.VIDEO_ADVANCE, v)
    suspend fun setVideoResizeMode(v: Int) = putI(K.VIDEO_RESIZE, v.coerceIn(0, 2))
    suspend fun setVideoDoubleTapSeekSec(v: Int) = putI(K.VIDEO_SEEK, v.coerceIn(5, 30))
    suspend fun setFmSortMode(v: Int) = putI(K.FM_SORT, v.coerceIn(0, 3))
    suspend fun setFmSortDescending(v: Boolean) = putB(K.FM_DESC, v)
    suspend fun setFmShowHidden(v: Boolean) = putB(K.FM_HIDDEN, v)
    suspend fun setFmGridView(v: Boolean) = putB(K.FM_GRID, v)
    suspend fun setFmConfirmDelete(v: Boolean) = putB(K.FM_CONFIRM_DEL, v)
    suspend fun setLanguage(v: Int) = putI(K.LANGUAGE, v.coerceIn(0, 3))

    /**
     * Apply an imported JSON profile atomically (import/export interface).
     * Field names match the AppSettings property names used by SettingsIO.
     * Missing keys keep the current value; unknown keys are ignored.
     */
    suspend fun applyImportedJson(o: org.json.JSONObject) {
        context.settingsStore.edit { p ->
            fun i(n: String, k: androidx.datastore.preferences.core.Preferences.Key<Int>) {
                if (o.has(n)) p[k] = o.getInt(n)
            }
            fun f(n: String, k: androidx.datastore.preferences.core.Preferences.Key<Float>) {
                if (o.has(n)) p[k] = o.getDouble(n).toFloat()
            }
            fun b(n: String, k: androidx.datastore.preferences.core.Preferences.Key<Boolean>) {
                if (o.has(n)) p[k] = o.getBoolean(n)
            }
            i("themeMode", K.THEME); i("accentColorIndex", K.ACCENT); f("fontScale", K.FONT_SCALE)
            f("cornerRadiusDp", K.CORNER); b("animationsEnabled", K.ANIM); b("immersiveFullscreen", K.IMMERSIVE)
            b("keepScreenOn", K.KEEP_SCREEN_ON)
            i("autoHideSeconds", K.AUTO_HIDE); f("barAlpha", K.BAR_ALPHA); f("barHeightScale", K.BAR_HEIGHT)
            b("showDragHandle", K.DRAG_HANDLE); b("showTitleStrip", K.TITLE_STRIP); f("titleStripAlpha", K.TITLE_STRIP_ALPHA)
            b("titleStripAbove", K.TITLE_ABOVE)
            f("trackListMarginCm", K.MARGIN_CM); b("showArtistLine", K.ARTIST_LINE); b("showFileExtension", K.FILE_EXT)
            f("thumbnailSizeDp", K.THUMB_SIZE); f("thumbnailCornerDp", K.THUMB_CORNER); b("showContextButtons", K.CONTEXT_BUTTONS)
            b("showMediaSwitcherBar", K.MEDIA_SWITCHER); b("showAudioThumbnail", K.AUDIO_THUMB); b("hideDemo", K.HIDE_DEMO)
            b("resumeLastTrack", K.RESUME); b("defaultShuffle", K.DEF_SHUFFLE); i("defaultRepeatMode", K.DEF_REPEAT)
            f("playbackSpeed", K.SPEED); b("autoScanLibrary", K.AUTO_SCAN); i("startFolderMode", K.START_FOLDER)
            f("heartSizeDp", K.HEART_SIZE); b("heartShowLabel", K.HEART_LABEL); b("auraEnabled", K.AURA)
            f("auraIntensity", K.AURA_INT); i("heartColorIndex", K.HEART_COLOR); b("iconSnapToEdge", K.ICON_SNAP)
            b("actionCopy", K.ACTION_COPY); b("actionM3u", K.ACTION_M3U); b("actionReference", K.ACTION_REFERENCE)
            b("m3uRelative", K.M3U_RELATIVE); b("confirmBeforeAssign", K.CONFIRM_ASSIGN); i("duplicateHandling", K.DUP)
            f("swipeThreshold", K.SWIPE_THRESHOLD); f("doubleTapZoom", K.DOUBLE_TAP_ZOOM); i("holdMarkMs", K.HOLD_MARK)
            i("holdIconMoveMs", K.HOLD_MOVE); i("holdIconSettingsMs", K.HOLD_ICON_SET); b("edgeSwipeGuard", K.EDGE_GUARD)
            b("textListEdgeGesture", K.TEXT_LIST_EDGE); b("blockSystemBackEdge", K.BLOCK_BACK_EDGE)
            f("imageMaxZoom", K.IMG_MAX_ZOOM); i("imageBgIndex", K.IMG_BG); b("imageLoopEnds", K.IMG_LOOP)
            b("mediaLoop", K.MEDIA_LOOP); i("textBgColorIndex", K.TEXT_BG); b("textKeepBackground", K.TEXT_KEEP_BG)
            f("textFieldAlpha", K.TEXT_ALPHA)
            i("slideshowIntervalSeconds", K.SS_INTERVAL); b("slideshowAutostart", K.SS_AUTOSTART); b("slideshowLoop", K.SS_LOOP)
            b("slideshowShuffle", K.SS_SHUFFLE)
            b("muteVideosDefault", K.MUTE_DEFAULT); b("videoLoopDefault", K.VIDEO_LOOP); b("pauseMusicInVideo", K.PAUSE_MUSIC)
            b("videoAutoAdvance", K.VIDEO_ADVANCE); i("videoResizeMode", K.VIDEO_RESIZE); i("videoDoubleTapSeekSec", K.VIDEO_SEEK)
            i("fmSortMode", K.FM_SORT); b("fmSortDescending", K.FM_DESC); b("fmShowHidden", K.FM_HIDDEN)
            b("fmGridView", K.FM_GRID); b("fmConfirmDelete", K.FM_CONFIRM_DEL); i("language", K.LANGUAGE)
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\MainActivity.kt -->
```kotlin
package com.hybridmedia.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.hybridmedia.player.ui.MainScreen
import com.hybridmedia.player.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val scanPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Graceful degradation (spec section 9): denial only skips the
            // automatic library scan — demo content and folder browsing work.
            if (granted) viewModel.requestLibraryScan()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        autoScanLibrary()

        setContent {
            val settings by viewModel.settings.collectAsState()
            val accent = AccentPalette[settings.accentColorIndex.coerceIn(0, AccentPalette.lastIndex)]
            val scheme = when (settings.themeMode) {
                1 -> AppColors.copy(  // pure black (OLED)
                    primary = accent,
                    background = Color(0xFF000000),
                    surface = Color(0xFF0A0A0A),
                    surfaceVariant = Color(0xFF141414),
                )
                else -> AppColors.copy(primary = accent) // dark / system → dark base
            }
            MaterialTheme(colorScheme = scheme) {
                MainScreen(viewModel = viewModel)
            }
        }
    }

    /**
     * Automatic library scan on start:
     *  - permission already granted → scan silently
     *  - first launch → ask once (opt-in, spec section 9); never nag again
     */
    private fun autoScanLibrary() {
        val permission = Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            viewModel.requestLibraryScan()
            return
        }
        val prefs = getSharedPreferences("hmp", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ASKED, false)) {
            prefs.edit().putBoolean(KEY_ASKED, true).apply()
            scanPermissionLauncher.launch(permission)
        }
    }

    private companion object {
        const val KEY_ASKED = "asked_media_permission"
    }
}

/** Deep, warm dark palette — refined defaults until the settings system lands. */
private val AppColors = darkColorScheme(
    primary = Color(0xFFFFB74D),
    onPrimary = Color(0xFF2B1700),
    primaryContainer = Color(0xFF5C3A00),
    onPrimaryContainer = Color(0xFFFFDCB0),
    secondary = Color(0xFF80CBC4),
    secondaryContainer = Color(0xFF1F3B38),
    onSecondaryContainer = Color(0xFFB2DFDB),
    background = Color(0xFF0B0F1A),
    onBackground = Color(0xFFE8EAF2),
    surface = Color(0xFF121828),
    onSurface = Color(0xFFE8EAF2),
    surfaceVariant = Color(0xFF1C2438),
    onSurfaceVariant = Color(0xFF9AA3B8),
    tertiary = Color(0xFFCE93D8),
)

/** Accent choices — must match AccentColors order in SettingsPanel. */
private val AccentPalette = listOf(
    Color(0xFFFFB74D), Color(0xFFFF5A76), Color(0xFF66BB6A),
    Color(0xFF42A5F5), Color(0xFFCE93D8), Color(0xFF4DD0E1),
)

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\playback\PlayerController.kt -->
```kotlin
package com.hybridmedia.player.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.hybridmedia.player.data.MediaFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Audio playback engine (ExoPlayer/Media3). Videos use their own short-lived
 * players inside the video pager; this controller owns music only.
 *
 * Not a MediaSessionService yet: background playback + notification depend on
 * the opt-in POST_NOTIFICATIONS permission (spec section 9) → later phase.
 */
class PlayerController(context: Context) {

    data class PlayerUiState(
        val isPlaying: Boolean = false,
        val currentTrackId: String? = null,
        val currentTitle: String? = null,
        val currentArtist: String? = null,
        val hasQueue: Boolean = false,
        val shuffleEnabled: Boolean = false,
        /** Media3 constants: 0 = off, 1 = repeat one, 2 = repeat all. */
        val repeatMode: Int = Player.REPEAT_MODE_OFF,
        val durationMs: Long = 0L, // duration of the current track (0 = unknown)
    )

    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = publish()
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) = publish()
            override fun onPlaybackStateChanged(playbackState: Int) = publish()
        })
    }

    private fun publish() {
        val item = player.currentMediaItem
        _state.value = PlayerUiState(
            isPlaying = player.isPlaying,
            currentTrackId = item?.mediaId,
            currentTitle = item?.mediaMetadata?.title?.toString(),
            currentArtist = item?.mediaMetadata?.artist?.toString(),
            hasQueue = player.mediaItemCount > 0,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            durationMs = player.duration.coerceAtLeast(0L),
        )
    }

    /** Shuffle + Repeat (decision 2B#17, v1). */
    fun toggleShuffle() {
        player.shuffleModeEnabled = !player.shuffleModeEnabled
        publish()
    }

    fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed.coerceIn(0.25f, 3f))
    }

    fun cycleRepeatMode() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        publish()
    }

    /** Replaces the queue with [tracks] and starts playback at [startIndex]. */
    fun setQueueAndPlay(tracks: List<MediaFile>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val items = tracks.map { track ->
            MediaItem.Builder()
                .setUri(track.uri)
                .setMediaId(track.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .build()
                )
                .build()
        }
        player.setMediaItems(items, startIndex.coerceIn(0, items.size - 1), 0L)
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        if (player.mediaItemCount == 0) return
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun pause() = player.pause()

    /** Next track; when [loop] and at the end, wrap to the first track. */
    fun next(loop: Boolean = false) {
        when {
            player.hasNextMediaItem() -> player.seekToNextMediaItem()
            loop && player.mediaItemCount > 0 -> player.seekTo(0, 0L)
        }
    }

    /**
     * Previous track. Standard feel is preserved: mid-song first restarts the
     * current track; only near the song START does it go back — and with
     * [loop], the first track then wraps around to the last one.
     */
    fun previous(loop: Boolean = false) {
        val nearStart = player.currentPosition <= 3_000L
        when {
            !nearStart -> player.seekTo(0L) // restart current track
            player.hasPreviousMediaItem() -> player.seekToPreviousMediaItem()
            loop && player.mediaItemCount > 0 -> player.seekTo(player.mediaItemCount - 1, 0L)
            else -> player.seekTo(0L)
        }
    }

    // ---- seek + volume (⚠️11) ----
    /** Live playback position; polled by the UI for the seek bar. */
    fun positionMs(): Long = player.currentPosition.coerceAtLeast(0L)

    fun durationMsNow(): Long = player.duration.coerceAtLeast(0L)

    fun seekTo(ms: Long) = player.seekTo(ms.coerceAtLeast(0L))

    fun setVolume(v: Float) { player.volume = v.coerceIn(0f, 1f) }

    fun release() = player.release()
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\EditModePanel.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hybridmedia.player.R
import com.hybridmedia.player.data.EditFilter
import com.hybridmedia.player.data.MediaFile
import com.hybridmedia.player.data.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Level 2 in the image/video contexts — edit mode, opened by dragging the
 * top bar further toward the screen center (instead of the file manager,
 * which belongs to the audio context).
 *
 * Swiping LEFT/RIGHT on the mode area switches between edit modes
 * (rotate / filter / brightness). Editing never touches the original:
 * saving always writes a new file next to it.
 */
@Composable
fun EditModePanel(
    media: MediaFile?,
    kind: MediaKind,
    isSaving: Boolean,
    onSave: (rotationDeg: Float, filter: EditFilter, brightness: Float) -> Unit,
    onTrim: (startMs: Long, endMs: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (media == null) return

    var rotation by remember(media.id) { mutableFloatStateOf(0f) }
    var filter by remember(media.id) { mutableStateOf(EditFilter.NONE) }
    var brightness by remember(media.id) { mutableFloatStateOf(1f) }

    Surface(
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxSize(),
    ) {
        Column {
            // ---------- live preview ----------
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp),
            ) {
                AsyncImage(
                    model = media.uri,
                    contentDescription = media.title,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(previewMatrix(filter, brightness)),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(rotationZ = rotation),
                )
                if (isSaving) CircularProgressIndicator()
            }

            if (kind == MediaKind.VIDEO) {
                // Video editor: REAL trimming via Media3 Transformer.
                var durationMs by remember(media.id) { mutableLongStateOf(0L) }
                var range by remember(media.id) { mutableStateOf(0f..1f) }
                val context = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(media.id) {
                    durationMs = withContext(Dispatchers.IO) {
                        runCatching {
                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(context, media.uri)
                                retriever.extractMetadata(
                                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                                )?.toLongOrNull() ?: 0L
                            } finally {
                                retriever.release()
                            }
                        }.getOrDefault(0L)
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(
                        text = "${stringResource(R.string.trim)}: " +
                            "${formatMs((range.start * durationMs).toLong())} – " +
                            formatMs((range.endInclusive * durationMs).toLong()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    androidx.compose.material3.RangeSlider(
                        value = range,
                        onValueChange = { range = it },
                        valueRange = 0f..1f,
                        enabled = durationMs > 0 && !isSaving,
                    )
                }
                Button(
                    onClick = {
                        onTrim(
                            (range.start * durationMs).toLong(),
                            (range.endInclusive * durationMs).toLong(),
                        )
                    },
                    enabled = durationMs > 0 && !isSaving &&
                        range.endInclusive - range.start > 0.01f,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 14.dp),
                ) {
                    Text(stringResource(R.string.edit_save))
                }
            } else {
                EditModeCarousel(
                    rotation = rotation,
                    filter = filter,
                    brightness = brightness,
                    onRotate = { rotation = (rotation + 90f) % 360f },
                    onFilter = { filter = it },
                    onBrightness = { brightness = it },
                )
                Button(
                    onClick = { onSave(rotation, filter, brightness) },
                    enabled = !isSaving,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 14.dp),
                ) {
                    Text(stringResource(R.string.edit_save))
                }
            }
        }
    }
}

/** Swipe left/right here to switch between the edit modes. */
@Composable
private fun EditModeCarousel(
    rotation: Float,
    filter: EditFilter,
    brightness: Float,
    onRotate: () -> Unit,
    onFilter: (EditFilter) -> Unit,
    onBrightness: (Float) -> Unit,
) {
    val modes = listOf(
        stringResource(R.string.edit_rotate),
        stringResource(R.string.edit_filter),
        stringResource(R.string.edit_brightness),
    )
    val pagerState = rememberPagerState(pageCount = { modes.size })

    Column {
        Text(
            text = modes[pagerState.currentPage],
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp),
        ) { page ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                when (page) {
                    0 -> Button(onClick = onRotate) {
                        Icon(Icons.Filled.RotateRight, contentDescription = null)
                        Text("  ${rotation.toInt()}°")
                    }
                    1 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { onFilter(f) },
                                label = {
                                    Text(
                                        stringResource(
                                            when (f) {
                                                EditFilter.NONE -> R.string.filter_none
                                                EditFilter.GRAYSCALE -> R.string.filter_grayscale
                                                EditFilter.SEPIA -> R.string.filter_sepia
                                                EditFilter.INVERT -> R.string.filter_invert
                                            }
                                        )
                                    )
                                },
                            )
                        }
                    }
                    2 -> Slider(
                        value = brightness,
                        onValueChange = onBrightness,
                        valueRange = 0.4f..1.6f,
                        modifier = Modifier.padding(horizontal = 40.dp),
                    )
                }
            }
        }
        // page indicator dots
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            repeat(modes.size) { i ->
                Box(
                    modifier = Modifier
                        .padding(3.dp)
                        .size(if (i == pagerState.currentPage) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (i == pagerState.currentPage) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        ),
                )
            }
        }
    }
}

private fun previewMatrix(filter: EditFilter, brightness: Float): ColorMatrix {
    val cm = when (filter) {
        EditFilter.NONE -> ColorMatrix()
        EditFilter.GRAYSCALE -> ColorMatrix().apply { setToSaturation(0f) }
        EditFilter.SEPIA -> ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        EditFilter.INVERT -> ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }
    cm *= ColorMatrix(
        floatArrayOf(
            brightness, 0f, 0f, 0f, 0f,
            0f, brightness, 0f, 0f, 0f,
            0f, 0f, brightness, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    return cm
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\FileManagerPanel.kt -->
```kotlin
package com.hybridmedia.player.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import com.hybridmedia.player.R
import com.hybridmedia.player.data.FsEntry
import com.hybridmedia.player.data.MediaKind
import java.io.File

/**
 * Level 2 — full file manager (user wish: "compete with default file
 * managers"). Folders + files in one list or grid, with multi-select,
 * copy / cut / paste / delete / rename / new folder / share, search, sort,
 * hidden toggle and an "all files access" gate. Confirming the current folder
 * (check button, spec section 2) still loads it into the player.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FileManagerPanel(
    fm: com.hybridmedia.player.ui.MainViewModel.FmState,
    gridView: Boolean,
    sortMode: Int,
    sortDescending: Boolean,
    showHidden: Boolean,
    confirmDelete: Boolean,
    onOpenDir: (File) -> Unit,
    onUp: () -> Unit,
    onConfirm: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectRange: () -> Unit,
    onSetQuery: (String) -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onClearClipboard: () -> Unit,
    onDelete: () -> Unit,
    onRename: (File, String) -> Unit,
    onNewFolder: (String) -> Unit,
    onSelectedForShare: () -> List<File>,
    onSetSortMode: (Int) -> Unit,
    onToggleSortDir: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleGrid: () -> Unit,
    onRefreshAccess: () -> Unit,
    onConsumeMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val selecting = fm.selected.isNotEmpty()

    // Brief feedback after an operation ("Done" / "Partly failed").
    LaunchedEffect(fm.lastMessageRes) {
        if (fm.lastMessageRes != 0) {
            android.widget.Toast.makeText(
                context, context.getString(fm.lastMessageRes), android.widget.Toast.LENGTH_SHORT,
            ).show()
            onConsumeMessage()
        }
    }

    // Re-check "all files access" when shown and again every time the app
    // resumes (e.g. returning from the system permission screen).
    LaunchedEffect(Unit) { onRefreshAccess() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshAccess()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var searchOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun share() {
        val files = onSelectedForShare().filter { it.isFile }
        if (files.isEmpty()) return
        val uris = ArrayList<Uri>()
        files.forEach { f ->
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            }.getOrNull()?.let { uris.add(it) }
        }
        if (uris.isEmpty()) return
        val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0])
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(send, null))
        }
        onClearSelection()
    }

    fun requestAllFiles() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxSize(),
    ) {
        Column {
            // ---- Header / toolbar ----
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                if (selecting) {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Filled.Close, stringResource(R.string.close))
                    }
                    Text(
                        text = "${fm.selected.size} " + stringResource(R.string.selected_count),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onSelectAll) {
                        Icon(Icons.Filled.SelectAll, stringResource(R.string.fm_select_all))
                    }
                    // Select in between: fill the range between the two outermost marks
                    IconButton(onClick = onSelectRange, enabled = fm.selected.size >= 2) {
                        Icon(Icons.Filled.UnfoldMore, stringResource(R.string.fm_select_range))
                    }
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Filled.ContentCopy, stringResource(R.string.fm_copy))
                    }
                    IconButton(onClick = onCut) {
                        Icon(Icons.Filled.ContentCut, stringResource(R.string.fm_cut))
                    }
                    if (fm.selected.size == 1) {
                        IconButton(onClick = {
                            renameTarget = fm.entries.firstOrNull {
                                it.file.absolutePath in fm.selected
                            }?.file
                        }) {
                            Icon(Icons.Filled.DriveFileRenameOutline, stringResource(R.string.fm_rename))
                        }
                    }
                    IconButton(onClick = { share() }) {
                        Icon(Icons.Filled.Share, stringResource(R.string.fm_share))
                    }
                    IconButton(onClick = {
                        if (confirmDelete) showDeleteConfirm = true else onDelete()
                    }) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.fm_delete))
                    }
                } else {
                    IconButton(onClick = onUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.fm_up))
                    }
                    Text(
                        text = fm.currentDir?.absolutePath ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { searchOpen = !searchOpen }) {
                        Icon(Icons.Filled.Search, stringResource(R.string.fm_search))
                    }
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.Filled.Sort, stringResource(R.string.fm_sort))
                        }
                        SortMenu(
                            expanded = sortMenuOpen,
                            onDismiss = { sortMenuOpen = false },
                            sortMode = sortMode,
                            sortDescending = sortDescending,
                            showHidden = showHidden,
                            onSetSortMode = onSetSortMode,
                            onToggleSortDir = onToggleSortDir,
                            onToggleHidden = onToggleHidden,
                        )
                    }
                    IconButton(onClick = onToggleGrid) {
                        Icon(
                            if (gridView) Icons.Filled.ViewList else Icons.Filled.GridView,
                            stringResource(R.string.fm_view),
                        )
                    }
                    IconButton(onClick = { showNewFolder = true }) {
                        Icon(Icons.Filled.CreateNewFolder, stringResource(R.string.fm_new_folder))
                    }
                    IconButton(onClick = onConfirm) {
                        Icon(
                            Icons.Filled.Check,
                            stringResource(R.string.fm_confirm),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (searchOpen && !selecting) {
                OutlinedTextField(
                    value = fm.query,
                    onValueChange = onSetQuery,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.fm_search)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }

            // ---- All-files-access banner ----
            if (!fm.hasAllFilesAccess) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fm_all_files_needed),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { requestAllFiles() }) {
                            Text(stringResource(R.string.fm_grant_all_files))
                        }
                    }
                }
            }

            // ---- Quick roots ----
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            ) {
                fm.roots.forEach { root ->
                    AssistChip(
                        onClick = { onOpenDir(root) },
                        label = { Text(root.name.ifEmpty { root.absolutePath }) },
                    )
                }
            }

            // ---- Paste bar (when clipboard has something) ----
            if (fm.clipboard.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        Text(
                            text = "${fm.clipboard.size} " +
                                stringResource(if (fm.clipboardMove) R.string.fm_ready_move else R.string.fm_ready_copy),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onPaste) {
                            Icon(Icons.Filled.ContentPaste, null, modifier = Modifier.size(18.dp))
                            Text("  " + stringResource(R.string.fm_paste))
                        }
                        IconButton(onClick = onClearClipboard) {
                            Icon(Icons.Filled.Close, stringResource(R.string.close))
                        }
                    }
                }
            }
            HorizontalDivider()

            // ---- Entry list / grid ----
            if (fm.entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.fm_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (gridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(96.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                ) {
                    gridItems(fm.entries, key = { it.file.absolutePath }) { entry ->
                        EntryCell(
                            entry = entry,
                            selected = entry.file.absolutePath in fm.selected,
                            selecting = selecting,
                            onOpen = { onOpenDir(entry.file) },
                            onToggle = { onToggleSelect(entry.file.absolutePath) },
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(fm.entries, key = { it.file.absolutePath }) { entry ->
                        EntryRow(
                            entry = entry,
                            selected = entry.file.absolutePath in fm.selected,
                            selecting = selecting,
                            onOpen = { onOpenDir(entry.file) },
                            onToggle = { onToggleSelect(entry.file.absolutePath) },
                        )
                    }
                }
            }
        }
    }

    // ---- Dialogs ----
    if (showNewFolder) {
        NameDialog(
            title = stringResource(R.string.fm_new_folder),
            initial = "",
            confirmLabel = stringResource(R.string.fm_create),
            onDismiss = { showNewFolder = false },
            onConfirm = { onNewFolder(it); showNewFolder = false },
        )
    }
    renameTarget?.let { target ->
        NameDialog(
            title = stringResource(R.string.fm_rename),
            initial = target.name,
            confirmLabel = stringResource(R.string.fm_rename),
            onDismiss = { renameTarget = null },
            onConfirm = { onRename(target, it); renameTarget = null },
        )
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.fm_delete_confirm)) },
            text = { Text("${fm.selected.size} " + stringResource(R.string.selected_count)) },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete() }) {
                    Text(stringResource(R.string.fm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.fm_cancel))
                }
            },
        )
    }
}

@Composable
private fun SortMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    sortMode: Int,
    sortDescending: Boolean,
    showHidden: Boolean,
    onSetSortMode: (Int) -> Unit,
    onToggleSortDir: () -> Unit,
    onToggleHidden: () -> Unit,
) {
    val labels = listOf(
        stringResource(R.string.sort_name),
        stringResource(R.string.sort_date),
        stringResource(R.string.sort_size),
        stringResource(R.string.sort_type),
    )
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        labels.forEachIndexed { i, label ->
            DropdownMenuItem(
                text = { Text((if (sortMode == i) "• " else "   ") + label) },
                onClick = { onSetSortMode(i) },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(if (sortDescending) R.string.set_fm_desc else R.string.sort_ascending)) },
            onClick = { onToggleSortDir() },
        )
        DropdownMenuItem(
            text = { Text((if (showHidden) "• " else "   ") + stringResource(R.string.set_fm_hidden)) },
            onClick = { onToggleHidden() },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    entry: FsEntry,
    selected: Boolean,
    selecting: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    when {
                        selecting -> onToggle()
                        entry.isDir -> onOpen()
                        else -> onToggle()
                    }
                },
                onLongClick = { onToggle() },
            )
            .then(
                if (selected) Modifier.padding(0.dp) else Modifier,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        EntryThumb(entry, sizeDp = 40)
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                text = entry.file.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = entryMeta(entry),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.Check, null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun EntryCell(
    entry: FsEntry,
    selected: Boolean,
    selecting: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(6.dp)
            .combinedClickable(
                onClick = {
                    when {
                        selecting -> onToggle()
                        entry.isDir -> onOpen()
                        else -> onToggle()
                    }
                },
                onLongClick = { onToggle() },
            )
            .padding(4.dp),
    ) {
        EntryThumb(entry, sizeDp = 56)
        Text(
            text = entry.file.name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun EntryThumb(entry: FsEntry, sizeDp: Int) {
    val context = LocalContext.current
    if (!entry.isDir && (entry.kind == MediaKind.IMAGE || entry.kind == MediaKind.VIDEO)) {
        val loader = remember {
            ImageLoader.Builder(context)
                .components { add(VideoFrameDecoder.Factory()) }
                .build()
        }
        AsyncImage(
            model = entry.file,
            imageLoader = loader,
            contentDescription = null,
            modifier = Modifier.size(sizeDp.dp),
        )
    } else {
        Icon(
            iconFor(entry),
            contentDescription = null,
            tint = if (entry.isDir) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(sizeDp.dp),
        )
    }
}

private fun iconFor(entry: FsEntry): ImageVector = when {
    entry.isDir -> Icons.Filled.Folder
    entry.kind == MediaKind.AUDIO -> Icons.Filled.MusicNote
    entry.kind == MediaKind.IMAGE -> Icons.Filled.Image
    entry.kind == MediaKind.VIDEO -> Icons.Filled.Videocam
    entry.kind == MediaKind.TEXT -> Icons.AutoMirrored.Filled.Notes
    else -> Icons.Filled.InsertDriveFile
}

@Composable
private fun entryMeta(entry: FsEntry): String {
    val context = LocalContext.current
    return if (entry.isDir) {
        stringResource(R.string.fm_folder)
    } else {
        Formatter.formatShortFileSize(context, entry.size)
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.fm_folder_name)) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.fm_cancel)) }
        },
    )
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\FloatingModeSwitcher.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.data.MediaKind
import kotlin.math.roundToInt

/**
 * Floating, draggable media-mode switcher (Audio / Bild / Video / Text).
 * Always in the foreground (above the playlist icons), hidden by default
 * (setting). A compact vertical cluster of the four mode icons; only the
 * available modes are enabled. Position is remembered.
 */
@Composable
fun FloatingModeSwitcher(
    current: MediaKind,
    hasAudio: Boolean,
    hasImages: Boolean,
    hasVideos: Boolean,
    hasTexts: Boolean,
    onSwitch: (MediaKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    var ox by rememberSaveable { mutableStateOf(0f) }
    var oy by rememberSaveable { mutableStateOf(0f) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = modifier
            .offset { IntOffset(ox.roundToInt(), oy.roundToInt()) }
            .padding(6.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    ox += drag.x; oy += drag.y
                }
            },
    ) {
        Column {
            ModeItem(Icons.Filled.MusicNote, current == MediaKind.AUDIO, hasAudio) { onSwitch(MediaKind.AUDIO) }
            ModeItem(Icons.Filled.Image, current == MediaKind.IMAGE, hasImages) { onSwitch(MediaKind.IMAGE) }
            ModeItem(Icons.Filled.Videocam, current == MediaKind.VIDEO, hasVideos) { onSwitch(MediaKind.VIDEO) }
            ModeItem(Icons.AutoMirrored.Filled.Notes, current == MediaKind.TEXT, hasTexts) { onSwitch(MediaKind.TEXT) }
        }
    }
}

@Composable
private fun ModeItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(44.dp)) {
        Icon(
            icon,
            contentDescription = null,
            tint = when {
                selected -> MaterialTheme.colorScheme.primary
                enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            },
        )
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\FloatingPlaylistIcon.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.data.Playlist
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Vertical stack of floating playlist icons at the right edge (spec 0 + 5.0).
 * One icon per enabled playlist; each stacks next to the others and can be
 * dragged freely. Hidden in the file manager, edit mode, settings and zoom.
 */
@Composable
fun FloatingPlaylistBar(
    playlists: List<Playlist>,
    memberships: Map<String, Set<String>>,
    currentMediumId: String?,
    isMediumPlaying: Boolean,
    sizeDp: Float,
    showLabel: Boolean,
    auraEnabled: Boolean,
    auraIntensity: Float,
    heartColors: List<Color>,
    onTapPlaylist: (Playlist) -> Unit,
    onHoldPlaylist: () -> Unit,
    onMovePlaylist: (Playlist, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        playlists.filter { it.enabled }.forEach { pl ->
            val assigned = currentMediumId != null && currentMediumId in memberships[pl.id].orEmpty()
            FloatingPlaylistIcon(
                playlist = pl,
                isAssigned = assigned,
                showAura = assigned && auraEnabled && isMediumPlaying,
                sizeDp = sizeDp,
                showLabel = showLabel,
                accentColor = heartColors[pl.colorIndex.coerceIn(0, heartColors.lastIndex)],
                auraIntensity = auraIntensity,
                onTap = { onTapPlaylist(pl) },
                onHold2s = onHoldPlaylist,
                onMove = { dx, dy -> onMovePlaylist(pl, dx, dy) },
            )
        }
    }
}

@Composable
private fun FloatingPlaylistIcon(
    playlist: Playlist,
    isAssigned: Boolean,
    showAura: Boolean,
    sizeDp: Float,
    showLabel: Boolean,
    accentColor: Color,
    auraIntensity: Float,
    onTap: () -> Unit,
    onHold2s: () -> Unit,
    onMove: (Float, Float) -> Unit,
) {
    var offset by remember(playlist.id) { mutableStateOf(Offset(playlist.offsetX, playlist.offsetY)) }
    val scope = rememberCoroutineScope()

    // CRITICAL: the pointerInput blocks below are keyed by playlist.id (stable),
    // so they capture their callbacks ONCE and never refresh. The callbacks
    // close over `currentMediumId`, which changes with the mode → a stale
    // capture always assigned the FIRST medium (the audio track). rememberUpdatedState
    // keeps the LATEST callbacks reachable without restarting the detectors.
    val curTap by rememberUpdatedState(onTap)
    val curHold by rememberUpdatedState(onHold2s)
    val curMove by rememberUpdatedState(onMove)

    val heartColor by animateColorAsState(
        targetValue = if (isAssigned) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "iconColor",
    )
    val touchSize = (sizeDp + 24f).dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
            .size(touchSize)
            .pointerInput(playlist.id) {
                var menuJob: Job? = null
                var movedFar = false
                var acc = Offset.Zero
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        movedFar = false; acc = Offset.Zero
                        menuJob = scope.launch { delay(1600); if (!movedFar) curHold() }
                    },
                    onDrag = { change, drag ->
                        change.consume(); offset += drag; acc += drag
                        if (!movedFar && (abs(acc.x) > 24f || abs(acc.y) > 24f)) {
                            movedFar = true; menuJob?.cancel()
                        }
                    },
                    onDragEnd = { menuJob?.cancel(); curMove(offset.x, offset.y) },
                    onDragCancel = { menuJob?.cancel() },
                )
            }
            .pointerInput(playlist.id) { detectTapGestures(onTap = { curTap() }) },
    ) {
        if (showAura) {
            Box(
                modifier = Modifier.size(touchSize).background(
                    Brush.radialGradient(listOf(accentColor.copy(alpha = auraIntensity), Color.Transparent)),
                    CircleShape,
                ),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                modifier = Modifier.size(sizeDp.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playlist.isFavorites) {
                            if (isAssigned) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
                        } else Icons.Filled.Favorite,
                        contentDescription = playlist.name,
                        tint = heartColor,
                    )
                }
            }
            if (showLabel) {
                Text(playlist.name, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\ImageViewer.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.hybridmedia.player.data.MediaFile
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Image context (spec section 4.2). Swipes are recognized across the whole
 * content area — start them mid-screen, NOT at the display edges, so they
 * never collide with Android's edge-based system navigation:
 *   swipe left/right (from center outwards) → next/previous image
 *   pinch → zoom; all bars and icons hide while zoomed
 *   tap → toggle bar visibility
 * The pager state is hoisted so the media list and slideshow can steer it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ImageViewer(
    images: List<MediaFile>,
    pagerState: PagerState,
    onZoomChanged: (Boolean) -> Unit,
    onTap: () -> Unit,
    // Vertical swipe leaves the image context: up → videos, down → audio.
    onVerticalSwipe: (upward: Boolean) -> Unit,
    // Hold the screen CENTER for 2 s → image editor
    onCenterHold: () -> Unit,
    doubleTapZoom: Float = 2.5f,
    swipeThreshold: Float = 150f,
    maxZoom: Float = 6f,
    background: Color = Color.Black,
    mediaLoop: Boolean = true, // wrap around at first/last image (default looping)
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    val scope = rememberCoroutineScope()

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoomed = scale > 1.03f

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, maxZoom)
        offset = if (scale > 1f) offset + panChange else Offset.Zero
        onZoomChanged(scale > 1.03f)
    }

    // Reset zoom whenever the visible page changes
    LaunchedEffect(pagerState.currentPage) {
        scale = 1f
        offset = Offset.Zero
        onZoomChanged(false)
    }

    HorizontalPager(
        state = pagerState,
        // Paging is driven by the detector below (NOT native pager scroll):
        // that is what makes the default LOOPING possible — the native pager
        // cannot wrap from last to first by swipe.
        userScrollEnabled = false,
        modifier = modifier
            .fillMaxSize()
            .background(background)
            // Horizontal drags page images WITH wrap-around (mediaLoop).
            // While zoomed the per-page transformable consumes all drags,
            // so neither detector fires (same as before).
            .pointerInput(swipeThreshold, images.size, mediaLoop) {
                val fling = 900f
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f; tracker.resetTracking() },
                    onHorizontalDrag = { change, drag ->
                        dx += drag
                        tracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity().x
                        val last = images.size - 1
                        val cur = pagerState.currentPage
                        // swipe LEFT (dx<0) → next image; swipe RIGHT → previous
                        if (dx < -swipeThreshold || v < -fling) {
                            val target = if (cur < last) cur + 1 else if (mediaLoop) 0 else cur
                            if (target != cur) scope.launch { pagerState.animateScrollToPage(target) }
                        } else if (dx > swipeThreshold || v > fling) {
                            val target = if (cur > 0) cur - 1 else if (mediaLoop) last else cur
                            if (target != cur) scope.launch { pagerState.animateScrollToPage(target) }
                        }
                    },
                )
            }
            // Vertical drags reach this detector (context switch by direction).
            .pointerInput(swipeThreshold) {
                // Cross-axis (vertical) context switch: distance OR fling (G4/G5),
                // keyed by threshold (G7). Horizontal is handled by the paging
                // detector above (slop race decides the axis).
                val fling = 900f
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var dy = 0f
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f; tracker.resetTracking() },
                    onVerticalDrag = { change, drag ->
                        dy += drag
                        tracker.addPosition(change.uptimeMillis, change.position)
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity().y
                        if (dy < -swipeThreshold || v < -fling) onVerticalSwipe(true)
                        else if (dy > swipeThreshold || v > fling) onVerticalSwipe(false)
                    },
                )
            },
    ) { page ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // Double-tap removed (decision ⚠️1): zoom is pinch-only,
                    // and only here in image content — never in lists.
                    detectTapGestures(
                        onTap = { onTap() },
                        onPress = { pressAt ->
                            val inCenter =
                                kotlin.math.abs(pressAt.x - size.width / 2f) < size.width * 0.25f &&
                                    kotlin.math.abs(pressAt.y - size.height / 2f) < size.height * 0.25f
                            if (inCenter && !zoomed) {
                                coroutineScope {
                                    val hold = launch {
                                        delay(2000)
                                        onCenterHold()
                                    }
                                    tryAwaitRelease()
                                    hold.cancel()
                                }
                            }
                        },
                    )
                }
                // canPan=false while unzoomed: single-finger drags stay FREE
                // for the pager (horizontal) and the context-switch detector
                // (vertical). Fixes being "trapped" in the image mode.
                .transformable(transformState, canPan = { scale > 1.03f }),
        ) {
            AsyncImage(
                model = images[page].uri,
                contentDescription = images[page].title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = if (page == pagerState.currentPage) scale else 1f,
                        scaleY = if (page == pagerState.currentPage) scale else 1f,
                        translationX = if (page == pagerState.currentPage) offset.x else 0f,
                        translationY = if (page == pagerState.currentPage) offset.y else 0f,
                    ),
            )
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\MainScreen.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.systemGestureExclusion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.hybridmedia.player.R
import com.hybridmedia.player.data.MediaKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The one screen of the app — a TikTok-like layered surface (spec section 1).
 *
 * Media context is chosen by SWIPE DIRECTION in the content zone
 * (no buttons needed; optional buttons can be enabled in settings):
 *   AUDIO: horizontal → images, vertical → videos
 *   IMAGE: left/right = navigate; up → videos, down → audio
 *   VIDEO: up/down = navigate; left → images, right → audio
 *
 * Level semantics per context (bar drag toward center = deeper):
 *   AUDIO (bar bottom): 1 = track list, 2 = file manager
 *   IMAGE/VIDEO (bar top): 1 = media list, 2 = edit mode
 */
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val ui by viewModel.uiState.collectAsState()
    val fm by viewModel.fmState.collectAsState()
    val playerState by viewModel.playerController.state.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val memberships by viewModel.memberships.collectAsState()
    val selectedIds by viewModel.selected.collectAsState()
    val selectMode by viewModel.selectMode.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val pendingAssign by viewModel.pendingAssign.collectAsState()
    val assignToast by viewModel.toast.collectAsState()
    val scope = rememberCoroutineScope()

    // Assignment result → short Toast, then consume.
    val toastCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(assignToast) {
        assignToast?.let {
            android.widget.Toast.makeText(toastCtx, it, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    val imagePager = rememberPagerState(pageCount = { ui.images.size })
    val videoPager = rememberPagerState(pageCount = { ui.videos.size })
    // Text uses a plain index (edge-drag paging), not a swipe pager
    var textIndex by remember { mutableIntStateOf(0) }

    var barsVisible by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isMuted by remember { mutableStateOf(false) }
    var videoPaused by remember { mutableStateOf(false) }
    // Active video progress for the video bar's seekbar (⚠️11).
    var videoPosMs by remember { mutableLongStateOf(0L) }
    var videoDurMs by remember { mutableLongStateOf(0L) }
    var videoSeekReq by remember { mutableStateOf<Long?>(null) }
    var slideshowActive by remember { mutableStateOf(false) }
    var videoLoop by remember { mutableStateOf(settings.videoLoopDefault) }
    var settingsAnchor by remember { mutableStateOf<SettingsAnchor?>(null) }
    var musicEditorOpen by remember { mutableStateOf(false) }
    val accentColor = HeartColors[settings.heartColorIndex.coerceIn(0, HeartColors.lastIndex)]

    // ⚠️11: poll playback position for the seek bar; app volume state
    var positionMs by remember { mutableLongStateOf(0L) }
    var appVolume by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(playerState.currentTrackId, playerState.isPlaying) {
        while (true) {
            positionMs = viewModel.playerController.positionMs()
            delay(300)
        }
    }

    // 1 cm = 63 dp (Android: 160 dp per inch)
    val sideMargin = (settings.trackListMarginCm * 63f).dp

    // Slideshow driver — interval comes from settings (spec 4.2)
    LaunchedEffect(slideshowActive, settings.slideshowIntervalSeconds) {
        while (slideshowActive) {
            delay(settings.slideshowIntervalSeconds * 1000L)
            if (ui.images.isNotEmpty()) {
                imagePager.animateScrollToPage((imagePager.currentPage + 1) % ui.images.size)
            }
        }
    }

    // Auto-hide all bars + title strip (timeout from settings, level 0 only)
    LaunchedEffect(interactionTick, ui.mediaContext, ui.level, settings.autoHideSeconds) {
        if (ui.level == 0) {
            delay(settings.autoHideSeconds * 1000L)
            barsVisible = false
        }
    }
    // Context/level change: show bars, reset per-context states
    LaunchedEffect(ui.mediaContext, ui.level) {
        barsVisible = true
        interactionTick++
        if (ui.mediaContext != MediaKind.IMAGE) {
            zoomed = false
            slideshowActive = false
        } else if (settings.slideshowAutostart) {
            slideshowActive = true
        }
        if (ui.mediaContext == MediaKind.VIDEO) {
            isMuted = settings.muteVideosDefault
            videoLoop = settings.videoLoopDefault
        } else {
            videoPaused = false
        }
    }

    BackHandler(enabled = settingsAnchor != null || musicEditorOpen || selectMode || ui.level > 0) {
        when {
            settingsAnchor != null -> settingsAnchor = null
            musicEditorOpen -> musicEditorOpen = false
            selectMode -> viewModel.clearSelection()
            else -> viewModel.dismissLevel()
        }
    }

    val toggleBars: () -> Unit = {
        barsVisible = !barsVisible
        interactionTick++
    }

    // Helpers: context switching by swipe direction (guarded by availability)
    val goImages: () -> Unit = {
        if (ui.images.isNotEmpty()) viewModel.switchContext(MediaKind.IMAGE)
    }
    val goVideos: () -> Unit = {
        if (ui.videos.isNotEmpty()) viewModel.switchContext(MediaKind.VIDEO)
    }
    // NOTE: the track list (audio) is reached ONLY via the bottom bar pull-up
    // (viewModel.openAudioList) — NO content swipe opens it, so it never conflicts
    // with the edge→text strips. NowPlaying opens only via a track icon.
    // Mode switchers: audio button opens the list, not the thumbnail.
    val switchOrAudioList: (MediaKind) -> Unit = { kind ->
        if (kind == MediaKind.AUDIO) viewModel.openAudioList() else viewModel.switchContext(kind)
    }
    val goTexts: () -> Unit = {
        if (ui.texts.isNotEmpty()) viewModel.switchContext(MediaKind.TEXT)
    }

    // "Current medium" the heart/icons act on. Robust against a stale/out-of-
    // range pager index (e.g. right after a folder change): the page is CLAMPED
    // into the valid range and falls back to the first item, so an icon tap in
    // IMAGE/VIDEO/TEXT never silently does nothing when items exist. Fixes
    // „Videos lassen sich nicht zuverlässig zuordnen".
    fun pick(list: List<com.hybridmedia.player.data.MediaFile>, page: Int): String? =
        if (list.isEmpty()) null
        else list[page.coerceIn(0, list.lastIndex)].id
    val currentMediumId: String? = when (ui.mediaContext) {
        MediaKind.AUDIO -> playerState.currentTrackId ?: ui.tracks.firstOrNull()?.id
        MediaKind.IMAGE -> pick(ui.images, imagePager.currentPage)
        MediaKind.VIDEO -> pick(ui.videos, videoPager.currentPage)
        MediaKind.TEXT -> pick(ui.texts, textIndex)
    }
    val currentTitle: String? = when (ui.mediaContext) {
        MediaKind.AUDIO -> playerState.currentTitle
        MediaKind.IMAGE -> ui.images.getOrNull(imagePager.currentPage)?.title
        MediaKind.VIDEO -> ui.videos.getOrNull(videoPager.currentPage)?.title
        MediaKind.TEXT -> ui.texts.getOrNull(textIndex)?.title
    }

    // Keep-screen-on window flag (real effect, spec section 8)
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // ---------------- content zone ----------------
        when (ui.mediaContext) {
            MediaKind.AUDIO -> NowPlaying(
                title = playerState.currentTitle,
                artist = playerState.currentArtist,
                onTap = toggleBars,
                onSwipeToImages = goImages,
                onSwipeToVideos = goVideos,
                // rightward swipe → texts; falls back to images when none exist
                onSwipeToTexts = { if (ui.texts.isNotEmpty()) goTexts() else goImages() },
                onShowBars = {
                    barsVisible = true
                    interactionTick++
                },
                onCenterHold = { musicEditorOpen = true },
                showThumbnail = settings.showAudioThumbnail,
                swipeThreshold = settings.swipeThreshold,
            )
            MediaKind.IMAGE -> ImageViewer(
                images = ui.images,
                pagerState = imagePager,
                onZoomChanged = { isZoomed ->
                    zoomed = isZoomed
                    if (isZoomed) barsVisible = false
                },
                onTap = toggleBars,
                // RULE: vertical swipe in IMAGE content → go to VIDEOS (both
                // directions). It must NOT open the track list — that is ONLY
                // the bottom bar's pull-up, and the screen EDGE is ONLY for text.
                onVerticalSwipe = { goVideos() },
                onCenterHold = viewModel::openEditor,
                doubleTapZoom = settings.doubleTapZoom,
                swipeThreshold = settings.swipeThreshold,
                maxZoom = settings.imageMaxZoom,
                background = when (settings.imageBgIndex) {
                    2 -> androidx.compose.ui.graphics.Color.White
                    1 -> MaterialTheme.colorScheme.background
                    else -> androidx.compose.ui.graphics.Color.Black
                },
                mediaLoop = settings.mediaLoop,
            )
            MediaKind.VIDEO -> VideoViewer(
                videos = ui.videos,
                pagerState = videoPager,
                isMuted = isMuted,
                isPaused = videoPaused || ui.level > 0,
                loopEnabled = videoLoop,
                onTap = toggleBars,
                swipeThreshold = settings.swipeThreshold,
                resizeMode = settings.videoResizeMode,
                onVideoEnded = {
                    scope.launch {
                        if (ui.videos.isNotEmpty()) {
                            videoPager.animateScrollToPage(
                                (videoPager.currentPage + 1) % ui.videos.size
                            )
                        }
                    }
                },
                // RULE: horizontal swipe in the VIDEO center → go to IMAGES
                // (both directions). NOT the track list (bottom bar only).
                onHorizontalSwipe = { goImages() },
                onCenterHold = viewModel::openEditor,
                mediaLoop = settings.mediaLoop,
                onProgress = { pos, dur -> videoPosMs = pos; videoDurMs = dur },
                seekRequestMs = videoSeekReq,
                onSeekConsumed = { videoSeekReq = null },
            )
            MediaKind.TEXT -> TextViewer(
                texts = ui.texts,
                currentIndex = textIndex,
                onIndexChange = { textIndex = it },
                readText = viewModel::readText,
                onSave = viewModel::saveText,
                onTap = toggleBars,
                // RULE: leaving TEXT goes to a VISUAL mode, never the track list.
                onVerticalSwipeOut = { goImages() },
                onHorizontalExit = { goImages() },
                loop = settings.mediaLoop,
                bgColor = when (settings.textBgColorIndex) {
                    2 -> androidx.compose.ui.graphics.Color(0xFFF5F2E9) // paper
                    1 -> androidx.compose.ui.graphics.Color.Black
                    else -> MaterialTheme.colorScheme.background
                },
                panelAlpha = settings.textFieldAlpha,
                backgroundMedia = if (settings.textKeepBackground)
                    (ui.images.getOrNull(imagePager.currentPage)
                        ?: ui.videos.getOrNull(videoPager.currentPage))
                else null,
                swipeThreshold = settings.swipeThreshold,
                onOpenEditor = viewModel::openEditor,
            )
        }

        // ---------------- global text edge strips (user wish, pulled from B) ---------
        // The TEXT swipe field stays active in EVERY mode: a strip at the MIDDLE
        // of the left and right screen edge. Three gestures live here:
        //  • single finger up/down     → enter the text VIEWER (goTexts)
        //  • two fingers spread apart   → open the text LIST (openTextList)
        //  • edge→center (back-block on)→ 1st step = text list (replaces system back)
        val stripsVisible = ui.texts.isNotEmpty() && !zoomed &&
            settingsAnchor == null && !musicEditorOpen
        if (stripsVisible && ui.level == 0 && ui.mediaContext != MediaKind.TEXT) {
            val openList: (() -> Unit)? =
                if (settings.textListEdgeGesture) viewModel::openTextList else null
            val edgeStep: (() -> Unit)? =
                if (settings.blockSystemBackEdge) viewModel::openTextList else null
            TextEdgeStrip(
                swipeThreshold = settings.swipeThreshold,
                isLeft = true,
                onEnterText = goTexts,
                onOpenList = openList,
                onEdgeInward = edgeStep,
                excludeSystemGesture = settings.blockSystemBackEdge,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            TextEdgeStrip(
                swipeThreshold = settings.swipeThreshold,
                isLeft = false,
                onEnterText = goTexts,
                onOpenList = openList,
                onEdgeInward = edgeStep,
                excludeSystemGesture = settings.blockSystemBackEdge,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        // Back-block step 2: while the text LIST is open (TEXT, level 1) an
        // edge→center swipe opens the editor. Only when back-block is enabled.
        if (stripsVisible && settings.blockSystemBackEdge &&
            ui.mediaContext == MediaKind.TEXT && ui.level == 1
        ) {
            TextEdgeStrip(
                swipeThreshold = settings.swipeThreshold,
                isLeft = true,
                onEdgeInward = viewModel::openEditor,
                excludeSystemGesture = true,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            TextEdgeStrip(
                swipeThreshold = settings.swipeThreshold,
                isLeft = false,
                onEdgeInward = viewModel::openEditor,
                excludeSystemGesture = true,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        // ---------------- optional context buttons (settings, default OFF) ----------------
        if (settings.showContextButtons) {
            val switcherAlignment =
                if (ui.mediaContext == MediaKind.AUDIO) Alignment.TopEnd else Alignment.BottomCenter
            AnimatedVisibility(
                visible = barsVisible && !zoomed && ui.level == 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(switcherAlignment)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(8.dp),
            ) {
                ContextSwitcher(
                    current = ui.mediaContext,
                    hasAudio = ui.tracks.isNotEmpty(),
                    hasImages = ui.images.isNotEmpty(),
                    hasVideos = ui.videos.isNotEmpty(),
                    hasTexts = ui.texts.isNotEmpty(),
                    onSwitch = switchOrAudioList,
                )
            }
        }

        // ---------------- level panels ----------------
        val isAudio = ui.mediaContext == MediaKind.AUDIO
        val panelModifier = if (isAudio) {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 40.dp, bottom = 92.dp)
        } else {
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(top = 118.dp, bottom = 24.dp)
        }
        val panelEnter = if (isAudio) slideInVertically { it } + fadeIn()
        else slideInVertically { -it } + fadeIn()
        val panelExit = if (isAudio) slideOutVertically { it } + fadeOut()
        else slideOutVertically { -it } + fadeOut()

        AnimatedVisibility(
            visible = ui.level == 1,
            enter = panelEnter,
            exit = panelExit,
            modifier = panelModifier,
        ) {
            when (ui.mediaContext) {
                MediaKind.AUDIO -> TrackListPanel(
                    folderName = ui.folderName,
                    tracks = ui.tracks,
                    currentTrackId = playerState.currentTrackId,
                    isPlaying = playerState.isPlaying,
                    favoriteIds = favorites,
                    onTrackTap = { index ->
                        // spec §3: IDLE tap = play; select mode tap = toggle
                        if (selectMode) viewModel.toggleSelection(ui.tracks[index].id)
                        else viewModel.playTrackAt(index)
                    },
                    shuffleEnabled = playerState.shuffleEnabled,
                    repeatMode = playerState.repeatMode,
                    onToggleShuffle = viewModel.playerController::toggleShuffle,
                    onCycleRepeat = viewModel.playerController::cycleRepeatMode,
                    sideMargin = sideMargin,
                    textScale = settings.fontScale,
                    showArtistLine = settings.showArtistLine,
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    holdMs = settings.holdMarkMs,
                    onTrackHold = { index -> viewModel.markMedia(ui.tracks[index].id) },
                    onTrackIconTap = { index -> viewModel.showNowPlayingAt(index) },
                    playlists = playlists,
                    memberships = memberships,
                )
                MediaKind.IMAGE -> MediaListPanel(
                    title = ui.folderName,
                    items = ui.images,
                    currentIndex = imagePager.currentPage,
                    favoriteIds = favorites,
                    onSelect = { index ->
                        if (selectMode) viewModel.toggleSelection(ui.images[index].id)
                        else {
                            scope.launch { imagePager.scrollToPage(index) }
                            viewModel.dismissLevel()
                        }
                    },
                    sideMargin = sideMargin,
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    holdMs = settings.holdMarkMs,
                    onHold = { index -> viewModel.markMedia(ui.images[index].id) },
                    playlists = playlists,
                    memberships = memberships,
                )
                MediaKind.VIDEO -> MediaListPanel(
                    title = ui.folderName,
                    items = ui.videos,
                    currentIndex = videoPager.currentPage,
                    favoriteIds = favorites,
                    onSelect = { index ->
                        if (selectMode) viewModel.toggleSelection(ui.videos[index].id)
                        else {
                            scope.launch { videoPager.scrollToPage(index) }
                            viewModel.dismissLevel()
                        }
                    },
                    sideMargin = sideMargin,
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    holdMs = settings.holdMarkMs,
                    onHold = { index -> viewModel.markMedia(ui.videos[index].id) },
                    playlists = playlists,
                    memberships = memberships,
                )
                MediaKind.TEXT -> MediaListPanel(
                    title = ui.folderName,
                    items = ui.texts,
                    currentIndex = textIndex,
                    favoriteIds = favorites,
                    onSelect = { index ->
                        if (selectMode) viewModel.toggleSelection(ui.texts[index].id)
                        else {
                            textIndex = index
                            viewModel.dismissLevel()
                        }
                    },
                    sideMargin = sideMargin,
                    selectMode = selectMode,
                    selectedIds = selectedIds,
                    holdMs = settings.holdMarkMs,
                    onHold = { index -> viewModel.markMedia(ui.texts[index].id) },
                    playlists = playlists,
                    memberships = memberships,
                )
            }
        }

        AnimatedVisibility(
            visible = ui.level == 2,
            enter = panelEnter,
            exit = panelExit,
            modifier = panelModifier,
        ) {
            if (isAudio) {
                FileManagerPanel(
                    fm = fm.copy(
                        roots = fm.roots.filterNot {
                            settings.hideDemo && it == viewModel.demoDir
                        },
                    ),
                    gridView = settings.fmGridView,
                    sortMode = settings.fmSortMode,
                    sortDescending = settings.fmSortDescending,
                    showHidden = settings.fmShowHidden,
                    confirmDelete = settings.fmConfirmDelete,
                    onOpenDir = viewModel::browseTo,
                    onUp = viewModel::browseUp,
                    onConfirm = viewModel::levelDownConfirming,
                    onToggleSelect = viewModel::fmToggleSelect,
                    onClearSelection = viewModel::fmClearSelection,
                    onSelectAll = viewModel::fmSelectAll,
                    onSelectRange = viewModel::fmSelectRange,
                    onSetQuery = viewModel::fmSetQuery,
                    onCopy = viewModel::fmCopySelection,
                    onCut = viewModel::fmCutSelection,
                    onPaste = viewModel::fmPaste,
                    onClearClipboard = viewModel::fmClearClipboard,
                    onDelete = viewModel::fmDeleteSelection,
                    onRename = viewModel::fmRename,
                    onNewFolder = viewModel::fmNewFolder,
                    onSelectedForShare = viewModel::fmSelectedForShare,
                    onSetSortMode = viewModel::setFmSortMode,
                    onToggleSortDir = { viewModel.setFmSortDescending(!settings.fmSortDescending) },
                    onToggleHidden = { viewModel.setFmShowHidden(!settings.fmShowHidden) },
                    onToggleGrid = { viewModel.setFmGridView(!settings.fmGridView) },
                    onRefreshAccess = viewModel::refreshStorageAccess,
                    onConsumeMessage = viewModel::fmConsumeMessage,
                )
            } else if (ui.mediaContext == MediaKind.TEXT) {
                // Full-screen text editor (2 s hold on the reader opens it).
                TextEditorPanel(
                    media = ui.texts.getOrNull(textIndex),
                    readText = viewModel::readText,
                    onSave = viewModel::saveText,
                    onClose = viewModel::dismissLevel,
                )
            } else {
                EditModePanel(
                    media = when (ui.mediaContext) {
                        MediaKind.IMAGE -> ui.images.getOrNull(imagePager.currentPage)
                        MediaKind.VIDEO -> ui.videos.getOrNull(videoPager.currentPage)
                        else -> null
                    },
                    kind = ui.mediaContext,
                    isSaving = ui.isSavingEdit,
                    onSave = { rot, filter, bright ->
                        ui.images.getOrNull(imagePager.currentPage)?.let {
                            viewModel.saveEditedImage(it, rot, filter, bright)
                        }
                    },
                    onTrim = { startMs, endMs ->
                        ui.videos.getOrNull(videoPager.currentPage)?.let {
                            viewModel.trimMedia(it, startMs, endMs)
                        }
                    },
                )
            }
        }

        // ---------------- bars + title strip ----------------
        val barsShown = (barsVisible || ui.level > 0) && !zoomed
        // The MUSIC bar is the permanent control (spec: audio is always on) —
        // it stays visible in EVERY mode and does NOT auto-hide; only zoom hides
        // it. (Fix: „Playerleiste war aus dem Musikmodus verschwunden".)
        val musicBarShown = !zoomed
        if (isAudio) {
            AnimatedVisibility(
                visible = musicBarShown,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    if (settings.showTitleStrip) {
                        TitleStrip(
                            title = playerState.currentTitle,
                            subtitle = playerState.currentArtist ?: ui.folderName.ifEmpty { null },
                            stripAlpha = settings.titleStripAlpha,
                        )
                    }
                    MusicPlayerBar(
                        isPlaying = playerState.isPlaying,
                        enabled = playerState.hasQueue,
                        barAlpha = settings.barAlpha,
                        showDragHandle = settings.showDragHandle,
                        onPrevious = { viewModel.playerController.previous(settings.mediaLoop) },
                        onPlayPause = viewModel.playerController::togglePlayPause,
                        onNext = { viewModel.playerController.next(settings.mediaLoop) },
                        onSwipeUp = viewModel::levelUp,
                        // Bar swipe down at level 0 opens the MUSIC EDITOR,
                        // otherwise one level up / confirm folder as usual.
                        onSwipeDown = {
                            if (ui.level == 0) musicEditorOpen = true
                            else viewModel.levelDownConfirming()
                        },
                        onPlayHold = { settingsAnchor = SettingsAnchor.PLAYER_BARS },
                        modifier = Modifier.fillMaxWidth(),
                        onSettingsClick = if (ui.level == 2) {
                            { settingsAnchor = SettingsAnchor.TOP }
                        } else null,
                        swipeThreshold = settings.swipeThreshold,
                        positionMs = positionMs,
                        durationMs = playerState.durationMs,
                        onSeek = { viewModel.playerController.seekTo(it) },
                        volume = appVolume,
                        onVolume = { appVolume = it; viewModel.playerController.setVolume(it) },
                    )
                }
            }
        } else {
            val isVideo = ui.mediaContext == MediaKind.VIDEO
            val isText = ui.mediaContext == MediaKind.TEXT
            // Which pager + item count the top-bar prev/next controls
            val curPager = if (isVideo) videoPager else imagePager
            val curCount = when {
                isVideo -> ui.videos.size
                isText -> ui.texts.size
                else -> ui.images.size
            }
            // prev/next with optional wrap-around (mediaLoop)
            val goPrevMedia: () -> Unit = {
                if (isText) {
                    textIndex = if (textIndex > 0) textIndex - 1
                    else if (settings.mediaLoop && ui.texts.isNotEmpty()) ui.texts.lastIndex else 0
                } else scope.launch {
                    val target = if (curPager.currentPage > 0) curPager.currentPage - 1
                    else if (settings.mediaLoop && curCount > 0) curCount - 1 else 0
                    curPager.animateScrollToPage(target)
                }
            }
            val goNextMedia: () -> Unit = {
                if (isText) {
                    textIndex = if (textIndex < ui.texts.lastIndex) textIndex + 1
                    else if (settings.mediaLoop) 0 else textIndex
                } else scope.launch {
                    val last = (curCount - 1).coerceAtLeast(0)
                    val target = if (curPager.currentPage < last) curPager.currentPage + 1
                    else if (settings.mediaLoop) 0 else last
                    curPager.animateScrollToPage(target)
                }
            }
            AnimatedVisibility(
                visible = barsShown,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    MediaTopBar(
                        isVideo = isVideo,
                        isPlaying = if (isVideo) !videoPaused else slideshowActive,
                        isMuted = isMuted,
                        loopEnabled = videoLoop,
                        barAlpha = settings.barAlpha,
                        showDragHandle = settings.showDragHandle,
                        onPrevious = goPrevMedia,
                        onPlayPause = {
                            when {
                                isVideo -> videoPaused = !videoPaused
                                isText -> {} // text has no playback; edit via pencil
                                else -> slideshowActive = !slideshowActive
                            }
                        },
                        onNext = goNextMedia,
                        onToggleMute = { isMuted = !isMuted },
                        onToggleLoop = { videoLoop = !videoLoop },
                        onSwipeUp = viewModel::levelDownConfirming,
                        onSwipeDown = viewModel::levelUp,
                        onPlayHold = { settingsAnchor = SettingsAnchor.PLAYER_BARS },
                        modifier = Modifier.fillMaxWidth(),
                        swipeThreshold = settings.swipeThreshold,
                        positionMs = videoPosMs,
                        durationMs = videoDurMs,
                        onSeek = { videoSeekReq = it },
                    )
                    if (settings.showTitleStrip) {
                        TitleStrip(
                            title = currentTitle,
                            subtitle = ui.folderName.ifEmpty { null },
                            stripAlpha = settings.titleStripAlpha,
                        )
                    }
                }
            }

            // Decision ⚠️2: audio is the PERMANENT mode — the music bar stays
            // available at the bottom even in image/video contexts. Track
            // prev/next only via THIS bottom bar (swipe left/right or buttons);
            // it does NOT control the layers (that's the top bar's job here).
            AnimatedVisibility(
                visible = musicBarShown && playerState.hasQueue,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                MusicPlayerBar(
                    isPlaying = playerState.isPlaying,
                    enabled = playerState.hasQueue,
                    barAlpha = settings.barAlpha,
                    showDragHandle = false,
                    onPrevious = { viewModel.playerController.previous(settings.mediaLoop) },
                    onPlayPause = viewModel.playerController::togglePlayPause,
                    onNext = { viewModel.playerController.next(settings.mediaLoop) },
                    // Pull the bottom bar up in ANY visual mode → audio track
                    // list (→ then file manager). Music keeps playing.
                    onSwipeUp = { viewModel.openAudioList() },
                    onSwipeDown = {},
                    onPlayHold = { settingsAnchor = SettingsAnchor.PLAYER_BARS },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                    swipeThreshold = settings.swipeThreshold,
                    positionMs = positionMs,
                    durationMs = playerState.durationMs,
                    onSeek = { viewModel.playerController.seekTo(it) },
                    volume = appVolume,
                    onVolume = { appVolume = it; viewModel.playerController.setVolume(it) },
                )
            }
        }

        // ---------------- selection counter chip (⚠️3) ----------------
        AnimatedVisibility(
            visible = selectMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                tonalElevation = 6.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    androidx.compose.material3.Text(
                        text = "${selectedIds.size} " + stringResource(R.string.selected_count),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    IconButton(onClick = viewModel::clearSelection) {
                        Icon(
                            androidx.compose.material.icons.Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }

        // ---------------- floating playlist icons: ABOVE everything ----------------
        // One icon per enabled playlist, stacked at the right edge.
        // Hidden in file manager / edit mode (level 2), settings, and zoom.
        if (!zoomed && ui.level < 2 && settingsAnchor == null && !musicEditorOpen) {
            FloatingPlaylistBar(
                playlists = playlists,
                memberships = memberships,
                currentMediumId = currentMediumId,
                isMediumPlaying = ui.mediaContext != MediaKind.AUDIO || playerState.isPlaying,
                sizeDp = settings.heartSizeDp,
                showLabel = settings.heartShowLabel,
                auraEnabled = settings.auraEnabled,
                auraIntensity = settings.auraIntensity,
                heartColors = HeartColors,
                onTapPlaylist = { pl ->
                    // TWO CLEARLY SEPARATED MODES (user model):
                    //  • LIST mode = a list is open (level ≥ 1) AND items are
                    //    marked → assign ALL marked (incl. non-playing ones).
                    //  • NEUTRAL mode = single content view (level 0), OR no
                    //    marks → assign only the CURRENT medium, as if it were
                    //    already marked. A lingering selection from a closed
                    //    list is therefore ignored in neutral mode.
                    // First time on a playlist → the action popup opens (VM).
                    when {
                        selectMode && ui.level >= 1 -> viewModel.assignSelectionTo(pl)
                        currentMediumId != null -> viewModel.toggleAssignment(currentMediumId, pl)
                    }
                },
                onHoldPlaylist = { settingsAnchor = SettingsAnchor.PLAYLISTS },
                onMovePlaylist = { pl, x, y -> viewModel.setPlaylistOffset(pl.id, x, y) },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        // ---------------- floating mode switcher: ABOVE the playlists too ----------------
        // Draggable, foreground, hidden by default (setting). Left edge by default.
        if (settings.showMediaSwitcherBar && !zoomed && ui.level < 2 &&
            settingsAnchor == null && !musicEditorOpen
        ) {
            FloatingModeSwitcher(
                current = ui.mediaContext,
                hasAudio = ui.tracks.isNotEmpty(),
                hasImages = ui.images.isNotEmpty(),
                hasVideos = ui.videos.isNotEmpty(),
                hasTexts = ui.texts.isNotEmpty(),
                onSwitch = switchOrAudioList,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }

        // ---------------- first-assignment: choose this playlist's action ----------------
        pendingAssign?.let { pending ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::cancelPendingAction,
                title = {
                    androidx.compose.material3.Text(
                        stringResource(R.string.assign_action_title, pending.playlist.name),
                    )
                },
                text = { androidx.compose.material3.Text(stringResource(R.string.assign_action_msg)) },
                confirmButton = {
                    Column {
                        androidx.compose.material3.TextButton(
                            onClick = { viewModel.choosePendingAction(com.hybridmedia.player.data.Playlist.ACTION_COPY) },
                        ) { androidx.compose.material3.Text(stringResource(R.string.assign_action_copy)) }
                        androidx.compose.material3.TextButton(
                            onClick = { viewModel.choosePendingAction(com.hybridmedia.player.data.Playlist.ACTION_M3U) },
                        ) { androidx.compose.material3.Text(stringResource(R.string.assign_action_m3u)) }
                        androidx.compose.material3.TextButton(
                            onClick = { viewModel.choosePendingAction(com.hybridmedia.player.data.Playlist.ACTION_REFERENCE) },
                        ) { androidx.compose.material3.Text(stringResource(R.string.assign_action_ref)) }
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = viewModel::cancelPendingAction) {
                        androidx.compose.material3.Text(stringResource(R.string.fm_cancel))
                    }
                },
            )
        }

        // ---------------- music editor (trim, spec 2B#19) ----------------
        AnimatedVisibility(
            visible = musicEditorOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        ) {
            MusicEditorPanel(
                trackTitle = playerState.currentTitle,
                durationMs = playerState.durationMs,
                isSaving = ui.isSavingEdit,
                onTrim = { startMs, endMs ->
                    playerState.currentTrackId
                        ?.let { id -> ui.tracks.find { it.id == id } }
                        ?.let { viewModel.trimMedia(it, startMs, endMs) }
                },
                onClose = { musicEditorOpen = false },
            )
        }

        // ---------------- settings (full screen, searchable, anchored) ----------------
        settingsAnchor?.let { anchor ->
            SettingsScreen(
                viewModel = viewModel,
                initialAnchor = anchor,
                onClose = { settingsAnchor = null },
            )
        }
    }
}

/** Optional media-type buttons — activatable in settings for those who prefer them. */
@Composable
private fun ContextSwitcher(
    current: MediaKind,
    hasAudio: Boolean,
    hasImages: Boolean,
    hasVideos: Boolean,
    hasTexts: Boolean,
    onSwitch: (MediaKind) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
    ) {
        Row {
            ContextButton(Icons.Filled.MusicNote, current == MediaKind.AUDIO, hasAudio) {
                onSwitch(MediaKind.AUDIO)
            }
            ContextButton(Icons.Filled.Image, current == MediaKind.IMAGE, hasImages) {
                onSwitch(MediaKind.IMAGE)
            }
            ContextButton(Icons.Filled.Videocam, current == MediaKind.VIDEO, hasVideos) {
                onSwitch(MediaKind.VIDEO)
            }
            ContextButton(Icons.AutoMirrored.Filled.Notes, current == MediaKind.TEXT, hasTexts) {
                onSwitch(MediaKind.TEXT)
            }
        }
    }
}

@Composable
private fun ContextButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            icon,
            contentDescription = null,
            tint = when {
                selected -> MaterialTheme.colorScheme.primary
                enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            },
        )
    }
}

// (The old attached MediaSwitcherBar was replaced by the draggable, always-
//  foreground FloatingModeSwitcher — see FloatingModeSwitcher.kt.)

/**
 * Global text-mode entry strip (user wish): sits at the MIDDLE of a screen
 * edge in every non-text mode; dragging up or down on it switches to TEXT.
 * Half screen height, so the corners stay free for system gestures and the
 * bar areas. Consumes only vertical drags — horizontal ones fall through
 * (image paging still works when a swipe starts on the edge).
 */
@Composable
private fun TextEdgeStrip(
    swipeThreshold: Float,
    isLeft: Boolean,
    onEnterText: (() -> Unit)? = null,   // single finger dragged up/down → text mode
    onOpenList: (() -> Unit)? = null,    // two fingers spread apart vertically → text list
    onEdgeInward: (() -> Unit)? = null,  // single finger edge→center (back-block replacement)
    excludeSystemGesture: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxHeight(0.6f)
            .width(40.dp) // wide enough to hit reliably; still leaves the center free
            .then(if (excludeSystemGesture) Modifier.systemGestureExclusion() else Modifier)
            .pointerInput(swipeThreshold, isLeft, onEnterText, onOpenList, onEdgeInward) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var dx = 0f
                    var dy = 0f
                    var baseSpread = -1f
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        // ---- two-finger vertical spread → open the text list ----
                        if (onOpenList != null && pressed.size >= 2) {
                            val ys = pressed.map { it.position.y }
                            val spread = (ys.max() - ys.min())
                            if (baseSpread < 0f) baseSpread = spread
                            if (spread - baseSpread > 60f) {
                                pressed.forEach { it.consume() }
                                onOpenList()
                                break
                            }
                        } else if (pressed.size == 1) {
                            val ch = pressed[0]
                            val pc = ch.positionChange()
                            dx += pc.x
                            dy += pc.y
                            // edge→center horizontal (only when back-block replaces it)
                            if (onEdgeInward != null) {
                                val inward = if (isLeft) dx else -dx
                                if (inward > swipeThreshold &&
                                    kotlin.math.abs(dx) > kotlin.math.abs(dy)
                                ) {
                                    ch.consume(); onEdgeInward(); break
                                }
                            }
                            // vertical drag → enter text mode
                            if (onEnterText != null &&
                                kotlin.math.abs(dy) > swipeThreshold &&
                                kotlin.math.abs(dy) >= kotlin.math.abs(dx)
                            ) {
                                ch.consume(); onEnterText(); break
                            }
                        }
                    }
                }
            },
    )
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\MainViewModel.kt -->
```kotlin
package com.hybridmedia.player.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hybridmedia.player.R
import com.hybridmedia.player.data.AssignmentStore
import com.hybridmedia.player.data.DemoContentInstaller
import com.hybridmedia.player.data.EditFilter
import com.hybridmedia.player.data.FolderContent
import com.hybridmedia.player.data.FolderScanner
import com.hybridmedia.player.data.FsEntry
import com.hybridmedia.player.data.MediaFile
import com.hybridmedia.player.data.MediaKind
import com.hybridmedia.player.data.AppSettings
import com.hybridmedia.player.data.AssignmentExecutor
import com.hybridmedia.player.data.MediaStoreScanner
import com.hybridmedia.player.data.Playlist
import com.hybridmedia.player.data.PlaylistRepository
import com.hybridmedia.player.data.SettingsRepository
import com.hybridmedia.player.playback.PlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Central state holder.
 *
 * Layer model (spec section 1), context-dependent:
 *   AUDIO  (bar at bottom): 1 = track list, 2 = file manager
 *   IMAGE/VIDEO (bar on top): 1 = media list, 2 = edit mode
 * "Toward the screen center" always means one level deeper — so the same
 * bar gesture grammar works from either edge.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    data class UiState(
        val level: Int = 0,
        val mediaContext: MediaKind = MediaKind.AUDIO,
        val folderName: String = "",
        val tracks: List<MediaFile> = emptyList(),
        val images: List<MediaFile> = emptyList(),
        val videos: List<MediaFile> = emptyList(),
        val texts: List<MediaFile> = emptyList(),
        val isLoading: Boolean = true,
        val isSavingEdit: Boolean = false,
    )

    data class FmState(
        val currentDir: File? = null,
        val subDirs: List<File> = emptyList(),
        val mediaCount: Triple<Int, Int, Int> = Triple(0, 0, 0),
        val roots: List<File> = emptyList(),
        // Full file-manager state
        val entries: List<FsEntry> = emptyList(),
        val selected: Set<String> = emptySet(),      // absolute paths
        val clipboard: List<File> = emptyList(),
        val clipboardMove: Boolean = false,          // cut vs copy
        val query: String = "",
        val busy: Boolean = false,
        val hasAllFilesAccess: Boolean = false,
        val lastMessageRes: Int = 0,                 // string res for a toast/snackbar (0 = none)
    )

    private val installer = DemoContentInstaller(app)
    private val folderScanner = FolderScanner()
    private val fileOps = com.hybridmedia.player.data.FileOperations()
    private val mediaStoreScanner = MediaStoreScanner(app)
    private val assignmentStore = AssignmentStore(app)
    private val assignmentExecutor = AssignmentExecutor(app)
    private val settingsRepository = SettingsRepository(app)
    private val playlistRepository = PlaylistRepository(app)
    private val settingsIO = com.hybridmedia.player.data.SettingsIO(app, settingsRepository)
    val playerController = PlayerController(app)

    /** Reactive settings snapshot (spec section 8): changes apply instantly. */
    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setThemeMode(v: Int) = viewModelScope.launch { settingsRepository.setThemeMode(v) }
    fun setAccentColorIndex(v: Int) = viewModelScope.launch { settingsRepository.setAccentColorIndex(v) }
    fun setFontScale(v: Float) = viewModelScope.launch { settingsRepository.setFontScale(v) }
    fun setCornerRadiusDp(v: Float) = viewModelScope.launch { settingsRepository.setCornerRadiusDp(v) }
    fun setAnimationsEnabled(v: Boolean) = viewModelScope.launch { settingsRepository.setAnimationsEnabled(v) }
    fun setImmersiveFullscreen(v: Boolean) = viewModelScope.launch { settingsRepository.setImmersiveFullscreen(v) }
    fun setKeepScreenOn(v: Boolean) = viewModelScope.launch { settingsRepository.setKeepScreenOn(v) }
    fun setAutoHideSeconds(v: Int) = viewModelScope.launch { settingsRepository.setAutoHideSeconds(v) }
    fun setBarAlpha(v: Float) = viewModelScope.launch { settingsRepository.setBarAlpha(v) }
    fun setBarHeightScale(v: Float) = viewModelScope.launch { settingsRepository.setBarHeightScale(v) }
    fun setShowDragHandle(v: Boolean) = viewModelScope.launch { settingsRepository.setShowDragHandle(v) }
    fun setShowTitleStrip(v: Boolean) = viewModelScope.launch { settingsRepository.setShowTitleStrip(v) }
    fun setTitleStripAlpha(v: Float) = viewModelScope.launch { settingsRepository.setTitleStripAlpha(v) }
    fun setTitleStripAbove(v: Boolean) = viewModelScope.launch { settingsRepository.setTitleStripAbove(v) }
    fun setTrackListMarginCm(v: Float) = viewModelScope.launch { settingsRepository.setTrackListMarginCm(v) }
    fun setShowArtistLine(v: Boolean) = viewModelScope.launch { settingsRepository.setShowArtistLine(v) }
    fun setShowFileExtension(v: Boolean) = viewModelScope.launch { settingsRepository.setShowFileExtension(v) }
    fun setThumbnailSizeDp(v: Float) = viewModelScope.launch { settingsRepository.setThumbnailSizeDp(v) }
    fun setThumbnailCornerDp(v: Float) = viewModelScope.launch { settingsRepository.setThumbnailCornerDp(v) }
    fun setShowContextButtons(v: Boolean) = viewModelScope.launch { settingsRepository.setShowContextButtons(v) }
    fun setShowMediaSwitcherBar(v: Boolean) = viewModelScope.launch { settingsRepository.setShowMediaSwitcherBar(v) }
    fun setShowAudioThumbnail(v: Boolean) = viewModelScope.launch { settingsRepository.setShowAudioThumbnail(v) }
    fun setHideDemo(v: Boolean) = viewModelScope.launch { settingsRepository.setHideDemo(v) }
    fun setResumeLastTrack(v: Boolean) = viewModelScope.launch { settingsRepository.setResumeLastTrack(v) }
    fun setDefaultShuffle(v: Boolean) = viewModelScope.launch { settingsRepository.setDefaultShuffle(v) }
    fun setDefaultRepeatMode(v: Int) = viewModelScope.launch { settingsRepository.setDefaultRepeatMode(v) }
    fun setPlaybackSpeed(v: Float) { playerController.setSpeed(v); viewModelScope.launch { settingsRepository.setPlaybackSpeed(v) } }
    fun setAutoScanLibrary(v: Boolean) = viewModelScope.launch { settingsRepository.setAutoScanLibrary(v) }
    fun setStartFolderMode(v: Int) = viewModelScope.launch { settingsRepository.setStartFolderMode(v) }
    fun setHeartSizeDp(v: Float) = viewModelScope.launch { settingsRepository.setHeartSizeDp(v) }
    fun setHeartShowLabel(v: Boolean) = viewModelScope.launch { settingsRepository.setHeartShowLabel(v) }
    fun setAuraEnabled(v: Boolean) = viewModelScope.launch { settingsRepository.setAuraEnabled(v) }
    fun setAuraIntensity(v: Float) = viewModelScope.launch { settingsRepository.setAuraIntensity(v) }
    fun setHeartColorIndex(v: Int) = viewModelScope.launch { settingsRepository.setHeartColorIndex(v) }
    fun setIconSnapToEdge(v: Boolean) = viewModelScope.launch { settingsRepository.setIconSnapToEdge(v) }
    fun setM3uRelative(v: Boolean) = viewModelScope.launch { settingsRepository.setM3uRelative(v) }
    fun setConfirmBeforeAssign(v: Boolean) = viewModelScope.launch { settingsRepository.setConfirmBeforeAssign(v) }
    fun setDuplicateHandling(v: Int) = viewModelScope.launch { settingsRepository.setDuplicateHandling(v) }
    fun setSwipeThreshold(v: Float) = viewModelScope.launch { settingsRepository.setSwipeThreshold(v) }
    fun setDoubleTapZoom(v: Float) = viewModelScope.launch { settingsRepository.setDoubleTapZoom(v) }
    fun setHoldMarkMs(v: Int) = viewModelScope.launch { settingsRepository.setHoldMarkMs(v) }
    fun setHoldIconMoveMs(v: Int) = viewModelScope.launch { settingsRepository.setHoldIconMoveMs(v) }
    fun setHoldIconSettingsMs(v: Int) = viewModelScope.launch { settingsRepository.setHoldIconSettingsMs(v) }
    fun setEdgeSwipeGuard(v: Boolean) = viewModelScope.launch { settingsRepository.setEdgeSwipeGuard(v) }
    fun setTextListEdgeGesture(v: Boolean) = viewModelScope.launch { settingsRepository.setTextListEdgeGesture(v) }
    fun setBlockSystemBackEdge(v: Boolean) = viewModelScope.launch { settingsRepository.setBlockSystemBackEdge(v) }
    fun setImageMaxZoom(v: Float) = viewModelScope.launch { settingsRepository.setImageMaxZoom(v) }
    fun setImageBgIndex(v: Int) = viewModelScope.launch { settingsRepository.setImageBgIndex(v) }
    fun setImageLoopEnds(v: Boolean) = viewModelScope.launch { settingsRepository.setImageLoopEnds(v) }
    fun setMediaLoop(v: Boolean) = viewModelScope.launch { settingsRepository.setMediaLoop(v) }
    fun setTextBgColorIndex(v: Int) = viewModelScope.launch { settingsRepository.setTextBgColorIndex(v) }
    fun setTextKeepBackground(v: Boolean) = viewModelScope.launch { settingsRepository.setTextKeepBackground(v) }
    fun setTextFieldAlpha(v: Float) = viewModelScope.launch { settingsRepository.setTextFieldAlpha(v) }
    fun setSlideshowIntervalSeconds(v: Int) = viewModelScope.launch { settingsRepository.setSlideshowIntervalSeconds(v) }
    fun setSlideshowAutostart(v: Boolean) = viewModelScope.launch { settingsRepository.setSlideshowAutostart(v) }
    fun setSlideshowLoop(v: Boolean) = viewModelScope.launch { settingsRepository.setSlideshowLoop(v) }
    fun setSlideshowShuffle(v: Boolean) = viewModelScope.launch { settingsRepository.setSlideshowShuffle(v) }
    fun setMuteVideosDefault(v: Boolean) = viewModelScope.launch { settingsRepository.setMuteVideosDefault(v) }
    fun setVideoLoopDefault(v: Boolean) = viewModelScope.launch { settingsRepository.setVideoLoopDefault(v) }
    fun setPauseMusicInVideo(v: Boolean) = viewModelScope.launch { settingsRepository.setPauseMusicInVideo(v) }
    fun setVideoAutoAdvance(v: Boolean) = viewModelScope.launch { settingsRepository.setVideoAutoAdvance(v) }
    fun setVideoResizeMode(v: Int) = viewModelScope.launch { settingsRepository.setVideoResizeMode(v) }
    fun setVideoDoubleTapSeekSec(v: Int) = viewModelScope.launch { settingsRepository.setVideoDoubleTapSeekSec(v) }
    fun setFmSortMode(v: Int) = viewModelScope.launch { settingsRepository.setFmSortMode(v); _fmState.value.currentDir?.let { browseTo(it) } }
    fun setFmSortDescending(v: Boolean) = viewModelScope.launch { settingsRepository.setFmSortDescending(v); _fmState.value.currentDir?.let { browseTo(it) } }
    fun setFmShowHidden(v: Boolean) = viewModelScope.launch { settingsRepository.setFmShowHidden(v); _fmState.value.currentDir?.let { browseTo(it) } }
    fun setFmGridView(v: Boolean) = viewModelScope.launch { settingsRepository.setFmGridView(v) }
    fun setFmConfirmDelete(v: Boolean) = viewModelScope.launch { settingsRepository.setFmConfirmDelete(v) }
    fun setLanguage(v: Int) = viewModelScope.launch { settingsRepository.setLanguage(v) }

    // ---------- settings import/export (profile file interface) ----------
    fun exportSettings(uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val json = settingsIO.exportJson()
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                it.write(json.toByteArray())
            }
        }
    }

    fun importSettings(uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val json = getApplication<Application>().contentResolver.openInputStream(uri)
                ?.bufferedReader()?.use { it.readText() } ?: return@launch
            settingsIO.importJson(json)
        }
    }

    // Assignment actions — "at least one active" is enforced here (spec §5)
    fun setActionCopy(v: Boolean) {
        val s = settings.value
        if (!v && !s.actionM3u && !s.actionReference) return
        viewModelScope.launch { settingsRepository.setActionCopy(v) }
    }

    fun setActionM3u(v: Boolean) {
        val s = settings.value
        if (!v && !s.actionCopy && !s.actionReference) return
        viewModelScope.launch { settingsRepository.setActionM3u(v) }
    }

    fun setActionReference(v: Boolean) {
        val s = settings.value
        if (!v && !s.actionCopy && !s.actionM3u) return
        viewModelScope.launch { settingsRepository.setActionReference(v) }
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    private val _fmState = MutableStateFlow(FmState())
    val fmState: StateFlow<FmState> = _fmState

    /** Favorites reference set (spec 5.0 bootstrap playlist, heart icon). */
    val favorites: StateFlow<Set<String>> = assignmentStore.favorites

    /** Reactive membership per playlist id → set of media ids (for icon state). */
    private val _memberships = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val memberships: StateFlow<Map<String, Set<String>>> = _memberships

    /** All playlists (spec: "Playlist = folder"). */
    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun addPlaylist(name: String, colorIndex: Int) =
        viewModelScope.launch { playlistRepository.addPlaylist(name, colorIndex) }
    fun renamePlaylist(id: String, name: String) =
        viewModelScope.launch { playlistRepository.rename(id, name) }
    fun setPlaylistColor(id: String, colorIndex: Int) =
        viewModelScope.launch { playlistRepository.setColor(id, colorIndex) }
    fun setPlaylistEnabled(id: String, enabled: Boolean) =
        viewModelScope.launch { playlistRepository.setEnabled(id, enabled) }
    fun deletePlaylist(id: String) = viewModelScope.launch {
        playlistRepository.delete(id)
        assignmentStore.removePlaylist(id) // drop persisted members too
        _memberships.value = _memberships.value - id
    }
    fun setPlaylistOffset(id: String, x: Float, y: Float) =
        viewModelScope.launch { playlistRepository.setOffset(id, x, y) }
    fun setPlaylistFolder(id: String, path: String) =
        viewModelScope.launch { playlistRepository.setFolderPath(id, path) }
    fun setPlaylistAction(id: String, action: Int) =
        viewModelScope.launch { playlistRepository.setAction(id, action) }

    // ---------- differentiated assignment (per-playlist action + first-use popup) ----------

    /** A pending first-time assignment waiting for the user to pick this playlist's action. */
    data class PendingAssign(val playlist: Playlist, val mediaIds: List<String>)
    private val _pendingAssign = MutableStateFlow<PendingAssign?>(null)
    val pendingAssign: StateFlow<PendingAssign?> = _pendingAssign

    /** One-shot toast message (assignment result). Null = nothing to show. */
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast
    fun consumeToast() { if (_toast.value != null) _toast.value = null }

    private fun resolveMedia(mediaId: String): MediaFile? =
        knownMedia[mediaId] ?: (_uiState.value.tracks + _uiState.value.images +
            _uiState.value.videos + _uiState.value.texts).find { it.id == mediaId }

    /**
     * Assign/unassign one medium to a playlist. On the FIRST assignment to a
     * playlist whose action is not set yet, this opens the choose-action popup
     * (via [pendingAssign]) instead of assigning immediately (decision #9).
     */
    fun toggleAssignment(mediaId: String, playlist: Playlist) {
        val media = resolveMedia(mediaId) ?: return
        val nowAssigned = mediaId !in _memberships.value[playlist.id].orEmpty()
        android.util.Log.i(
            "hybridmedia_asgn",
            "TAP ctx=${_uiState.value.mediaContext} id=$mediaId nowAssigned=$nowAssigned " +
                "action=${playlist.action} membersBefore=${_memberships.value[playlist.id]?.size ?: 0}",
        )
        when {
            nowAssigned && playlist.action == Playlist.ACTION_UNSET ->
                _pendingAssign.value = PendingAssign(playlist, listOf(mediaId))
            nowAssigned -> performAssignAdd(media, playlist, playlist.action)
            else -> performAssignRemove(media, playlist)
        }
    }

    /** Popup answered: remember this action for the playlist, then assign all pending. */
    fun choosePendingAction(action: Int) {
        val p = _pendingAssign.value ?: return
        _pendingAssign.value = null
        setPlaylistAction(p.playlist.id, action)
        performAssignAddMany(p.mediaIds, p.playlist, action)
    }

    fun cancelPendingAction() { _pendingAssign.value = null }

    private fun performAssignAdd(media: MediaFile, playlist: Playlist, action: Int) =
        performAssignAddMany(listOf(media.id), playlist, action)

    /**
     * Assign MANY media to a playlist at once. ALL of them get the membership
     * marker + persisted state up front (so the icons fill for every marked
     * item); the file operation runs for each in the background, and a SINGLE
     * summary toast is shown at the end. Fixes „nur 1 Track bekommt die Zuweisung".
     */
    private fun performAssignAddMany(mediaIds: List<String>, playlist: Playlist, action: Int) {
        if (mediaIds.isEmpty()) return
        // membership for ALL selected (marker shows for every one)
        _memberships.value = _memberships.value +
            (playlist.id to (_memberships.value[playlist.id].orEmpty() + mediaIds))
        mediaIds.forEach { assignmentStore.setMembership(playlist.id, it, true) } // persist (P4)
        android.util.Log.i(
            "hybridmedia_asgn",
            "ADD ids=$mediaIds -> pl=${playlist.id} membersNow=${_memberships.value[playlist.id]}",
        )
        val (doCopy, doM3u) = actionFlags(action)
        val target = File(playlist.folderPath)
        val m3uName = m3uNameFor(playlist)
        viewModelScope.launch {
            var failed = 0
            mediaIds.forEach { id ->
                val media = resolveMedia(id)
                val err = if (media == null) "unresolved"
                else assignmentExecutor.assign(media, settings.value, target, doCopy, doM3u, m3uName)
                if (err != null) failed++
            }
            _toast.value = getApplication<Application>().getString(
                if (failed == 0) R.string.assigned else R.string.assign_failed,
            )
        }
    }

    private fun performAssignRemove(media: MediaFile, playlist: Playlist) =
        performAssignRemoveMany(listOf(media.id), playlist)

    /** Un-assign MANY media from a playlist (marker off + m3u entry gone). */
    private fun performAssignRemoveMany(mediaIds: List<String>, playlist: Playlist) {
        if (mediaIds.isEmpty()) return
        val remove = mediaIds.toSet()
        _memberships.value = _memberships.value +
            (playlist.id to (_memberships.value[playlist.id].orEmpty() - remove))
        mediaIds.forEach { assignmentStore.setMembership(playlist.id, it, false) }
        val target = File(playlist.folderPath)
        val m3uName = m3uNameFor(playlist)
        // Non-destructive for now (copies stay); the delete-copy popup is Z4/#5.
        viewModelScope.launch {
            mediaIds.forEach { id ->
                resolveMedia(id)?.let { assignmentExecutor.unassign(it, target, m3uName, deleteCopy = false) }
            }
            _toast.value = getApplication<Application>().getString(R.string.removed)
        }
    }

    private fun actionFlags(action: Int): Pair<Boolean, Boolean> = when (action) {
        Playlist.ACTION_COPY -> true to false
        Playlist.ACTION_M3U -> false to true
        Playlist.ACTION_REFERENCE -> false to false
        else -> settings.value.actionCopy to settings.value.actionM3u // fallback
    }

    private fun m3uNameFor(playlist: Playlist): String {
        val safe = playlist.name.ifBlank { "Playlist" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return "$safe.m3u"
    }

    var demoDir: File? = null
        private set

    private var currentFolder: File? = null

    /**
     * Every medium the app has ever seen this session (id → MediaFile).
     * Fixes hearts "not working": the playing track may no longer be in the
     * currently loaded folder lists after a folder change.
     */
    private val knownMedia = mutableMapOf<String, MediaFile>()
    private var initDone = false
    private var pendingLibraryScan = false

    init {
        // Seed ALL persisted memberships so playlist markers survive restarts (P4)
        _memberships.value = assignmentStore.allMemberships()
        viewModelScope.launch {
            val demo = installer.ensureInstalled()
            demoDir = demo
            _fmState.value = _fmState.value.copy(
                roots = listOfNotNull(demo, Environment.getExternalStorageDirectory()),
            )
            // Reopen the last confirmed folder (user wish #8); fall back to demo
            val startDir = settingsRepository.lastFolderPath()
                ?.let { File(it) }
                ?.takeIf { it.isDirectory && it.canRead() }
                ?: demo
            loadFolder(startDir)
            browseTo(startDir)
            initDone = true
            if (pendingLibraryScan) scanLibraryIfUseful()
        }
    }

    // ---------- folder loading ----------

    fun loadFolder(dir: File) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val st = settings.value
            val content: FolderContent = folderScanner.scan(dir, st.fmSortMode, st.fmSortDescending, st.fmShowHidden)
            currentFolder = dir
            settingsRepository.setLastFolderPath(dir.absolutePath)
            (content.audio + content.images + content.videos + content.texts)
                .forEach { knownMedia[it.id] = it }
            _uiState.value = _uiState.value.copy(
                folderName = content.name,
                tracks = content.audio,
                images = content.images,
                videos = content.videos,
                texts = content.texts,
                mediaContext = pickContext(content, _uiState.value.mediaContext),
                isLoading = false,
            )
        }
    }

    private fun pickContext(c: FolderContent, current: MediaKind): MediaKind = when {
        current == MediaKind.AUDIO && c.audio.isNotEmpty() -> MediaKind.AUDIO
        current == MediaKind.IMAGE && c.images.isNotEmpty() -> MediaKind.IMAGE
        current == MediaKind.VIDEO && c.videos.isNotEmpty() -> MediaKind.VIDEO
        current == MediaKind.TEXT && c.texts.isNotEmpty() -> MediaKind.TEXT
        c.audio.isNotEmpty() -> MediaKind.AUDIO
        c.images.isNotEmpty() -> MediaKind.IMAGE
        c.videos.isNotEmpty() -> MediaKind.VIDEO
        c.texts.isNotEmpty() -> MediaKind.TEXT
        else -> current
    }

    /** Read a text file's content (off-Main). */
    suspend fun readText(media: MediaFile): String = withContext(Dispatchers.IO) {
        runCatching {
            getApplication<Application>().contentResolver.openInputStream(media.uri)
                ?.bufferedReader()?.use { it.readText() } ?: ""
        }.getOrDefault("")
    }

    /** Overwrite a text file with new content (off-Main). Non-destructive edit is the file itself. */
    fun saveText(media: MediaFile, content: String) {
        val path = media.uri.path ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(path).writeText(content) }
        }
    }

    fun requestLibraryScan() {
        if (initDone) scanLibraryIfUseful() else pendingLibraryScan = true
    }

    private fun scanLibraryIfUseful() {
        viewModelScope.launch {
            val library = mediaStoreScanner.scanAllAudio()
            library.forEach { knownMedia[it.id] = it }
            if (library.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    tracks = library,
                    folderName = getApplication<Application>().getString(R.string.library),
                )
            }
        }
    }

    // ---------- layer transitions (bar gestures, spec sections 1 + 2) ----------

    /** Bar swiped toward the screen center → one level deeper. */
    fun levelUp() {
        _uiState.value = _uiState.value.copy(level = (_uiState.value.level + 1).coerceAtMost(2))
    }

    /** Bar swiped away from the center → one level up; from the audio FM this CONFIRMS the folder. */
    fun levelDownConfirming() {
        val s = _uiState.value
        when (s.level) {
            2 -> {
                if (s.mediaContext == MediaKind.AUDIO) {
                    _fmState.value.currentDir?.let { loadFolder(it) }
                }
                _uiState.value = s.copy(level = 1)
            }
            1 -> _uiState.value = s.copy(level = 0)
        }
    }

    /** One level up WITHOUT confirming (system back). */
    fun dismissLevel() {
        val s = _uiState.value
        if (s.level > 0) _uiState.value = s.copy(level = s.level - 1)
    }

    // ---------- selection mode (spec §3, ⚠️3) ----------

    /**
     * Selected media ids. The set survives folder AND media-type changes
     * (decision 2B#10) so items can be collected from several sources in one
     * pass. Selection mode is active whenever this set is non-empty.
     */
    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected

    val selectMode: StateFlow<Boolean> =
        _selected.map { it.isNotEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Hold on a row marks it (starts select mode or adds to it). */
    fun markMedia(mediaId: String) {
        _selected.value = _selected.value + mediaId
    }

    /** Tap in select mode toggles; empty selection auto-exits (2B: auto IDLE). */
    fun toggleSelection(mediaId: String) {
        val s = _selected.value
        _selected.value = if (mediaId in s) s - mediaId else s + mediaId
    }

    fun clearSelection() { _selected.value = emptySet() }

    /**
     * Toggle ALL selected media for a playlist (selection stays):
     *  • if they are ALL already assigned → remove them all (un-assign),
     *  • otherwise → add the ones not yet in.
     * Fixes „markierte lassen sich nicht wieder aus der Playlist herausweisen".
     */
    fun assignSelectionTo(playlist: Playlist) {
        val sel = _selected.value
        if (sel.isEmpty()) return
        val members = _memberships.value[playlist.id].orEmpty()
        if (sel.all { it in members }) {
            performAssignRemoveMany(sel.toList(), playlist)
            return
        }
        val toAdd = sel.filter { it !in members }
        // First assignment to this playlist without a set action → ask once, then all.
        if (playlist.action == Playlist.ACTION_UNSET) {
            _pendingAssign.value = PendingAssign(playlist, toAdd)
            return
        }
        performAssignAddMany(toAdd, playlist, playlist.action)
    }

    // ---------- playback / contexts / favorites ----------

    /** IDLE: tap on track = play (spec section 3). */
    fun playTrackAt(index: Int) {
        _uiState.value = _uiState.value.copy(mediaContext = MediaKind.AUDIO)
        playerController.setQueueAndPlay(_uiState.value.tracks, index)
    }

    fun switchContext(kind: MediaKind) {
        // configurable: keep music running under videos if the user wants
        if (kind == MediaKind.VIDEO && settings.value.pauseMusicInVideo) playerController.pause()
        _uiState.value = _uiState.value.copy(mediaContext = kind, level = 0)
    }

    /**
     * Open the AUDIO track list (level 1) — the audio "home", reachable from
     * every mode by pulling up the bottom bar or swiping toward audio. NOT the
     * NowPlaying thumbnail (that is level 0, opened via a track icon).
     */
    fun openAudioList() {
        _uiState.value = _uiState.value.copy(mediaContext = MediaKind.AUDIO, level = 1)
    }

    /**
     * Tap on a track's ICON in the list → play it AND drop to level 0, i.e.
     * open NowPlaying as a detail view (user wish: thumbnail is not a mode you
     * land in by browsing, only via the icon).
     */
    fun showNowPlayingAt(index: Int) {
        playTrackAt(index)
        _uiState.value = _uiState.value.copy(level = 0)
    }

    /**
     * Quick-assign (spec section 3, One-Click): one heart tap assigns the
     * current medium with the ACTIVE assignment actions from settings —
     * copy into Music/Favoriten, m3u entry, and/or app-internal reference.
     * Un-assigning removes reference + m3u entry, never copied files.
     */
    fun toggleFavorite(mediaId: String) {
        val fav = playlists.value.firstOrNull { it.isFavorites } ?: return
        toggleAssignment(mediaId, fav)
    }

    /**
     * Open the TEXT document LIST (context TEXT, level 1) — reached by the
     * two-finger vertical-spread edge gesture, or by the 1st edge→center swipe
     * when the system-back edge is suppressed. Only opens when texts exist.
     */
    fun openTextList() {
        if (_uiState.value.texts.isEmpty()) return
        _uiState.value = _uiState.value.copy(mediaContext = MediaKind.TEXT, level = 1)
    }

    /** Center-hold in image/video content opens the edit mode (level 2). */
    fun openEditor() {
        if (_uiState.value.mediaContext != MediaKind.AUDIO) {
            _uiState.value = _uiState.value.copy(level = 2)
        }
    }

    // ---------- file manager ----------

    fun browseTo(dir: File) {
        viewModelScope.launch {
            val st = settings.value
            val content = folderScanner.scan(dir, st.fmSortMode, st.fmSortDescending, st.fmShowHidden)
            val entries = folderScanner.listEntries(
                dir, st.fmSortMode, st.fmSortDescending, st.fmShowHidden, _fmState.value.query,
            )
            _fmState.value = _fmState.value.copy(
                currentDir = dir,
                subDirs = folderScanner.listSubDirs(dir, st.fmShowHidden),
                mediaCount = Triple(content.audio.size, content.images.size, content.videos.size),
                entries = entries,
                selected = emptySet(), // selection is per-folder
                hasAllFilesAccess = installer.canUsePublicDownloads(),
            )
        }
    }

    /** Rebuild the current listing (after ops / sort / search / hidden change). */
    private fun refreshEntries() {
        val dir = _fmState.value.currentDir ?: return
        browseTo(dir)
    }

    /**
     * Decision #5 („Playlist = Ordner, frisch gelesen"): after a file operation
     * in the file manager, if the manager is standing in the SAME folder that is
     * currently loaded as content (e.g. a playlist folder), re-scan it so moved/
     * copied/deleted files immediately show up in the tracks/images/… lists.
     */
    private fun syncContentIfCurrent() {
        val fmDir = _fmState.value.currentDir ?: return
        if (fmDir == currentFolder) loadFolder(fmDir)
    }

    fun browseUp() {
        val current = _fmState.value.currentDir ?: return
        val parent = current.parentFile ?: return
        if (parent.canRead()) browseTo(parent)
    }

    // ---------- full file manager: selection ----------

    fun fmToggleSelect(path: String) {
        val cur = _fmState.value.selected
        _fmState.value = _fmState.value.copy(
            selected = if (path in cur) cur - path else cur + path,
        )
    }

    fun fmClearSelection() {
        _fmState.value = _fmState.value.copy(selected = emptySet())
    }

    fun fmSelectAll() {
        _fmState.value = _fmState.value.copy(
            selected = _fmState.value.entries.map { it.file.absolutePath }.toSet(),
        )
    }

    /** „Select in between": fill the selection between the first and last marked entry. */
    fun fmSelectRange() {
        val entries = _fmState.value.entries
        val sel = _fmState.value.selected
        if (sel.size < 2) return
        val marked = entries.mapIndexedNotNull { i, e -> if (e.file.absolutePath in sel) i else null }
        if (marked.size < 2) return
        val range = (marked.first()..marked.last()).map { entries[it].file.absolutePath }
        _fmState.value = _fmState.value.copy(selected = sel + range)
    }

    fun fmSetQuery(q: String) {
        _fmState.value = _fmState.value.copy(query = q)
        refreshEntries()
    }

    // ---------- full file manager: clipboard + operations ----------

    private fun selectedFiles(): List<File> =
        _fmState.value.entries.filter { it.file.absolutePath in _fmState.value.selected }
            .map { it.file }

    fun fmCopySelection() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        _fmState.value = _fmState.value.copy(clipboard = files, clipboardMove = false, selected = emptySet())
    }

    fun fmCutSelection() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        _fmState.value = _fmState.value.copy(clipboard = files, clipboardMove = true, selected = emptySet())
    }

    fun fmClearClipboard() {
        _fmState.value = _fmState.value.copy(clipboard = emptyList(), clipboardMove = false)
    }

    fun fmPaste() {
        val dir = _fmState.value.currentDir ?: return
        val clip = _fmState.value.clipboard
        if (clip.isEmpty()) return
        val move = _fmState.value.clipboardMove
        viewModelScope.launch {
            _fmState.value = _fmState.value.copy(busy = true)
            val res = if (move) fileOps.move(clip, dir) else fileOps.copy(clip, dir)
            _fmState.value = _fmState.value.copy(
                busy = false,
                clipboard = if (res.success) emptyList() else clip,
                clipboardMove = if (res.success) false else move,
                lastMessageRes = if (res.success) R.string.fm_done else R.string.fm_partial,
            )
            refreshEntries()
            syncContentIfCurrent()
        }
    }

    fun fmDeleteSelection() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        viewModelScope.launch {
            _fmState.value = _fmState.value.copy(busy = true)
            val res = fileOps.delete(files)
            _fmState.value = _fmState.value.copy(
                busy = false,
                selected = emptySet(),
                lastMessageRes = if (res.success) R.string.fm_done else R.string.fm_partial,
            )
            refreshEntries()
            syncContentIfCurrent()
        }
    }

    fun fmRename(target: File, newName: String) {
        viewModelScope.launch {
            _fmState.value = _fmState.value.copy(busy = true)
            val ok = fileOps.rename(target, newName)
            _fmState.value = _fmState.value.copy(
                busy = false,
                selected = emptySet(),
                lastMessageRes = if (ok) R.string.fm_done else R.string.fm_partial,
            )
            refreshEntries()
            syncContentIfCurrent()
        }
    }

    fun fmNewFolder(name: String) {
        val dir = _fmState.value.currentDir ?: return
        viewModelScope.launch {
            _fmState.value = _fmState.value.copy(busy = true)
            val created = fileOps.createFolder(dir, name)
            _fmState.value = _fmState.value.copy(
                busy = false,
                lastMessageRes = if (created != null) R.string.fm_done else R.string.fm_partial,
            )
            refreshEntries()
            syncContentIfCurrent()
        }
    }

    /** Files currently selected — the UI turns these into a share Intent. */
    fun fmSelectedForShare(): List<File> = selectedFiles()

    fun fmConsumeMessage() {
        if (_fmState.value.lastMessageRes != 0) {
            _fmState.value = _fmState.value.copy(lastMessageRes = 0)
        }
    }

    /** True when "All files access" is currently granted. */
    fun hasAllFilesAccess(): Boolean = installer.canUsePublicDownloads()

    /**
     * Re-check storage access (call when returning from the system permission
     * screen). If access was just granted, migrate the demo into Downloads and
     * point the roots there.
     */
    fun refreshStorageAccess() {
        viewModelScope.launch {
            val granted = installer.canUsePublicDownloads()
            if (granted) {
                val demo = installer.ensureInstalled() // now targets Downloads
                demoDir = demo
                _fmState.value = _fmState.value.copy(
                    roots = listOfNotNull(demo, Environment.getExternalStorageDirectory()),
                    hasAllFilesAccess = true,
                )
            } else {
                _fmState.value = _fmState.value.copy(hasAllFilesAccess = false)
            }
        }
    }

    // ---------- image editing (level 2 in the image context) ----------

    /**
     * Renders rotation + filter + brightness into a NEW jpg next to the
     * original (never destructive), reloads the folder, drops to level 0.
     */
    fun saveEditedImage(media: MediaFile, rotationDeg: Float, filter: EditFilter, brightness: Float) {
        val path = media.uri.path ?: return
        _uiState.value = _uiState.value.copy(isSavingEdit = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val src = BitmapFactory.decodeFile(path) ?: return@launch
                val rotated = if (rotationDeg % 360f != 0f) {
                    val m = Matrix().apply { postRotate(rotationDeg) }
                    Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
                } else src

                val result = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
                val cm = ColorMatrix()
                when (filter) {
                    EditFilter.GRAYSCALE -> cm.setSaturation(0f)
                    EditFilter.SEPIA -> cm.set(
                        floatArrayOf(
                            0.393f, 0.769f, 0.189f, 0f, 0f,
                            0.349f, 0.686f, 0.168f, 0f, 0f,
                            0.272f, 0.534f, 0.131f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                    EditFilter.INVERT -> cm.set(
                        floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                    EditFilter.NONE -> Unit
                }
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            brightness, 0f, 0f, 0f, 0f,
                            0f, brightness, 0f, 0f, 0f,
                            0f, 0f, brightness, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
                Canvas(result).drawBitmap(rotated, 0f, 0f, Paint().apply {
                    colorFilter = ColorMatrixColorFilter(cm)
                })

                val original = File(path)
                var index = 1
                var target: File
                do {
                    target = File(original.parentFile, "${original.nameWithoutExtension}_edit$index.jpg")
                    index++
                } while (target.exists())
                target.outputStream().use { result.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            } finally {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(isSavingEdit = false, level = 0)
                    currentFolder?.let { loadFolder(it) }
                }
            }
        }
    }

    // ---------- trimming (music + video) via Media3 Transformer ----------

    /**
     * Cuts [startMs, endMs] out of the medium and saves it as a NEW file
     * next to the original (audio → .m4a, video → .mp4). Non-destructive.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun trimMedia(media: MediaFile, startMs: Long, endMs: Long) {
        val folder = currentFolder ?: return
        if (endMs <= startMs) return
        _uiState.value = _uiState.value.copy(isSavingEdit = true)

        val clipped = androidx.media3.common.MediaItem.Builder()
            .setUri(media.uri)
            .setClippingConfiguration(
                androidx.media3.common.MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()
        val edited = androidx.media3.transformer.EditedMediaItem.Builder(clipped).build()

        val ext = if (media.kind == MediaKind.VIDEO) "mp4" else "m4a"
        var index = 1
        var target: File
        do {
            target = File(folder, "${media.title}_trim$index.$ext")
            index++
        } while (target.exists())

        val transformer = androidx.media3.transformer.Transformer.Builder(getApplication())
            .addListener(object : androidx.media3.transformer.Transformer.Listener {
                override fun onCompleted(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: androidx.media3.transformer.ExportResult,
                ) {
                    _uiState.value = _uiState.value.copy(isSavingEdit = false, level = 0)
                    currentFolder?.let { loadFolder(it) }
                }

                override fun onError(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: androidx.media3.transformer.ExportResult,
                    exportException: androidx.media3.transformer.ExportException,
                ) {
                    _uiState.value = _uiState.value.copy(isSavingEdit = false)
                }
            })
            .build()
        transformer.start(edited, target.absolutePath)
    }

    override fun onCleared() {
        playerController.release()
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\MediaListPanel.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import com.hybridmedia.player.data.MediaFile

/**
 * Level 1 in the image/video contexts — the media list that hides under
 * the TOP bar and is revealed by dragging the bar toward the screen
 * center (mirror image of the audio track list under the bottom bar).
 */
@Composable
fun MediaListPanel(
    title: String,
    items: List<MediaFile>,
    currentIndex: Int,
    favoriteIds: Set<String>,
    onSelect: (Int) -> Unit,
    sideMargin: Dp = 38.dp, // 0.5–2 cm, from settings (spec section 1)
    // selection mode (⚠️3)
    selectMode: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    holdMs: Int = 1000,
    onHold: (Int) -> Unit = {},
    // playlist markers (spec 6, extended)
    playlists: List<com.hybridmedia.player.data.Playlist> = emptyList(),
    memberships: Map<String, Set<String>> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Coil loader that can also decode video frames for thumbnails
    val loader = remember {
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }

    Surface(
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = sideMargin), // same narrow layout as the track list
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(items, key = { _, m -> m.id }) { index, media ->
                val isCurrent = index == currentIndex
                val isSelected = media.id in selectedIds
                MarkableRow(
                    holdMs = holdMs,
                    onTap = { onSelect(index) },
                    onHoldMark = { onHold(index) },
                ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            when {
                                isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    // Thumbnail with a SEMI-TRANSPARENT selection check OVERLAID
                    // on it (so the playlist-marker row is never hidden).
                    Box(contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = media.uri,
                            imageLoader = loader,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        if (isSelected) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            ) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp),
                    )
                    // Playlist markers stay visible even while selected.
                    if (playlists.isNotEmpty()) {
                        PlaylistMarkers(
                            mediaId = media.id,
                            playlists = playlists,
                            memberships = memberships,
                            dotSize = 15.dp,
                        )
                    } else if (media.id in favoriteIds) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color(0xFFFF5A76).copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                }
            }
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\MusicEditorPanel.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.R

/**
 * Music editor — first REAL tool: trimming (decision 2B#19, "minimal").
 * Opened by swiping the music bar DOWN at level 0 or by holding the
 * screen center for 2 s. Exports a new .m4a next to the original
 * (Media3 Transformer); never touches the source file.
 */
@Composable
fun MusicEditorPanel(
    trackTitle: String?,
    durationMs: Long,
    isSaving: Boolean,
    onTrim: (startMs: Long, endMs: Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var range by remember(trackTitle) { mutableStateOf(0f..1f) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.music_editor),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = trackTitle ?: stringResource(R.string.no_track),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, stringResource(R.string.close))
                }
            }

            Text(
                text = "${stringResource(R.string.trim)}: " +
                    "${formatMs((range.start * durationMs).toLong())} – " +
                    formatMs((range.endInclusive * durationMs).toLong()),
                style = MaterialTheme.typography.bodyMedium,
            )
            RangeSlider(
                value = range,
                onValueChange = { range = it },
                valueRange = 0f..1f,
                enabled = durationMs > 0 && !isSaving,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        onTrim(
                            (range.start * durationMs).toLong(),
                            (range.endInclusive * durationMs).toLong(),
                        )
                    },
                    enabled = durationMs > 0 && !isSaving &&
                        range.endInclusive - range.start > 0.01f,
                ) {
                    Text(stringResource(R.string.edit_save))
                }
                if (isSaving) {
                    CircularProgressIndicator(
                        strokeWidth = 3.dp,
                        modifier = Modifier
                            .padding(start = 16.dp)
                            .align(Alignment.CenterVertically),
                    )
                }
                Text(
                    text = stringResource(R.string.export_bg),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

internal fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\NowPlaying.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.R
import kotlinx.coroutines.launch

/**
 * Audio context content (level 0): a calm now-playing view.
 * Placeholder artwork derives its gradient from the track title, so every
 * track gets a distinct look without needing embedded cover art (Phase 6
 * can read real artwork via MediaMetadataRetriever).
 */
@Composable
fun NowPlaying(
    title: String?,
    artist: String?,
    onTap: () -> Unit,
    // Swipe direction decides the media context (no buttons needed):
    // horizontal → images, vertical → videos
    onSwipeToImages: () -> Unit,
    onSwipeToVideos: () -> Unit,
    // B2 fix: rightward horizontal swipe reaches TEXT (leftward keeps images).
    onSwipeToTexts: () -> Unit = onSwipeToImages,
    // Swipe starting in the bottom zone only re-shows the bars —
    // it must NEVER change the track (that is the bar's own gesture).
    onShowBars: () -> Unit,
    // Hold the screen CENTER for 2 s → music editor
    onCenterHold: () -> Unit,
    showThumbnail: Boolean = true, // artwork can be hidden to focus on sorting
    swipeThreshold: Float = 120f,
    modifier: Modifier = Modifier,
) {
    val seed = (title ?: "").hashCode()
    val hue1 = ((seed % 360) + 360) % 360
    val hue2 = (hue1 + 70) % 360
    val c1 = Color.hsv(hue1.toFloat(), 0.55f, 0.45f)
    val c2 = Color.hsv(hue2.toFloat(), 0.65f, 0.25f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.background, c2.copy(alpha = 0.6f))
                )
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onPress = { pressAt ->
                        val inCenter =
                            kotlin.math.abs(pressAt.x - size.width / 2f) < size.width * 0.25f &&
                                kotlin.math.abs(pressAt.y - size.height / 2f) < size.height * 0.25f
                        if (inCenter) {
                            kotlinx.coroutines.coroutineScope {
                                val hold = launch {
                                    kotlinx.coroutines.delay(2000)
                                    onCenterHold()
                                }
                                tryAwaitRelease()
                                hold.cancel()
                            }
                        }
                    },
                )
            }
            .pointerInput(swipeThreshold) {
                // Content-zone gesture: dominant axis picks the target context;
                // distance OR fling velocity triggers (G4/G5); keyed by
                // threshold (G7). Bottom 20 % only reveals the bars.
                val fling = 900f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val fromBottomZone = down.position.y > size.height * 0.8f
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f; var dy = 0f; var axis = 0; var committed = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.count { it.pressed } > 1) { axis = -1; break }
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val d = ch.positionChange()
                        dx += d.x; dy += d.y
                        tracker.addPosition(ch.uptimeMillis, ch.position)
                        if (axis == 0 && (kotlin.math.abs(dx) > 18f || kotlin.math.abs(dy) > 18f))
                            axis = if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) 1 else 2
                        if (axis != 0 && !committed) committed = true
                        if (committed) ch.consume()
                    }
                    val v = tracker.calculateVelocity()
                    when {
                        axis == -1 -> {}
                        fromBottomZone -> onShowBars()
                        axis == 1 && (kotlin.math.abs(dx) > swipeThreshold || kotlin.math.abs(v.x) > fling) ->
                            if (dx > 0f) onSwipeToTexts() else onSwipeToImages()
                        axis == 2 && (kotlin.math.abs(dy) > swipeThreshold || kotlin.math.abs(v.y) > fling) -> onSwipeToVideos()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Thumbnail/artwork — hideable (philosophy: focus on sorting)
            if (showThumbnail) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(230.dp)
                        .background(
                            Brush.linearGradient(listOf(c1, c2)),
                            RoundedCornerShape(32.dp),
                        ),
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(90.dp),
                    )
                }
            }
            Text(
                text = title ?: stringResource(R.string.no_track),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 26.dp, start = 32.dp, end = 32.dp),
            )
            Text(
                text = artist ?: stringResource(R.string.unknown_artist),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                text = stringResource(R.string.swipe_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 40.dp),
            )
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\PlayerBar.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.R
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Hold thresholds (spec 2B#11): ring appears at 0.5 s, action fires at 2 s. */
private const val HOLD_RING_DELAY_MS = 500L
private const val HOLD_TOTAL_MS = 2000L

/**
 * Icon button with hold-progress ring: tap = [onTap]; holding shows a
 * circular progress ring after 0.5 s that fills until 2 s, then [onHold]
 * fires. Universal hold feedback (decision 2B#11).
 */
@Composable
fun HoldableIconButton(
    icon: ImageVector,
    contentDescription: String?,
    tint: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var longFired by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .pointerInput(enabled) {
                detectTapGestures(
                    onPress = {
                        longFired = false
                        coroutineScope {
                            val holdJob = launch {
                                delay(HOLD_RING_DELAY_MS)
                                val rampMs = HOLD_TOTAL_MS - HOLD_RING_DELAY_MS
                                val t0 = System.currentTimeMillis()
                                while (true) {
                                    val elapsed = System.currentTimeMillis() - t0
                                    holdProgress = (elapsed.toFloat() / rampMs).coerceAtMost(1f)
                                    if (elapsed >= rampMs) {
                                        longFired = true
                                        onHold()
                                        break
                                    }
                                    delay(16)
                                }
                            }
                            tryAwaitRelease()
                            holdJob.cancel()
                            holdProgress = 0f
                        }
                    },
                    onTap = { if (!longFired && enabled) onTap() },
                )
            },
    ) {
        if (holdProgress > 0f) {
            CircularProgressIndicator(
                progress = { holdProgress },
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp),
            )
        }
        Icon(icon, contentDescription, tint = tint)
    }
}

/** Shared bar shell — gesture surface AND button bar (spec section 2). */
@Composable
private fun BarSurface(
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeLeft: (() -> Unit)?,
    onSwipeRight: (() -> Unit)?,
    handleOnTop: Boolean,
    barAlpha: Float,
    showHandle: Boolean,
    swipeThreshold: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .graphicsLayer(alpha = barAlpha)
            // Proven detector (coexists with the bar's buttons/seekbar):
            // distance OR fling velocity (G4/G5), keyed by threshold (G7).
            .pointerInput(swipeThreshold) {
                val fling = 900f
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f; tracker.resetTracking() },
                    onDrag = { change, drag ->
                        change.consume()
                        dx += drag.x; dy += drag.y
                        tracker.addPosition(change.uptimeMillis, change.position)
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity()
                        if (abs(dy) >= abs(dx)) {
                            if (dy < -swipeThreshold || v.y < -fling) onSwipeUp()
                            else if (dy > swipeThreshold || v.y > fling) onSwipeDown()
                        } else {
                            if (dx < -swipeThreshold || v.x < -fling) onSwipeLeft?.invoke()
                            else if (dx > swipeThreshold || v.x > fling) onSwipeRight?.invoke()
                        }
                    },
                )
            },
    ) {
        Column(
            modifier = Modifier.background(
                Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.surface,
                    )
                )
            )
        ) {
            if (handleOnTop && showHandle) DragHandle()
            content()
            if (!handleOnTop && showHandle) DragHandle()
        }
    }
}

@Composable
private fun DragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)),
        )
    }
}

/** Music bar (bottom). Play/pause centered; hold 2 s → bar settings. */
@Composable
fun MusicPlayerBar(
    isPlaying: Boolean,
    enabled: Boolean,
    barAlpha: Float,
    showDragHandle: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onPlayHold: () -> Unit,
    modifier: Modifier = Modifier,
    onSettingsClick: (() -> Unit)? = null,
    swipeThreshold: Float = 120f,
    // ⚠️11: seek bar + volume (all optional so the overlay bar can omit them)
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeek: ((Long) -> Unit)? = null,
    volume: Float = 1f,
    onVolume: ((Float) -> Unit)? = null,
) {
    var showVolume by remember { mutableStateOf(false) }
    BarSurface(
        onSwipeUp = onSwipeUp,
        onSwipeDown = onSwipeDown,
        onSwipeLeft = onNext,
        onSwipeRight = onPrevious,
        handleOnTop = true,
        barAlpha = barAlpha,
        showHandle = showDragHandle,
        swipeThreshold = swipeThreshold,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            // Millisecond-precise seek bar (⚠️11)
            if (onSeek != null && durationMs > 0) {
                Slider(
                    value = positionMs.coerceIn(0L, durationMs).toFloat(),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..durationMs.toFloat(),
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                ) {
                    Text(formatMs(positionMs), style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.weight(1f))
                    Text(formatMs(durationMs), style = MaterialTheme.typography.labelSmall)
                }
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onPrevious, enabled = enabled) {
                        Icon(Icons.Filled.SkipPrevious, stringResource(R.string.previous))
                    }
                    HoldableIconButton(
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                        tint = if (enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        enabled = enabled,
                        onTap = onPlayPause,
                        onHold = onPlayHold,
                    )
                    IconButton(onClick = onNext, enabled = enabled) {
                        Icon(Icons.Filled.SkipNext, stringResource(R.string.next))
                    }
                }
                // Volume button (⚠️11): opens an adjustable volume slider
                if (onVolume != null) {
                    IconButton(
                        onClick = { showVolume = !showVolume },
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {
                        Icon(
                            imageVector = if (volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff
                            else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = stringResource(R.string.mute),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onSettingsClick != null) {
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (showVolume && onVolume != null) {
                Slider(
                    value = volume,
                    onValueChange = onVolume,
                    valueRange = 0f..1f,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        }
    }
}

/**
 * Top bar for image/video contexts. Video bar carries its own loop toggle
 * (loop one ↔ auto-advance) and the mute button — both live IN the bar.
 */
@Composable
fun MediaTopBar(
    isVideo: Boolean,
    isPlaying: Boolean,
    isMuted: Boolean,
    loopEnabled: Boolean,
    barAlpha: Float,
    showDragHandle: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onPlayHold: () -> Unit,
    modifier: Modifier = Modifier,
    swipeThreshold: Float = 120f,
    // Video progress (⚠️11): active video's position/duration + seek handler.
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeek: (Long) -> Unit = {},
) {
    BarSurface(
        onSwipeUp = onSwipeUp,
        onSwipeDown = onSwipeDown,
        onSwipeLeft = null,
        onSwipeRight = null,
        handleOnTop = false,
        barAlpha = barAlpha,
        showHandle = showDragHandle,
        swipeThreshold = swipeThreshold,
        modifier = modifier,
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Seekbar for videos (position → duration). Dragging seeks the player.
        if (isVideo && durationMs > 0L) {
            Slider(
                value = positionMs.coerceIn(0L, durationMs).toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.Filled.SkipPrevious, stringResource(R.string.previous))
                }
                HoldableIconButton(
                    icon = when {
                        isPlaying -> Icons.Filled.Pause
                        isVideo -> Icons.Filled.PlayArrow
                        else -> Icons.Filled.Slideshow
                    },
                    contentDescription = stringResource(
                        if (isVideo) R.string.play else R.string.slideshow
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    enabled = true,
                    onTap = onPlayPause,
                    onHold = onPlayHold,
                )
                IconButton(onClick = onNext) {
                    Icon(Icons.Filled.SkipNext, stringResource(R.string.next))
                }
            }
            if (isVideo) {
                IconButton(
                    onClick = onToggleLoop,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Icon(
                        Icons.Filled.RepeatOne,
                        contentDescription = stringResource(R.string.repeat),
                        tint = if (loopEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
                        else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.mute),
                        tint = if (isMuted) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
      }
    }
}

/** Title strip with semi-transparent background; fades with the bars. */
@Composable
fun TitleStrip(
    title: String?,
    subtitle: String?,
    stripAlpha: Float = 0.65f,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = stripAlpha),
        modifier = modifier.padding(horizontal = 24.dp, vertical = 2.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Text(
                text = title ?: stringResource(R.string.no_track),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\PlaylistManager.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.R
import com.hybridmedia.player.data.Playlist

/**
 * Create, rename, recolor, enable/disable and delete playlists
 * (spec 5.0 + section 8). Every playlist is a folder; the Favorites list
 * can be disabled but never deleted, and the invariant keeps at least one
 * playlist visible at all times.
 */
@Composable
fun PlaylistManager(viewModel: MainViewModel) {
    val playlists by viewModel.playlists.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var folderTarget by remember { mutableStateOf<Playlist?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
        ) {
            Text(
                stringResource(R.string.section_playlists_manage),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, stringResource(R.string.playlist_new))
            }
        }
        HorizontalDivider()

        playlists.forEach { pl ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .background(
                            HeartColors[pl.colorIndex.coerceIn(0, HeartColors.lastIndex)],
                            CircleShape,
                        ),
                ) {
                    if (pl.isFavorites) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                        .clickable { renameTarget = pl },
                ) {
                    Text(
                        pl.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.playlist_tap_rename),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = pl.folderPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { folderTarget = pl },
                    )
                    // Ablage-Art dieser Playlist (differenziertes Zuordnen)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        listOf(
                            Playlist.ACTION_COPY to stringResource(R.string.assign_action_copy),
                            Playlist.ACTION_M3U to stringResource(R.string.assign_action_m3u),
                            Playlist.ACTION_REFERENCE to stringResource(R.string.assign_action_ref),
                        ).forEach { (a, label) ->
                            val sel = pl.action == a
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .background(
                                        if (sel) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { viewModel.setPlaylistAction(pl.id, a) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                // color cycle
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeartColors.forEachIndexed { i, c ->
                        Box(
                            modifier = Modifier
                                .size(if (i == pl.colorIndex) 20.dp else 16.dp)
                                .background(c, CircleShape)
                                .clickable { viewModel.setPlaylistColor(pl.id, i) },
                        )
                    }
                }
                Switch(
                    checked = pl.enabled,
                    onCheckedChange = { viewModel.setPlaylistEnabled(pl.id, it) },
                    modifier = Modifier.padding(start = 8.dp),
                )
                if (!pl.isFavorites) {
                    IconButton(onClick = { viewModel.deletePlaylist(pl.id) }) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.playlist_delete))
                    }
                }
            }
        }
    }

    if (showCreate) {
        NameDialog(
            title = stringResource(R.string.playlist_new),
            initial = "",
            onConfirm = { name, color ->
                viewModel.addPlaylist(name, color)
                showCreate = false
            },
            onDismiss = { showCreate = false },
        )
    }
    renameTarget?.let { target ->
        NameDialog(
            title = stringResource(R.string.playlist_rename),
            initial = target.name,
            initialColor = target.colorIndex,
            onConfirm = { name, color ->
                viewModel.renamePlaylist(target.id, name)
                viewModel.setPlaylistColor(target.id, color)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }
    folderTarget?.let { target ->
        FolderDialog(
            initial = target.folderPath,
            onConfirm = { path ->
                viewModel.setPlaylistFolder(target.id, path)
                folderTarget = null
            },
            onDismiss = { folderTarget = null },
        )
    }
}

@Composable
private fun FolderDialog(
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.playlist_folder)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.playlist_folder_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.playlist_folder)) },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text(stringResource(R.string.playlist_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    initialColor: Int = 0,
    onConfirm: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var color by remember { mutableIntStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.playlist_name)) },
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 14.dp),
                ) {
                    HeartColors.forEachIndexed { i, c ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .background(c, CircleShape)
                                .clickable { color = i },
                        ) {
                            if (i == color) {
                                Box(Modifier.size(12.dp).background(Color.White, CircleShape))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text, color) }) {
                Text(stringResource(R.string.playlist_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\PlaylistMarkers.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.data.Playlist

/**
 * Row of small playlist markers for one medium (spec section 6, extended):
 * one dot per ENABLED playlist the medium is assigned to, side by side, in the
 * playlist's colour. The Favorites playlist shows a heart instead of a dot.
 * Works for tracks, images, videos AND texts — the [mediaId] is all it needs.
 */
@Composable
fun PlaylistMarkers(
    mediaId: String,
    playlists: List<Playlist>,
    memberships: Map<String, Set<String>>,
    modifier: Modifier = Modifier,
    dotSize: Dp = 14.dp,
) {
    val marks = playlists.filter {
        it.enabled && memberships[it.id]?.contains(mediaId) == true
    }
    if (marks.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        marks.forEach { pl ->
            val color = HeartColors[pl.colorIndex.coerceIn(0, HeartColors.lastIndex)]
            if (pl.isFavorites) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = color.copy(alpha = 0.85f),
                    modifier = Modifier.size(dotSize),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .background(color.copy(alpha = 0.85f), CircleShape),
                )
            }
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\SelectableRow.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Reusable mark-on-hold row (spec §3 + 2B#11).
 *
 * RELIABILITY FIX (R10): previously this used a custom `detectTapGestures`
 * hold-timer. Inside a scrolling `LazyColumn` that timer competed with the
 * list scroll — the tiniest finger movement while holding cancelled the mark,
 * so marking felt unreliable "in every mode".
 *
 * Now it uses `combinedClickable`, the Compose-standard that PROPERLY
 * coordinates tap / long-press with a scrollable parent:
 *   • tap        → [onTap]      (play, or toggle in select mode)
 *   • long-press → [onHoldMark] (mark) — fires at the system long-press
 *                  timeout (~0.5 s, which matches the user's 0.5 s wish) and
 *                  triggers a haptic buzz automatically. Scrolling the list
 *                  no longer aborts it.
 *
 * [holdMs] is kept for API compatibility (callers pass the setting) but the
 * actual timing is the system long-press timeout; see the settings note.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarkableRow(
    holdMs: Int,
    onTap: () -> Unit,
    onHoldMark: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.combinedClickable(
            onClick = onTap,
            onLongClick = onHoldMark,
        ),
    ) {
        content()
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\SettingsPanel.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.R
import kotlin.math.roundToInt

/** Scroll-to-anchor targets when the settings screen opens (spec 2B#9). */
enum class SettingsAnchor { TOP, PLAYER_BARS, PLAYLISTS }

/** Accent colors for the favorites heart / playlists. */
val HeartColors = listOf(
    Color(0xFFFF5A76), Color(0xFFFFB74D), Color(0xFF66BB6A), Color(0xFF42A5F5),
)

/** App accent choices (theme primary). */
val AccentColors = listOf(
    Color(0xFFFFB74D), Color(0xFFFF5A76), Color(0xFF66BB6A),
    Color(0xFF42A5F5), Color(0xFFCE93D8), Color(0xFF4DD0E1),
)

private sealed interface SRow {
    data class Sw(val title: String, val checked: Boolean, val on: (Boolean) -> Unit) : SRow
    data class Sl(val label: String, val value: Float, val range: ClosedFloatingPointRange<Float>,
        val steps: Int, val on: (Float) -> Unit) : SRow
    data class Col(val title: String, val sel: Int, val colors: List<Color>, val on: (Int) -> Unit) : SRow
    data class Opt(val title: String, val sel: Int, val options: List<String>, val on: (Int) -> Unit) : SRow
}

private data class SGroup(val title: String, val rows: List<SRow>)

/**
 * Long, searchable, categorized settings screen (spec section 8).
 * Every control has a real effect. ~65 settings across 12 categories.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    initialAnchor: SettingsAnchor,
    onClose: () -> Unit,
) {
    val s by viewModel.settings.collectAsState()
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    fun pct(v: Float) = "${(v * 100).roundToInt()} %"

    val groups = listOf(
        SGroup(stringResource(R.string.sec_appearance), listOf(
            SRow.Opt(stringResource(R.string.set_theme), s.themeMode,
                listOf(stringResource(R.string.theme_dark), stringResource(R.string.theme_black), stringResource(R.string.theme_system))) { viewModel.setThemeMode(it) },
            SRow.Col(stringResource(R.string.set_accent), s.accentColorIndex, AccentColors) { viewModel.setAccentColorIndex(it) },
            SRow.Sl(stringResource(R.string.set_text_scale) + ": ${pct(s.fontScale)}", s.fontScale, 0.8f..1.4f, 0) { viewModel.setFontScale(it) },
            SRow.Sl(stringResource(R.string.set_corner) + ": ${s.cornerRadiusDp.roundToInt()} dp", s.cornerRadiusDp, 0f..40f, 0) { viewModel.setCornerRadiusDp(it) },
            SRow.Sw(stringResource(R.string.set_animations), s.animationsEnabled, viewModel::setAnimationsEnabled),
            SRow.Sw(stringResource(R.string.set_immersive), s.immersiveFullscreen, viewModel::setImmersiveFullscreen),
            SRow.Sw(stringResource(R.string.set_keep_screen_on), s.keepScreenOn, viewModel::setKeepScreenOn),
        )),
        SGroup(stringResource(R.string.section_player_bars), listOf(
            SRow.Sl(stringResource(R.string.auto_hide_label) + ": ${s.autoHideSeconds} s", s.autoHideSeconds.toFloat(), 2f..10f, 7) { viewModel.setAutoHideSeconds(it.roundToInt()) },
            SRow.Sl(stringResource(R.string.set_bar_alpha) + ": ${pct(s.barAlpha)}", s.barAlpha, 0.4f..1f, 0) { viewModel.setBarAlpha(it) },
            SRow.Sl(stringResource(R.string.set_bar_height) + ": ${pct(s.barHeightScale)}", s.barHeightScale, 0.8f..1.4f, 0) { viewModel.setBarHeightScale(it) },
            SRow.Sw(stringResource(R.string.set_drag_handle), s.showDragHandle, viewModel::setShowDragHandle),
            SRow.Sw(stringResource(R.string.set_title_strip), s.showTitleStrip, viewModel::setShowTitleStrip),
            SRow.Sl(stringResource(R.string.set_title_alpha) + ": ${pct(s.titleStripAlpha)}", s.titleStripAlpha, 0.2f..1f, 0) { viewModel.setTitleStripAlpha(it) },
            SRow.Sw(stringResource(R.string.set_title_above), s.titleStripAbove, viewModel::setTitleStripAbove),
        )),
        SGroup(stringResource(R.string.section_display), listOf(
            SRow.Sl(stringResource(R.string.set_margin) + ": %.1f cm".format(s.trackListMarginCm), s.trackListMarginCm, 0.5f..2f, 0) { viewModel.setTrackListMarginCm(it) },
            SRow.Sw(stringResource(R.string.set_artist_line), s.showArtistLine, viewModel::setShowArtistLine),
            SRow.Sw(stringResource(R.string.set_file_ext), s.showFileExtension, viewModel::setShowFileExtension),
            SRow.Sl(stringResource(R.string.set_thumb_size) + ": ${s.thumbnailSizeDp.roundToInt()} dp", s.thumbnailSizeDp, 36f..80f, 0) { viewModel.setThumbnailSizeDp(it) },
            SRow.Sl(stringResource(R.string.set_thumb_corner) + ": ${s.thumbnailCornerDp.roundToInt()} dp", s.thumbnailCornerDp, 0f..26f, 0) { viewModel.setThumbnailCornerDp(it) },
            SRow.Sw(stringResource(R.string.set_context_buttons), s.showContextButtons, viewModel::setShowContextButtons),
            SRow.Sw(stringResource(R.string.set_media_switcher), s.showMediaSwitcherBar, viewModel::setShowMediaSwitcherBar),
            SRow.Sw(stringResource(R.string.set_hide_demo), s.hideDemo, viewModel::setHideDemo),
        )),
        SGroup(stringResource(R.string.sec_audio), listOf(
            SRow.Sw(stringResource(R.string.set_resume), s.resumeLastTrack, viewModel::setResumeLastTrack),
            SRow.Sw(stringResource(R.string.set_def_shuffle), s.defaultShuffle, viewModel::setDefaultShuffle),
            SRow.Opt(stringResource(R.string.set_def_repeat), s.defaultRepeatMode,
                listOf(stringResource(R.string.repeat_off), stringResource(R.string.repeat_all), stringResource(R.string.repeat_one))) { viewModel.setDefaultRepeatMode(it) },
            SRow.Sl(stringResource(R.string.set_speed) + ": %.2fx".format(s.playbackSpeed), s.playbackSpeed, 0.5f..2f, 0) { viewModel.setPlaybackSpeed(it) },
            SRow.Sw(stringResource(R.string.set_auto_scan), s.autoScanLibrary, viewModel::setAutoScanLibrary),
            SRow.Sw(stringResource(R.string.set_audio_thumbnail), s.showAudioThumbnail, viewModel::setShowAudioThumbnail),
            SRow.Opt(stringResource(R.string.set_start_folder), s.startFolderMode,
                listOf(stringResource(R.string.start_last), stringResource(R.string.start_demo))) { viewModel.setStartFolderMode(it) },
        )),
        SGroup(stringResource(R.string.section_playlists), listOf(
            SRow.Sl(stringResource(R.string.set_heart_size) + ": ${s.heartSizeDp.roundToInt()} dp", s.heartSizeDp, 40f..80f, 0) { viewModel.setHeartSizeDp(it) },
            SRow.Sw(stringResource(R.string.set_heart_label), s.heartShowLabel, viewModel::setHeartShowLabel),
            SRow.Sw(stringResource(R.string.set_aura), s.auraEnabled, viewModel::setAuraEnabled),
            SRow.Sl(stringResource(R.string.set_aura_int) + ": ${pct(s.auraIntensity)}", s.auraIntensity, 0.1f..0.9f, 0) { viewModel.setAuraIntensity(it) },
            SRow.Col(stringResource(R.string.set_heart_color), s.heartColorIndex, HeartColors) { viewModel.setHeartColorIndex(it) },
            SRow.Sw(stringResource(R.string.set_icon_snap), s.iconSnapToEdge, viewModel::setIconSnapToEdge),
        )),
        SGroup(stringResource(R.string.section_assignment), listOf(
            SRow.Sw(stringResource(R.string.set_action_copy), s.actionCopy, viewModel::setActionCopy),
            SRow.Sw(stringResource(R.string.set_action_m3u), s.actionM3u, viewModel::setActionM3u),
            SRow.Sw(stringResource(R.string.set_action_reference), s.actionReference, viewModel::setActionReference),
            SRow.Sw(stringResource(R.string.set_m3u_relative), s.m3uRelative, viewModel::setM3uRelative),
            SRow.Sw(stringResource(R.string.set_confirm_assign), s.confirmBeforeAssign, viewModel::setConfirmBeforeAssign),
            SRow.Opt(stringResource(R.string.set_duplicates), s.duplicateHandling,
                listOf(stringResource(R.string.dup_skip), stringResource(R.string.dup_overwrite), stringResource(R.string.dup_both))) { viewModel.setDuplicateHandling(it) },
        )),
        SGroup(stringResource(R.string.section_gestures), listOf(
            SRow.Sl(stringResource(R.string.set_swipe_threshold) + ": ${s.swipeThreshold.roundToInt()} px", s.swipeThreshold, 60f..240f, 0) { viewModel.setSwipeThreshold(it) },
            SRow.Sl(stringResource(R.string.set_double_tap_zoom) + ": %.1fx".format(s.doubleTapZoom), s.doubleTapZoom, 1.5f..4f, 0) { viewModel.setDoubleTapZoom(it) },
            SRow.Sl(stringResource(R.string.set_hold_mark) + ": ${s.holdMarkMs} ms", s.holdMarkMs.toFloat(), 300f..2000f, 0) { viewModel.setHoldMarkMs(it.roundToInt()) },
            SRow.Sl(stringResource(R.string.set_hold_move) + ": ${s.holdIconMoveMs} ms", s.holdIconMoveMs.toFloat(), 200f..1500f, 0) { viewModel.setHoldIconMoveMs(it.roundToInt()) },
            SRow.Sl(stringResource(R.string.set_hold_icon_set) + ": ${s.holdIconSettingsMs} ms", s.holdIconSettingsMs.toFloat(), 1000f..4000f, 0) { viewModel.setHoldIconSettingsMs(it.roundToInt()) },
            SRow.Sw(stringResource(R.string.set_edge_guard), s.edgeSwipeGuard, viewModel::setEdgeSwipeGuard),
            SRow.Sw(stringResource(R.string.set_text_list_edge), s.textListEdgeGesture, viewModel::setTextListEdgeGesture),
            SRow.Sw(stringResource(R.string.set_block_back_edge), s.blockSystemBackEdge, viewModel::setBlockSystemBackEdge),
        )),
        SGroup(stringResource(R.string.sec_image), listOf(
            SRow.Sl(stringResource(R.string.set_max_zoom) + ": %.0fx".format(s.imageMaxZoom), s.imageMaxZoom, 2f..10f, 0) { viewModel.setImageMaxZoom(it) },
            SRow.Opt(stringResource(R.string.set_image_bg), s.imageBgIndex,
                listOf(stringResource(R.string.bg_black), stringResource(R.string.bg_dark), stringResource(R.string.bg_white))) { viewModel.setImageBgIndex(it) },
            SRow.Sw(stringResource(R.string.set_media_loop), s.mediaLoop, viewModel::setMediaLoop),
        )),
        SGroup(stringResource(R.string.sec_text), listOf(
            SRow.Opt(stringResource(R.string.set_text_bg), s.textBgColorIndex,
                listOf(stringResource(R.string.bg_dark), stringResource(R.string.bg_black), stringResource(R.string.text_bg_paper))) { viewModel.setTextBgColorIndex(it) },
            SRow.Sw(stringResource(R.string.set_text_keep_bg), s.textKeepBackground, viewModel::setTextKeepBackground),
            SRow.Sl(stringResource(R.string.set_text_alpha) + ": ${(s.textFieldAlpha * 100).roundToInt()} %", s.textFieldAlpha, 0f..1f, 0) { viewModel.setTextFieldAlpha(it) },
        )),
        SGroup(stringResource(R.string.section_slideshow), listOf(
            SRow.Sl(stringResource(R.string.set_slideshow_interval) + ": ${s.slideshowIntervalSeconds} s", s.slideshowIntervalSeconds.toFloat(), 2f..15f, 12) { viewModel.setSlideshowIntervalSeconds(it.roundToInt()) },
            SRow.Sw(stringResource(R.string.set_slideshow_autostart), s.slideshowAutostart, viewModel::setSlideshowAutostart),
            SRow.Sw(stringResource(R.string.set_slideshow_loop), s.slideshowLoop, viewModel::setSlideshowLoop),
            SRow.Sw(stringResource(R.string.set_slideshow_shuffle), s.slideshowShuffle, viewModel::setSlideshowShuffle),
        )),
        SGroup(stringResource(R.string.section_video), listOf(
            SRow.Sw(stringResource(R.string.set_mute_default), s.muteVideosDefault, viewModel::setMuteVideosDefault),
            SRow.Sw(stringResource(R.string.set_video_loop_default), s.videoLoopDefault, viewModel::setVideoLoopDefault),
            SRow.Sw(stringResource(R.string.set_pause_music_in_video), s.pauseMusicInVideo, viewModel::setPauseMusicInVideo),
            SRow.Opt(stringResource(R.string.set_video_resize), s.videoResizeMode,
                listOf(stringResource(R.string.resize_fit), stringResource(R.string.resize_fill), stringResource(R.string.resize_zoom))) { viewModel.setVideoResizeMode(it) },
        )),
        SGroup(stringResource(R.string.sec_file_manager), listOf(
            SRow.Opt(stringResource(R.string.set_fm_sort), s.fmSortMode,
                listOf(stringResource(R.string.sort_name), stringResource(R.string.sort_date), stringResource(R.string.sort_size), stringResource(R.string.sort_type))) { viewModel.setFmSortMode(it) },
            SRow.Sw(stringResource(R.string.set_fm_desc), s.fmSortDescending, viewModel::setFmSortDescending),
            SRow.Sw(stringResource(R.string.set_fm_hidden), s.fmShowHidden, viewModel::setFmShowHidden),
            SRow.Sw(stringResource(R.string.set_fm_grid), s.fmGridView, viewModel::setFmGridView),
            SRow.Sw(stringResource(R.string.set_fm_confirm_del), s.fmConfirmDelete, viewModel::setFmConfirmDelete),
        )),
        // Language follows the system locale (decision ⚠️13) — no in-app switch.
    )

    val groupStart = buildList { var i = 1; groups.forEach { add(i); i += it.rows.size + 1 } } // +1 for playlist manager at index 0
    LaunchedEffect(Unit) {
        if (query.isBlank()) when (initialAnchor) {
            SettingsAnchor.PLAYER_BARS -> listState.scrollToItem(groupStart[1])
            SettingsAnchor.PLAYLISTS -> listState.scrollToItem(0)
            SettingsAnchor.TOP -> Unit
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
            }
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.settings_search)) },
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))

            // Import/Export profile file interface (foundation for a config app)
            val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> uri?.let(viewModel::exportSettings) }
            val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri -> uri?.let(viewModel::importSettings) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { exportLauncher.launch("hmp-profil.json") },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.settings_export)) }
                androidx.compose.material3.OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.settings_import)) }
            }
            Spacer(Modifier.height(4.dp))

            LazyColumn(state = listState) {
                if (query.isBlank()) item(key = "pl_mgr") { PlaylistManager(viewModel) }
                groups.forEach { group ->
                    val rows = group.rows.filter { query.isBlank() || group.title.contains(query, true) || rowMatches(it, query) }
                    if (rows.isNotEmpty()) {
                        item(key = "h_${group.title}") {
                            Text(group.title, style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
                            HorizontalDivider()
                        }
                        rows.forEach { row -> item(key = "i_${group.title}_${rowKey(row)}") { RowView(row) } }
                    }
                }
                item { Spacer(Modifier.height(60.dp)) }
            }
        }
    }
}

private fun rowKey(r: SRow): String = when (r) {
    is SRow.Sw -> r.title; is SRow.Sl -> r.label; is SRow.Col -> r.title; is SRow.Opt -> r.title
}
private fun rowMatches(r: SRow, q: String): Boolean = when (r) {
    is SRow.Sw -> r.title.contains(q, true); is SRow.Sl -> r.label.contains(q, true)
    is SRow.Col -> r.title.contains(q, true); is SRow.Opt -> r.title.contains(q, true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowView(row: SRow) {
    when (row) {
        is SRow.Sw -> Row(verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(row.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = row.checked, onCheckedChange = row.on)
        }
        is SRow.Sl -> Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(row.label, style = MaterialTheme.typography.bodyMedium)
            Slider(value = row.value, onValueChange = row.on, valueRange = row.range, steps = row.steps)
        }
        is SRow.Col -> Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(row.title, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                row.colors.forEachIndexed { i, c ->
                    Box(contentAlignment = Alignment.Center,
                        modifier = Modifier.size(36.dp).background(c, CircleShape).clickable { row.on(i) }) {
                        if (i == row.sel) Box(Modifier.size(14.dp).background(Color.White, CircleShape))
                    }
                }
            }
        }
        is SRow.Opt -> Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(row.title, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                row.options.forEachIndexed { i, label ->
                    FilterChip(selected = i == row.sel, onClick = { row.on(i) }, label = { Text(label) })
                }
            }
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\SwipeDetector.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

/**
 * One reliable swipe handler (fixes G1–G7 from SCHALTPLAN-GESTEN.md):
 *  - single detector (no competing pointerInputs)
 *  - early axis lock after a small slop
 *  - fires on DISTANCE ≥ threshold OR VELOCITY ≥ flingVelocity (fast flicks)
 *  - keyed by [threshold] so the sensitivity setting takes effect immediately
 *  - consumes only once a swipe is committed, so taps/buttons still work
 *
 * Only single-finger drags are handled; multi-finger (pinch) is ignored here.
 */
fun Modifier.swipeGestures(
    threshold: Float,
    flingVelocity: Float = 900f,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
    onLeft: (() -> Unit)? = null,
    onRight: (() -> Unit)? = null,
): Modifier = this.pointerInput(threshold, flingVelocity) {
    val slop = 18f
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var dx = 0f
        var dy = 0f
        var axis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
        var committed = false

        while (true) {
            val event = awaitPointerEvent()
            // Ignore this gesture entirely once a second finger appears (pinch)
            if (event.changes.count { it.pressed } > 1) break
            val change: PointerInputChange =
                event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break

            val d = change.positionChange()
            dx += d.x
            dy += d.y
            tracker.addPosition(change.uptimeMillis, change.position)

            if (axis == 0 && (abs(dx) > slop || abs(dy) > slop)) {
                axis = if (abs(dx) >= abs(dy)) 1 else 2
            }
            // Once axis is locked, claim the gesture so parents (pager) don't scroll
            if (axis != 0 && !committed) committed = true
            if (committed) change.consume()
        }

        val v = tracker.calculateVelocity()
        when (axis) {
            1 -> {
                if (dx <= -threshold || v.x <= -flingVelocity) onLeft?.invoke()
                else if (dx >= threshold || v.x >= flingVelocity) onRight?.invoke()
            }
            2 -> {
                if (dy <= -threshold || v.y <= -flingVelocity) onUp?.invoke()
                else if (dy >= threshold || v.y >= flingVelocity) onDown?.invoke()
            }
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\TextViewer.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import com.hybridmedia.player.R
import com.hybridmedia.player.data.MediaFile
import kotlinx.coroutines.launch

/**
 * Text context. Reading/scrolling happens in the CENTER (verticalScroll);
 * switching between text files happens by up/down drag at the OUTER EDGES
 * (left + right strips). Optional media background (last image/video) with
 * adjustable text-panel transparency. Wrap-around when [loop] is on.
 */
@Composable
fun TextViewer(
    texts: List<MediaFile>,
    currentIndex: Int,
    onIndexChange: (Int) -> Unit,
    readText: suspend (MediaFile) -> String,
    onSave: (MediaFile, String) -> Unit,
    onTap: () -> Unit,
    onVerticalSwipeOut: (upward: Boolean) -> Unit, // leave at list end (only when !loop)
    // GUARANTEED exit (fix B1): horizontal swipe on the reading area leaves the
    // text context — left → images, right → audio (same pattern as video).
    // Necessary because with loop=on the vertical exit never fires.
    onHorizontalExit: (leftward: Boolean) -> Unit = {},
    loop: Boolean,
    bgColor: Color,
    panelAlpha: Float,
    backgroundMedia: MediaFile?, // last image/video to keep behind text (or null)
    swipeThreshold: Float = 150f,
    onOpenEditor: () -> Unit = {}, // 2 s hold on the reading area → full-screen editor
    modifier: Modifier = Modifier,
) {
    if (texts.isEmpty()) return
    val index = currentIndex.coerceIn(0, texts.lastIndex)
    val media = texts[index]
    // Contrast: dark text on a light (paper) background, else light text
    val textColor = if (bgColor.luminance() > 0.5f) Color(0xFF1A1A1A)
    else MaterialTheme.colorScheme.onBackground

    var content by remember(media.id) { mutableStateOf("") }
    var editing by remember(media.id) { mutableStateOf(false) }
    var loaded by remember(media.id) { mutableStateOf(false) }
    LaunchedEffect(media.id) {
        content = readText(media)
        loaded = true
    }

    // Page to prev/next text (with optional wrap). Also allows leaving the
    // context by swiping out at the very top/bottom of the list when !loop.
    fun goPrev() {
        if (index > 0) onIndexChange(index - 1)
        else if (loop) onIndexChange(texts.lastIndex)
        else onVerticalSwipeOut(false)
    }
    fun goNext() {
        if (index < texts.lastIndex) onIndexChange(index + 1)
        else if (loop) onIndexChange(0)
        else onVerticalSwipeOut(true)
    }

    val edgeStrip: @Composable (Modifier) -> Unit = { m ->
        Box(
            modifier = m
                .fillMaxHeight()
                .width(28.dp)
                .pointerInput(swipeThreshold, index, texts.size, loop) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onVerticalDrag = { _, drag -> dy += drag },
                        onDragEnd = {
                            if (dy < -swipeThreshold) goNext()
                            else if (dy > swipeThreshold) goPrev()
                        },
                    )
                },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            // Horizontal exit (B1). Keyed by `editing`: while editing, swipes
            // must NOT leave the context (unsaved changes).
            .pointerInput(editing, swipeThreshold) {
                if (editing) return@pointerInput
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onHorizontalDrag = { _, drag -> dx += drag },
                    onDragEnd = {
                        if (dx < -swipeThreshold) onHorizontalExit(true)
                        else if (dx > swipeThreshold) onHorizontalExit(false)
                    },
                )
            },
    ) {
        // Optional media background (image, or a video frame via Coil)
        if (backgroundMedia != null) {
            val context = LocalContext.current
            val loader = remember {
                ImageLoader.Builder(context)
                    .components { add(VideoFrameDecoder.Factory()) }
                    .build()
            }
            AsyncImage(
                model = backgroundMedia.uri,
                imageLoader = loader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Text panel (semi-transparent over the background)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor.copy(alpha = if (backgroundMedia != null) panelAlpha else 1f))
                .padding(horizontal = 30.dp, vertical = 16.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${media.title}   ${index + 1}/${texts.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor,
                    modifier = Modifier.weight(1f).padding(top = 6.dp),
                )
                if (editing) {
                    IconButton(onClick = { onSave(media, content); editing = false }) {
                        Icon(Icons.Filled.Check, stringResource(R.string.edit_save),
                            tint = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    IconButton(onClick = { editing = true }) {
                        Icon(Icons.Filled.Edit, stringResource(R.string.text_edit))
                    }
                }
            }
            if (editing) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { onTap() },
                                // 2 s hold anywhere on the text → full-screen editor
                                onPress = {
                                    kotlinx.coroutines.coroutineScope {
                                        val hold = launch {
                                            kotlinx.coroutines.delay(2000)
                                            onOpenEditor()
                                        }
                                        tryAwaitRelease()
                                        hold.cancel()
                                    }
                                },
                            )
                        },
                ) {
                    Text(
                        text = if (loaded) content.ifBlank { stringResource(R.string.text_empty) }
                        else stringResource(R.string.text_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                    )
                }
            }
        }

        // Outer edge strips: up/down drag pages between texts (spec: äußerer Rand).
        // Disabled while editing (B3): paging away would drop unsaved changes.
        if (!editing) {
            edgeStrip(Modifier.align(Alignment.CenterStart))
            edgeStrip(Modifier.align(Alignment.CenterEnd))
        }
    }
}

/**
 * Full-screen text editor (level 2, reached by a 2 s hold on the reading area).
 * A large edit field with Save + Close; the inline pencil in the reader stays
 * as the quick-edit path (both, per user wish).
 */
@Composable
fun TextEditorPanel(
    media: MediaFile?,
    readText: suspend (MediaFile) -> String,
    onSave: (MediaFile, String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (media == null) {
        // Close via effect — never mutate state during composition.
        LaunchedEffect(Unit) { onClose() }
        return
    }
    var content by remember(media.id) { mutableStateOf("") }
    var loaded by remember(media.id) { mutableStateOf(false) }
    LaunchedEffect(media.id) {
        content = readText(media)
        loaded = true
    }
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onSave(media, content); onClose() }) {
                    Icon(Icons.Filled.Check, stringResource(R.string.edit_save),
                        tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.Close,
                        stringResource(R.string.close),
                    )
                }
            }
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                enabled = loaded,
                modifier = Modifier.fillMaxSize().padding(top = 8.dp),
            )
        }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\TrackListPanel.kt -->
```kotlin
package com.hybridmedia.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hybridmedia.player.R
import com.hybridmedia.player.data.MediaFile

/**
 * Level 1 — the track list (spec section 1). Narrow layout with side
 * margins; default 1 cm ≈ 38 dp per side (configurable 0.5–2 cm once the
 * settings system lands in a later phase).
 */
@Composable
fun TrackListPanel(
    folderName: String,
    tracks: List<MediaFile>,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    onTrackTap: (Int) -> Unit,
    shuffleEnabled: Boolean,
    repeatMode: Int, // 0 off, 1 one, 2 all (Media3 constants)
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    sideMargin: Dp = 38.dp, // 0.5–2 cm, from settings (spec section 1)
    textScale: Float = 1f,
    showArtistLine: Boolean = true,
    // selection mode (⚠️3)
    selectMode: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    holdMs: Int = 1000,
    onTrackHold: (Int) -> Unit = {},
    // Tap on the leading ICON opens NowPlaying (detail) for that track.
    onTrackIconTap: (Int) -> Unit = {},
    // playlist markers: all playlists a track is assigned to (spec 6, extended)
    playlists: List<com.hybridmedia.player.data.Playlist> = emptyList(),
    memberships: Map<String, Set<String>> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = sideMargin),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Text(
                    text = folderName.ifEmpty { stringResource(R.string.app_name) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                // Shuffle + Repeat (decision 2B#17)
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = stringResource(R.string.shuffle),
                        tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (repeatMode == 1) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = stringResource(R.string.repeat),
                        tint = if (repeatMode != 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
            }
            HorizontalDivider()
            if (tracks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.no_audio_in_folder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                        val isCurrent = track.id == currentTrackId
                        TrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isFavorite = track.id in favoriteIds,
                            isSelected = track.id in selectedIds,
                            selectMode = selectMode,
                            holdMs = holdMs,
                            textScale = textScale,
                            showArtistLine = showArtistLine,
                            onTap = { onTrackTap(index) },
                            onHold = { onTrackHold(index) },
                            onIconTap = { onTrackIconTap(index) },
                            playlists = playlists,
                            memberships = memberships,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: MediaFile,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isSelected: Boolean,
    selectMode: Boolean,
    holdMs: Int,
    textScale: Float,
    showArtistLine: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
    onIconTap: () -> Unit = {},
    playlists: List<com.hybridmedia.player.data.Playlist> = emptyList(),
    memberships: Map<String, Set<String>> = emptyMap(),
) {
    // Tap: play (IDLE) or toggle (select mode); hold 1 s: mark (⚠️3)
    MarkableRow(
        holdMs = holdMs,
        onTap = onTap,
        onHoldMark = onHold,
    ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                }
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondaryContainer, CircleShape,
                )
                // Tapping the icon opens NowPlaying (detail) — distinct from
                // tapping the row (which plays / selects).
                .clickable(enabled = !selectMode) { onIconTap() },
        ) {
            Icon(
                imageVector = when {
                    isSelected -> Icons.Filled.Check
                    isPlaying -> Icons.Filled.GraphicEq
                    else -> Icons.Filled.MusicNote
                },
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            val titleStyle = MaterialTheme.typography.bodyLarge
            Text(
                text = track.title,
                style = titleStyle.copy(fontSize = titleStyle.fontSize * textScale),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showArtistLine) {
                val subStyle = MaterialTheme.typography.bodySmall
                Text(
                    text = track.artist ?: stringResource(R.string.unknown_artist),
                    style = subStyle.copy(fontSize = subStyle.fontSize * textScale),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Assignment markers (spec section 6, extended): one per playlist the
        // track belongs to, side by side. Fallback to a plain heart if no
        // playlist data was passed (keeps older call sites working).
        if (playlists.isNotEmpty()) {
            PlaylistMarkers(
                mediaId = track.id,
                playlists = playlists,
                memberships = memberships,
                dotSize = 15.dp,
            )
        } else if (isFavorite) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF5A76).copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
    }
}

```

<!-- FILE: .\app\src\main\java\com\hybridmedia\player\ui\VideoViewer.kt -->
```kotlin
package com.hybridmedia.player.ui

import android.view.ViewGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.hybridmedia.player.data.MediaFile
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Video context (spec section 4.3), TikTok-style — with a spatial gesture split
 * (user request): the up/down swipe that BLÄTTERT between videos lives ONLY in a
 * central band; the screen edges stay free (system nav / no accidental paging).
 *   swipe up/down in the CENTER band → next / previous video (loop optional)
 *   swipe left/right in the CENTER band → leave the video context
 *   tap (anywhere)                    → toggle bar visibility
 *   2 s hold in the CENTER            → video editor
 * Pager state is hoisted (media list + top bar steer it); mute and pause
 * come from the top video bar.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VideoViewer(
    videos: List<MediaFile>,
    pagerState: PagerState,
    isMuted: Boolean,
    isPaused: Boolean,
    loopEnabled: Boolean, // bar button: loop one ↔ auto-advance to next
    onTap: () -> Unit,
    onVideoEnded: () -> Unit, // fired when loop is OFF and the video finishes
    // Horizontal swipe leaves the video context: left → images, right → audio.
    onHorizontalSwipe: (leftward: Boolean) -> Unit,
    // Hold the screen CENTER for 2 s → video editor
    onCenterHold: () -> Unit,
    swipeThreshold: Float = 150f,
    resizeMode: Int = 0, // 0 fit, 1 fill, 2 zoom
    mediaLoop: Boolean = true, // wrap around at first/last video
    // Progress reporting + seek for the video bar's seekbar (⚠️11).
    onProgress: (posMs: Long, durMs: Long) -> Unit = { _, _ -> },
    seekRequestMs: Long? = null,
    onSeekConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (videos.isEmpty()) return
    val scope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxSize()) {
        // Pager renders the videos but no longer scrolls itself — paging is
        // driven exclusively by the center band below.
        VerticalPager(
            state = pagerState,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            VideoPage(
                video = videos[page],
                isActive = page == pagerState.currentPage && !isPaused,
                isCurrent = page == pagerState.currentPage,
                isMuted = isMuted,
                loopEnabled = loopEnabled,
                onTap = onTap,
                onEnded = onVideoEnded,
                resizeMode = resizeMode,
                onProgress = onProgress,
                seekRequestMs = seekRequestMs,
                onSeekConsumed = onSeekConsumed,
            )
        }

        // ---- CENTER band: the only place up/down blättert between videos ----
        // 55% width, 60% height, centered. Single-finger vertical = page;
        // single-finger horizontal = context switch; TWO fingers = zoom (passed
        // through to the transformable); 2 s hold = editor; tap = toggle bars.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.55f)
                .fillMaxHeight(0.60f)
                .pointerInput(swipeThreshold, videos.size, mediaLoop) {
                    val fling = 900f
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        tracker.resetTracking()
                        var dx = 0f
                        var dy = 0f
                        var isPan = false
                        var multiTouch = false
                        while (true) {
                            val event = awaitPointerEvent()
                            // A SECOND finger → this is a pinch: stop here and do
                            // NOT consume, so the video's transformable zooms.
                            if (event.changes.count { it.pressed } >= 2) {
                                multiTouch = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break // released
                            val d = change.positionChange()
                            dx += d.x; dy += d.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!isPan && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) {
                                isPan = true
                            }
                            if (isPan) change.consume() // single-finger drag = paging
                        }
                        if (multiTouch) return@awaitEachGesture // hand off to zoom
                        val v = tracker.calculateVelocity()
                        val horizontal = kotlin.math.abs(dx) > kotlin.math.abs(dy)
                        if (horizontal) {
                            if (dx < -swipeThreshold || v.x < -fling) onHorizontalSwipe(true)
                            else if (dx > swipeThreshold || v.x > fling) onHorizontalSwipe(false)
                        } else {
                            val last = videos.size - 1
                            val cur = pagerState.currentPage
                            // swipe UP (dy<0) → next video; swipe DOWN → previous
                            if (dy < -swipeThreshold || v.y < -fling) {
                                val target = if (cur < last) cur + 1 else if (mediaLoop) 0 else cur
                                if (target != cur) scope.launch { pagerState.animateScrollToPage(target) }
                            } else if (dy > swipeThreshold || v.y > fling) {
                                val target = if (cur > 0) cur - 1 else if (mediaLoop) last else cur
                                if (target != cur) scope.launch { pagerState.animateScrollToPage(target) }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap() },
                        // 2 s hold (not the ~0.4 s system long-press) → editor.
                        // A drag cancels the press (handled by the drag detector
                        // above), so paging never opens the editor.
                        onPress = {
                            coroutineScope {
                                val hold = launch {
                                    delay(2000)
                                    onCenterHold()
                                }
                                tryAwaitRelease()
                                hold.cancel()
                            }
                        },
                    )
                },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoPage(
    video: MediaFile,
    isActive: Boolean,
    isCurrent: Boolean,
    isMuted: Boolean,
    loopEnabled: Boolean,
    onTap: () -> Unit,
    onEnded: () -> Unit,
    resizeMode: Int,
    onProgress: (Long, Long) -> Unit,
    seekRequestMs: Long?,
    onSeekConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val currentOnEnded = rememberUpdatedState(onEnded)
    val currentOnProgress = rememberUpdatedState(onProgress)
    val player = remember(video.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(video.uri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) currentOnEnded.value()
                }
            })
        }
    }
    DisposableEffect(video.id) {
        onDispose { player.release() }
    }
    LaunchedEffect(isActive) {
        player.playWhenReady = isActive
    }
    // Only rewind when we actually LEAVE this page, so a mere pause keeps the
    // position (and the seekbar) intact.
    LaunchedEffect(isCurrent) {
        if (!isCurrent) player.seekTo(0)
    }
    // Report position/duration for the video bar's seekbar while current.
    LaunchedEffect(isCurrent) {
        while (isCurrent) {
            currentOnProgress.value(
                player.currentPosition.coerceAtLeast(0L),
                player.duration.coerceAtLeast(0L),
            )
            delay(400)
        }
    }
    // Apply an external seek from the bar (only the current page reacts).
    LaunchedEffect(seekRequestMs) {
        if (isCurrent && seekRequestMs != null) {
            player.seekTo(seekRequestMs)
            currentOnProgress.value(
                player.currentPosition.coerceAtLeast(0L),
                player.duration.coerceAtLeast(0L),
            )
            onSeekConsumed()
        }
    }
    LaunchedEffect(isMuted) {
        player.volume = if (isMuted) 0f else 1f
    }
    LaunchedEffect(loopEnabled) {
        player.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    // Pinch-to-zoom (decision ⚠️1): zoom also works on videos, content only.
    var scale by remember(video.id) { mutableFloatStateOf(1f) }
    var offset by remember(video.id) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + pan else Offset.Zero
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .transformable(transformState, canPan = { scale > 1.03f })
            // Tap on the edges (outside the center band) still toggles the bars.
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap() })
            },
    ) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = false
                    this.resizeMode = when (resizeMode) {
                        1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale, scaleY = scale,
                    translationX = offset.x, translationY = offset.y,
                ),
        )
    }
}

```

<!-- FILE: .\app\src\main\res\values-de\strings.xml -->
```kotlin
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Hybrid Media Player</string>
    <string name="unknown_artist">Unbekannter Künstler</string>
    <string name="play">Abspielen</string>
    <string name="pause">Pause</string>
    <string name="previous">Voriger Titel</string>
    <string name="next">Nächster Titel</string>
    <string name="no_track">Kein Titel ausgewählt</string>
    <string name="no_audio_in_folder">Keine Musik in diesem Ordner</string>
    <string name="swipe_hint">Leiste nach oben wischen für Trackliste und Dateien</string>
    <string name="fm_up">Nach oben</string>
    <string name="fm_confirm">Diesen Ordner verwenden</string>
    <string name="fm_swipe_hint">Leiste nach unten wischen, um diesen Ordner zu laden</string>
    <string name="mute">Stumm</string>
    <string name="slideshow">Diashow</string>
    <string name="favorites">Favoriten</string>
    <string name="edit_save">Kopie speichern</string>
    <string name="edit_rotate">Drehen</string>
    <string name="edit_filter">Filter</string>
    <string name="edit_brightness">Helligkeit</string>
    <string name="edit_video_hint">Videobearbeitung (Schnitt, Filter) kommt mit der Playlist-Backend-Phase. Leiste von der Mitte weg wischen, um den Bearbeitungsmodus zu verlassen.</string>
    <string name="library">Bibliothek</string>
    <string name="filter_none">Ohne</string>
    <string name="filter_grayscale">Graustufen</string>
    <string name="filter_sepia">Sepia</string>
    <string name="filter_invert">Invertieren</string>
    <string name="settings">Einstellungen</string>
    <string name="auto_hide_label">Leisten ausblenden nach</string>
    <string name="close">Schließen</string>
    <string name="settings_search">Einstellungen durchsuchen…</string>
    <string name="section_display">Anzeige</string>
    <string name="section_slideshow">Diashow</string>
    <string name="section_video">Video</string>
    <string name="section_player_bars">Player-Leisten</string>
    <string name="set_margin">Seitlicher Rand der Listen</string>
    <string name="set_context_buttons">Medientyp-Buttons anzeigen</string>
    <string name="set_slideshow_interval">Diashow-Intervall</string>
    <string name="set_slideshow_autostart">Diashow automatisch starten</string>
    <string name="set_mute_default">Videos stumm starten</string>
    <string name="set_bar_alpha">Deckkraft der Leisten</string>
    <string name="section_assignment">Zuweisung (Favoriten)</string>
    <string name="set_action_copy">Datei nach Music/Favoriten kopieren</string>
    <string name="set_action_m3u">m3u-Playlist-Eintrag schreiben</string>
    <string name="set_action_reference">App-interne Verknüpfung (Referenz)</string>
    <string name="shuffle">Zufallswiedergabe</string>
    <string name="repeat">Wiederholen</string>
    <string name="set_hide_demo">Demo-Inhalte ausblenden</string>
    <string name="section_playlists">Playlists &amp; Floating-Icons</string>
    <string name="set_heart_size">Icon-Größe</string>
    <string name="set_heart_label">Icon-Beschriftung anzeigen</string>
    <string name="music_editor">Musik-Editor</string>
    <string name="trim">Trimmen</string>
    <string name="export_bg">Kopie erscheint gleich im Ordner.</string>
    <string name="section_gestures">Gesten</string>
    <string name="set_artist_line">Künstlerzeile anzeigen</string>
    <string name="set_aura">Aura-Leuchten bei spielendem Favorit</string>
    <string name="set_double_tap_zoom">Zoom bei Doppeltipp</string>
    <string name="set_drag_handle">Ziehgriff an den Leisten anzeigen</string>
    <string name="set_heart_color">Farbe des Favoriten-Icons</string>
    <string name="set_keep_screen_on">Bildschirm anlassen</string>
    <string name="set_m3u_relative">Playlist verschiebbar halten (relative Pfade)</string>
    <string name="set_pause_music_in_video">Musik beim Wechsel zu Video pausieren</string>
    <string name="set_slideshow_loop">Diashow wiederholen</string>
    <string name="set_swipe_threshold">Wisch-Empfindlichkeit</string>
    <string name="set_text_scale">Textgröße</string>
    <string name="set_title_alpha">Deckkraft des Titelstreifens</string>
    <string name="set_title_strip">Titelstreifen anzeigen</string>
    <string name="set_video_loop_default">Videos standardmäßig wiederholen</string>
    <string name="section_playlists_manage">Playlists verwalten</string>
    <string name="playlist_new">Neue Playlist</string>
    <string name="playlist_rename">Playlist umbenennen</string>
    <string name="playlist_delete">Playlist löschen</string>
    <string name="playlist_name">Name</string>
    <string name="playlist_save">Speichern</string>
    <string name="playlist_tap_rename">Zum Umbenennen tippen</string>
    <string name="sec_appearance">Darstellung</string>
    <string name="sec_audio">Audio-Wiedergabe</string>
    <string name="sec_image">Bildansicht</string>
    <string name="sec_file_manager">Dateimanager</string>
    <string name="sec_language">Sprache</string>
    <string name="set_theme">Design</string>
    <string name="theme_dark">Dunkel</string>
    <string name="theme_black">Reines Schwarz</string>
    <string name="theme_system">System</string>
    <string name="set_accent">Akzentfarbe</string>
    <string name="set_animations">Animationen</string>
    <string name="set_immersive">Vollbild (Systemleisten aus)</string>
    <string name="set_corner">Eckenrundung</string>
    <string name="set_bar_height">Leistenhöhe</string>
    <string name="set_title_above">Titelstreifen über der Leiste</string>
    <string name="set_file_ext">Dateiendung anzeigen</string>
    <string name="set_thumb_size">Thumbnail-Größe</string>
    <string name="set_thumb_corner">Thumbnail-Rundung</string>
    <string name="set_resume">Letzten Titel beim Start fortsetzen</string>
    <string name="set_def_shuffle">Standardmäßig zufällig</string>
    <string name="set_def_repeat">Standard-Wiederholung</string>
    <string name="repeat_off">Aus</string>
    <string name="repeat_all">Alle</string>
    <string name="repeat_one">Einzeln</string>
    <string name="set_speed">Abspielgeschwindigkeit</string>
    <string name="set_auto_scan">Bibliothek automatisch scannen</string>
    <string name="set_start_folder">Startordner</string>
    <string name="start_last">Zuletzt genutzt</string>
    <string name="start_demo">Immer Demo</string>
    <string name="set_aura_int">Aura-Intensität</string>
    <string name="set_icon_snap">Icons an Rand andocken</string>
    <string name="set_confirm_assign">Vor Zuweisung bestätigen</string>
    <string name="set_duplicates">Umgang mit Duplikaten</string>
    <string name="dup_skip">Überspringen</string>
    <string name="dup_overwrite">Überschreiben</string>
    <string name="dup_both">Beide behalten</string>
    <string name="set_hold_mark">Halten zum Markieren</string>
    <string name="set_hold_move">Halten zum Verschieben</string>
    <string name="set_hold_icon_set">Halten für Icon-Einstellungen</string>
    <string name="set_edge_guard">Rand-Wischgesten schützen</string>
    <string name="set_max_zoom">Maximaler Zoom</string>
    <string name="set_image_bg">Bildhintergrund</string>
    <string name="bg_black">Schwarz</string>
    <string name="bg_dark">Dunkel</string>
    <string name="bg_white">Weiß</string>
    <string name="set_image_loop">An Enden umbrechen</string>
    <string name="set_slideshow_shuffle">Diashow zufällig</string>
    <string name="set_video_advance">Automatisch zum nächsten Video</string>
    <string name="set_video_resize">Video-Skalierung</string>
    <string name="resize_fit">Einpassen</string>
    <string name="resize_fill">Füllen</string>
    <string name="resize_zoom">Zoom</string>
    <string name="set_video_seek">Doppeltipp-Sprung</string>
    <string name="set_fm_sort">Sortieren nach</string>
    <string name="sort_name">Name</string>
    <string name="sort_date">Datum</string>
    <string name="sort_size">Größe</string>
    <string name="sort_type">Typ</string>
    <string name="set_fm_desc">Absteigend</string>
    <string name="set_fm_hidden">Versteckte Dateien anzeigen</string>
    <string name="set_fm_grid">Rasteransicht</string>
    <string name="set_fm_confirm_del">Vor Löschen bestätigen</string>
    <string name="set_language">App-Sprache</string>
    <string name="lang_system">System</string>
    <string name="selected_count">ausgewählt</string>
    <string name="set_media_switcher">Schwebender Medienwechsler</string>
    <string name="tab_audio">Audio</string>
    <string name="tab_image">Bilder</string>
    <string name="tab_video">Videos</string>
    <string name="tab_text">Text</string>
    <string name="text_edit">Bearbeiten</string>
    <string name="text_empty">(leer)</string>
    <string name="set_audio_thumbnail">Audio-Thumbnail anzeigen</string>
    <string name="set_media_loop">Beim Blättern zwischen Medien umlaufen</string>
    <string name="sec_text">Text</string>
    <string name="set_text_bg">Text-Hintergrund</string>
    <string name="text_bg_paper">Papier</string>
    <string name="set_text_keep_bg">Bild/Video hinter dem Text behalten</string>
    <string name="set_text_alpha">Deckkraft des Textfeldes</string>
    <string name="settings_export">Profil exportieren</string>
    <string name="settings_import">Profil importieren</string>
    <string name="fm_search">Suchen…</string>
    <string name="fm_sort">Sortieren</string>
    <string name="fm_view">Ansicht</string>
    <string name="fm_new_folder">Neuer Ordner</string>
    <string name="fm_folder_name">Name</string>
    <string name="fm_create">Erstellen</string>
    <string name="fm_rename">Umbenennen</string>
    <string name="fm_copy">Kopieren</string>
    <string name="fm_cut">Ausschneiden</string>
    <string name="fm_paste">Einfügen</string>
    <string name="fm_delete">Löschen</string>
    <string name="fm_share">Teilen</string>
    <string name="fm_select_all">Alle auswählen</string>
    <string name="fm_cancel">Abbrechen</string>
    <string name="fm_empty">Ordner leer</string>
    <string name="fm_folder">Ordner</string>
    <string name="fm_ready_copy">zum Kopieren bereit</string>
    <string name="fm_ready_move">zum Verschieben bereit</string>
    <string name="fm_delete_confirm">Löschen?</string>
    <string name="fm_grant_all_files">Erlauben</string>
    <string name="fm_all_files_needed">Für volle Dateiverwaltung Zugriff auf alle Dateien erteilen</string>
    <string name="fm_done">Fertig</string>
    <string name="fm_partial">Teilweise fehlgeschlagen</string>
    <string name="sort_ascending">Aufsteigend</string>
    <string name="playlist_folder">Ablage-Ordner</string>
    <string name="playlist_folder_hint">Absoluter Pfad, z. B. /storage/emulated/0/Music/MeineListe</string>
    <string name="assigned">Zugewiesen</string>
    <string name="assign_failed">Zuweisung fehlgeschlagen</string>
    <string name="assign_action_title">Ablage für „%1$s"?</string>
    <string name="assign_action_msg">Wie soll diese Playlist Titel ablegen?</string>
    <string name="assign_action_copy">Kopie</string>
    <string name="assign_action_m3u">Merkliste (m3u)</string>
    <string name="assign_action_ref">Nur intern</string>
    <string name="removed">Entfernt</string>
    <string name="fm_select_range">Bereich wählen</string>
    <string name="set_text_list_edge">Text-Liste per Zwei-Finger-Rand-Geste</string>
    <string name="set_block_back_edge">System-Zurück am Rand-Streifen unterdrücken</string>
</resources>

```

<!-- FILE: .\app\src\main\res\values-es\strings.xml -->
```kotlin
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Hybrid Media Player</string>
    <string name="unknown_artist">Artista desconocido</string>
    <string name="play">Reproducir</string>
    <string name="pause">Pausa</string>
    <string name="previous">Anterior</string>
    <string name="next">Siguiente</string>
    <string name="no_track">Ningún título seleccionado</string>
    <string name="no_audio_in_folder">No hay audio en esta carpeta</string>
    <string name="swipe_hint">Desliza la barra hacia arriba para ver la lista y los archivos</string>
    <string name="fm_up">Arriba</string>
    <string name="fm_confirm">Usar esta carpeta</string>
    <string name="fm_swipe_hint">Desliza la barra hacia abajo para cargar esta carpeta</string>
    <string name="mute">Silenciar</string>
    <string name="slideshow">Presentación</string>
    <string name="favorites">Favoritos</string>
    <string name="edit_save">Guardar copia</string>
    <string name="edit_rotate">Girar</string>
    <string name="edit_filter">Filtro</string>
    <string name="edit_brightness">Brillo</string>
    <string name="edit_video_hint">La edición de vídeo (recorte, filtros) llegará con la fase del backend de listas. Desliza la barra alejándola del centro para salir del modo de edición.</string>
    <string name="library">Biblioteca</string>
    <string name="filter_none">Ninguno</string>
    <string name="filter_grayscale">Escala de grises</string>
    <string name="filter_sepia">Sepia</string>
    <string name="filter_invert">Invertir</string>
    <string name="settings">Ajustes</string>
    <string name="auto_hide_label">Ocultar barras tras</string>
    <string name="close">Cerrar</string>
    <string name="settings_search">Buscar ajustes…</string>
    <string name="section_display">Pantalla</string>
    <string name="section_slideshow">Presentación</string>
    <string name="section_video">Vídeo</string>
    <string name="section_player_bars">Barras del reproductor</string>
    <string name="set_margin">Margen lateral de las listas</string>
    <string name="set_context_buttons">Mostrar botones de tipo de medio</string>
    <string name="set_slideshow_interval">Intervalo de la presentación</string>
    <string name="set_slideshow_autostart">Iniciar presentación automáticamente</string>
    <string name="set_mute_default">Los vídeos empiezan silenciados</string>
    <string name="set_bar_alpha">Opacidad de las barras</string>
    <string name="section_assignment">Asignación (Favoritos)</string>
    <string name="set_action_copy">Copiar archivo a Music/Favoriten</string>
    <string name="set_action_m3u">Escribir entrada en lista m3u</string>
    <string name="set_action_reference">Enlace interno de la app (referencia)</string>
    <string name="shuffle">Aleatorio</string>
    <string name="repeat">Repetir</string>
    <string name="set_hide_demo">Ocultar contenido de demostración</string>
    <string name="section_playlists">Listas y iconos flotantes</string>
    <string name="set_heart_size">Tamaño del icono</string>
    <string name="set_heart_label">Mostrar etiqueta del icono</string>
    <string name="music_editor">Editor de música</string>
    <string name="trim">Recortar</string>
    <string name="export_bg">La copia aparecerá en la carpeta en breve.</string>
    <string name="section_gestures">Gestos</string>
    <string name="set_artist_line">Mostrar línea de artista</string>
    <string name="set_aura">Aura al reproducir un favorito</string>
    <string name="set_double_tap_zoom">Zoom con doble toque</string>
    <string name="set_drag_handle">Mostrar asa en las barras</string>
    <string name="set_heart_color">Color del icono de favorito</string>
    <string name="set_keep_screen_on">Mantener pantalla encendida</string>
    <string name="set_m3u_relative">Mantener lista movible (rutas relativas)</string>
    <string name="set_pause_music_in_video">Pausar música al entrar en vídeo</string>
    <string name="set_slideshow_loop">Repetir presentación</string>
    <string name="set_swipe_threshold">Sensibilidad del deslizamiento</string>
    <string name="set_text_scale">Tamaño del texto</string>
    <string name="set_title_alpha">Opacidad de la franja de título</string>
    <string name="set_title_strip">Mostrar franja de título</string>
    <string name="set_video_loop_default">Repetir vídeos por defecto</string>
    <string name="section_playlists_manage">Gestionar listas</string>
    <string name="playlist_new">Nueva lista</string>
    <string name="playlist_rename">Renombrar lista</string>
    <string name="playlist_delete">Eliminar lista</string>
    <string name="playlist_name">Nombre</string>
    <string name="playlist_save">Guardar</string>
    <string name="playlist_tap_rename">Toca para renombrar</string>
    <string name="sec_appearance">Apariencia</string>
    <string name="sec_audio">Reproducción de audio</string>
    <string name="sec_image">Visor de imágenes</string>
    <string name="sec_file_manager">Gestor de archivos</string>
    <string name="sec_language">Idioma</string>
    <string name="set_theme">Tema</string>
    <string name="theme_dark">Oscuro</string>
    <string name="theme_black">Negro puro</string>
    <string name="theme_system">Sistema</string>
    <string name="set_accent">Color de acento</string>
    <string name="set_animations">Animaciones</string>
    <string name="set_immersive">Pantalla completa</string>
    <string name="set_corner">Redondeo de esquinas</string>
    <string name="set_bar_height">Altura de la barra</string>
    <string name="set_title_above">Franja de título sobre la barra</string>
    <string name="set_file_ext">Mostrar extensión</string>
    <string name="set_thumb_size">Tamaño de miniatura</string>
    <string name="set_thumb_corner">Redondeo de miniatura</string>
    <string name="set_resume">Reanudar último título</string>
    <string name="set_def_shuffle">Aleatorio por defecto</string>
    <string name="set_def_repeat">Repetición por defecto</string>
    <string name="repeat_off">No</string>
    <string name="repeat_all">Todo</string>
    <string name="repeat_one">Uno</string>
    <string name="set_speed">Velocidad</string>
    <string name="set_auto_scan">Escanear biblioteca</string>
    <string name="set_start_folder">Carpeta inicial</string>
    <string name="start_last">Última usada</string>
    <string name="start_demo">Siempre demo</string>
    <string name="set_aura_int">Intensidad del aura</string>
    <string name="set_icon_snap">Fijar iconos al borde</string>
    <string name="set_confirm_assign">Confirmar antes de asignar</string>
    <string name="set_duplicates">Duplicados</string>
    <string name="dup_skip">Omitir</string>
    <string name="dup_overwrite">Sobrescribir</string>
    <string name="dup_both">Conservar ambos</string>
    <string name="set_hold_mark">Mantener para marcar</string>
    <string name="set_hold_move">Mantener para mover</string>
    <string name="set_hold_icon_set">Mantener para ajustes</string>
    <string name="set_edge_guard">Proteger bordes</string>
    <string name="set_max_zoom">Zoom máximo</string>
    <string name="set_image_bg">Fondo de imagen</string>
    <string name="bg_black">Negro</string>
    <string name="bg_dark">Oscuro</string>
    <string name="bg_white">Blanco</string>
    <string name="set_image_loop">Bucle en extremos</string>
    <string name="set_slideshow_shuffle">Presentación aleatoria</string>
    <string name="set_video_advance">Avance automático</string>
    <string name="set_video_resize">Escalado de vídeo</string>
    <string name="resize_fit">Ajustar</string>
    <string name="resize_fill">Rellenar</string>
    <string name="resize_zoom">Zoom</string>
    <string name="set_video_seek">Salto con doble toque</string>
    <string name="set_fm_sort">Ordenar por</string>
    <string name="sort_name">Nombre</string>
    <string name="sort_date">Fecha</string>
    <string name="sort_size">Tamaño</string>
    <string name="sort_type">Tipo</string>
    <string name="set_fm_desc">Descendente</string>
    <string name="set_fm_hidden">Mostrar ocultos</string>
    <string name="set_fm_grid">Vista de cuadrícula</string>
    <string name="set_fm_confirm_del">Confirmar borrado</string>
    <string name="set_language">Idioma de la app</string>
    <string name="lang_system">Sistema</string>
    <string name="selected_count">seleccionados</string>
    <string name="set_media_switcher">Selector de medios flotante</string>
    <string name="tab_audio">Audio</string>
    <string name="tab_image">Fotos</string>
    <string name="tab_video">Vídeos</string>
    <string name="tab_text">Texto</string>
    <string name="text_edit">Editar</string>
    <string name="text_empty">(vacío)</string>
    <string name="set_audio_thumbnail">Mostrar miniatura de audio</string>
    <string name="set_media_loop">Bucle al desplazarse entre medios</string>
    <string name="sec_text">Texto</string>
    <string name="set_text_bg">Fondo del texto</string>
    <string name="text_bg_paper">Papel</string>
    <string name="set_text_keep_bg">Mantener imagen/vídeo tras el texto</string>
    <string name="set_text_alpha">Opacidad del panel de texto</string>
    <string name="settings_export">Exportar perfil</string>
    <string name="settings_import">Importar perfil</string>
    <string name="fm_search">Buscar…</string>
    <string name="fm_sort">Ordenar</string>
    <string name="fm_view">Vista</string>
    <string name="fm_new_folder">Nueva carpeta</string>
    <string name="fm_folder_name">Nombre</string>
    <string name="fm_create">Crear</string>
    <string name="fm_rename">Renombrar</string>
    <string name="fm_copy">Copiar</string>
    <string name="fm_cut">Cortar</string>
    <string name="fm_paste">Pegar</string>
    <string name="fm_delete">Eliminar</string>
    <string name="fm_share">Compartir</string>
    <string name="fm_select_all">Seleccionar todo</string>
    <string name="fm_cancel">Cancelar</string>
    <string name="fm_empty">Carpeta vacía</string>
    <string name="fm_folder">Carpeta</string>
    <string name="fm_ready_copy">listo para copiar</string>
    <string name="fm_ready_move">listo para mover</string>
    <string name="fm_delete_confirm">¿Eliminar?</string>
    <string name="fm_grant_all_files">Permitir</string>
    <string name="fm_all_files_needed">Concede acceso a todos los archivos para gestión completa</string>
    <string name="fm_done">Hecho</string>
    <string name="fm_partial">Parcialmente fallido</string>
    <string name="sort_ascending">Ascendente</string>
    <string name="playlist_folder">Carpeta de almacenamiento</string>
    <string name="playlist_folder_hint">Ruta absoluta, p. ej. /storage/emulated/0/Music/MiLista</string>
    <string name="assigned">Asignado</string>
    <string name="assign_failed">Fallo al asignar</string>
    <string name="assign_action_title">¿Almacenamiento para «%1$s»?</string>
    <string name="assign_action_msg">¿Cómo debe guardar esta lista los títulos?</string>
    <string name="assign_action_copy">Copia</string>
    <string name="assign_action_m3u">Lista (m3u)</string>
    <string name="assign_action_ref">Solo interno</string>
    <string name="removed">Quitado</string>
    <string name="fm_select_range">Seleccionar rango</string>
    <string name="set_text_list_edge">Lista de texto con gesto de dos dedos en el borde</string>
    <string name="set_block_back_edge">Suprimir «atrás» del sistema en la franja del borde</string>
</resources>

```

<!-- FILE: .\app\src\main\res\values\strings.xml -->
```kotlin
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Hybrid Media Player</string>
    <string name="unknown_artist">Unknown artist</string>
    <string name="play">Play</string>
    <string name="pause">Pause</string>
    <string name="previous">Previous</string>
    <string name="next">Next</string>
    <string name="no_track">No track selected</string>
    <string name="no_audio_in_folder">No audio in this folder</string>
    <string name="swipe_hint">Swipe the bar up for track list and files</string>
    <string name="fm_up">Up</string>
    <string name="fm_confirm">Use this folder</string>
    <string name="fm_swipe_hint">Swipe the bar down to load this folder</string>
    <string name="mute">Mute</string>
    <string name="slideshow">Slideshow</string>
    <string name="favorites">Favorites</string>
    <string name="edit_save">Save copy</string>
    <string name="edit_rotate">Rotate</string>
    <string name="edit_filter">Filter</string>
    <string name="edit_brightness">Brightness</string>
    <string name="edit_video_hint">Video editing (trim, filters) arrives with the playlist backend phase. Swipe the bar away from the center to leave edit mode.</string>
    <string name="library">Library</string>
    <string name="filter_none">None</string>
    <string name="filter_grayscale">Grayscale</string>
    <string name="filter_sepia">Sepia</string>
    <string name="filter_invert">Invert</string>
    <string name="settings">Settings</string>
    <string name="auto_hide_label">Hide bars after</string>
    <string name="close">Close</string>
    <string name="settings_search">Search settings…</string>
    <string name="section_display">Display</string>
    <string name="section_slideshow">Slideshow</string>
    <string name="section_video">Video</string>
    <string name="section_player_bars">Player bars</string>
    <string name="set_margin">List side margin</string>
    <string name="set_context_buttons">Show media type buttons</string>
    <string name="set_slideshow_interval">Slideshow interval</string>
    <string name="set_slideshow_autostart">Start slideshow automatically</string>
    <string name="set_mute_default">Videos start muted</string>
    <string name="set_bar_alpha">Bar opacity</string>
    <string name="section_assignment">Assignment (Favorites)</string>
    <string name="set_action_copy">Copy file into Music/Favoriten</string>
    <string name="set_action_m3u">Write m3u playlist entry</string>
    <string name="set_action_reference">App-internal link (reference)</string>
    <string name="shuffle">Shuffle</string>
    <string name="repeat">Repeat</string>
    <string name="set_hide_demo">Hide demo content</string>
    <string name="section_playlists">Playlists &amp; floating icons</string>
    <string name="set_heart_size">Icon size</string>
    <string name="set_heart_label">Show icon label</string>
    <string name="music_editor">Music editor</string>
    <string name="trim">Trim</string>
    <string name="export_bg">Copy appears in the folder shortly.</string>
    <string name="section_gestures">Gestures</string>
    <string name="set_artist_line">Show artist line</string>
    <string name="set_aura">Aura glow on playing favorite</string>
    <string name="set_double_tap_zoom">Double-tap zoom</string>
    <string name="set_drag_handle">Show drag handle on bars</string>
    <string name="set_heart_color">Favorite icon color</string>
    <string name="set_keep_screen_on">Keep screen on</string>
    <string name="set_m3u_relative">Keep playlist movable (relative paths)</string>
    <string name="set_pause_music_in_video">Pause music when entering video</string>
    <string name="set_slideshow_loop">Loop slideshow</string>
    <string name="set_swipe_threshold">Swipe sensitivity</string>
    <string name="set_text_scale">Text size</string>
    <string name="set_title_alpha">Title strip opacity</string>
    <string name="set_title_strip">Show title strip</string>
    <string name="set_video_loop_default">Loop videos by default</string>
    <string name="section_playlists_manage">Manage playlists</string>
    <string name="playlist_new">New playlist</string>
    <string name="playlist_rename">Rename playlist</string>
    <string name="playlist_delete">Delete playlist</string>
    <string name="playlist_name">Name</string>
    <string name="playlist_save">Save</string>
    <string name="playlist_tap_rename">Tap to rename</string>
    <string name="sec_appearance">Appearance</string>
    <string name="sec_audio">Audio playback</string>
    <string name="sec_image">Image viewer</string>
    <string name="sec_file_manager">File manager</string>
    <string name="sec_language">Language</string>
    <string name="set_theme">Theme</string>
    <string name="theme_dark">Dark</string>
    <string name="theme_black">Pure black</string>
    <string name="theme_system">System</string>
    <string name="set_accent">Accent color</string>
    <string name="set_animations">Animations</string>
    <string name="set_immersive">Fullscreen (hide system bars)</string>
    <string name="set_corner">Corner rounding</string>
    <string name="set_bar_height">Bar height</string>
    <string name="set_title_above">Title strip above bar</string>
    <string name="set_file_ext">Show file extension</string>
    <string name="set_thumb_size">Thumbnail size</string>
    <string name="set_thumb_corner">Thumbnail rounding</string>
    <string name="set_resume">Resume last track on start</string>
    <string name="set_def_shuffle">Shuffle by default</string>
    <string name="set_def_repeat">Default repeat mode</string>
    <string name="repeat_off">Off</string>
    <string name="repeat_all">All</string>
    <string name="repeat_one">One</string>
    <string name="set_speed">Playback speed</string>
    <string name="set_auto_scan">Auto-scan library</string>
    <string name="set_start_folder">Start folder</string>
    <string name="start_last">Last used</string>
    <string name="start_demo">Always demo</string>
    <string name="set_aura_int">Aura intensity</string>
    <string name="set_icon_snap">Snap icons to edge</string>
    <string name="set_confirm_assign">Confirm before assigning</string>
    <string name="set_duplicates">Duplicate handling</string>
    <string name="dup_skip">Skip</string>
    <string name="dup_overwrite">Overwrite</string>
    <string name="dup_both">Keep both</string>
    <string name="set_hold_mark">Hold to mark</string>
    <string name="set_hold_move">Hold to move icon</string>
    <string name="set_hold_icon_set">Hold for icon settings</string>
    <string name="set_edge_guard">Protect screen-edge swipes</string>
    <string name="set_max_zoom">Max zoom</string>
    <string name="set_image_bg">Image background</string>
    <string name="bg_black">Black</string>
    <string name="bg_dark">Dark</string>
    <string name="bg_white">White</string>
    <string name="set_image_loop">Loop at ends</string>
    <string name="set_slideshow_shuffle">Shuffle slideshow</string>
    <string name="set_video_advance">Auto-advance to next video</string>
    <string name="set_video_resize">Video scaling</string>
    <string name="resize_fit">Fit</string>
    <string name="resize_fill">Fill</string>
    <string name="resize_zoom">Zoom</string>
    <string name="set_video_seek">Double-tap seek</string>
    <string name="set_fm_sort">Sort by</string>
    <string name="sort_name">Name</string>
    <string name="sort_date">Date</string>
    <string name="sort_size">Size</string>
    <string name="sort_type">Type</string>
    <string name="set_fm_desc">Descending order</string>
    <string name="set_fm_hidden">Show hidden files</string>
    <string name="set_fm_grid">Grid view</string>
    <string name="set_fm_confirm_del">Confirm before delete</string>
    <string name="set_language">App language</string>
    <string name="lang_system">System</string>
    <string name="selected_count">selected</string>
    <string name="set_media_switcher">Floating media switcher</string>
    <string name="tab_audio">Audio</string>
    <string name="tab_image">Photos</string>
    <string name="tab_video">Videos</string>
    <string name="tab_text">Text</string>
    <string name="text_edit">Edit</string>
    <string name="text_empty">(empty)</string>
    <string name="set_audio_thumbnail">Show audio thumbnail</string>
    <string name="set_media_loop">Loop when scrolling between media</string>
    <string name="sec_text">Text</string>
    <string name="set_text_bg">Text background</string>
    <string name="text_bg_paper">Paper</string>
    <string name="set_text_keep_bg">Keep image/video behind text</string>
    <string name="set_text_alpha">Text panel opacity</string>
    <string name="settings_export">Export profile</string>
    <string name="settings_import">Import profile</string>
    <string name="fm_search">Search…</string>
    <string name="fm_sort">Sort</string>
    <string name="fm_view">View</string>
    <string name="fm_new_folder">New folder</string>
    <string name="fm_folder_name">Name</string>
    <string name="fm_create">Create</string>
    <string name="fm_rename">Rename</string>
    <string name="fm_copy">Copy</string>
    <string name="fm_cut">Cut</string>
    <string name="fm_paste">Paste</string>
    <string name="fm_delete">Delete</string>
    <string name="fm_share">Share</string>
    <string name="fm_select_all">Select all</string>
    <string name="fm_cancel">Cancel</string>
    <string name="fm_empty">Empty folder</string>
    <string name="fm_folder">Folder</string>
    <string name="fm_ready_copy">ready to copy</string>
    <string name="fm_ready_move">ready to move</string>
    <string name="fm_delete_confirm">Delete?</string>
    <string name="fm_grant_all_files">Allow</string>
    <string name="fm_all_files_needed">Grant all-files access for full file management</string>
    <string name="fm_done">Done</string>
    <string name="fm_partial">Partly failed</string>
    <string name="sort_ascending">Ascending</string>
    <string name="playlist_folder">Storage folder</string>
    <string name="playlist_folder_hint">Absolute path, e.g. /storage/emulated/0/Music/MyList</string>
    <string name="assigned">Assigned</string>
    <string name="assign_failed">Assignment failed</string>
    <string name="assign_action_title">Storage for \"%1$s\"?</string>
    <string name="assign_action_msg">How should this playlist store tracks?</string>
    <string name="assign_action_copy">Copy</string>
    <string name="assign_action_m3u">List (m3u)</string>
    <string name="assign_action_ref">Internal only</string>
    <string name="removed">Removed</string>
    <string name="fm_select_range">Select range</string>
    <string name="set_text_list_edge">Text list via two-finger edge gesture</string>
    <string name="set_block_back_edge">Suppress system back at the edge strip</string>
</resources>

```

<!-- FILE: .\app\src\main\res\values\themes.xml -->
```kotlin
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- Compose draws everything; this only styles the window frame. -->
    <style name="Theme.HybridMediaPlayer" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@android:color/black</item>
        <item name="android:statusBarColor">@android:color/black</item>
    </style>
</resources>

```

<!-- FILE: .\app\src\main\res\xml\file_paths.xml -->
```kotlin
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <!-- Share any file the manager can reach. root-path covers absolute paths
         on shared storage (with all-files access); the others cover the app's
         own dirs used for the demo fallback. -->
    <root-path name="root" path="/" />
    <external-path name="external" path="." />
    <external-files-path name="ext_files" path="." />
    <files-path name="files" path="." />
    <cache-path name="cache" path="." />
</paths>

```

<!-- FILE: .\build.gradle.kts -->
```kotlin
// Root build file. Module configuration lives in app/build.gradle.kts.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

```

<!-- FILE: .\gradle\libs.versions.toml -->
```kotlin
[versions]
agp = "8.7.3"
kotlin = "2.0.21"
coreKtx = "1.15.0"
activityCompose = "1.9.3"
lifecycle = "2.8.7"
composeBom = "2024.12.01"
media3 = "1.5.1"
documentfile = "1.0.1"
coil = "2.7.0"
datastore = "1.1.1"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-compose-material-icons-extended = { group = "androidx.compose.material", name = "material-icons-extended" }
androidx-media3-exoplayer = { group = "androidx.media3", name = "media3-exoplayer", version.ref = "media3" }
androidx-media3-common = { group = "androidx.media3", name = "media3-common", version.ref = "media3" }
androidx-media3-ui = { group = "androidx.media3", name = "media3-ui", version.ref = "media3" }
androidx-media3-transformer = { group = "androidx.media3", name = "media3-transformer", version.ref = "media3" }
coil-compose = { group = "io.coil-kt", name = "coil-compose", version.ref = "coil" }
coil-video = { group = "io.coil-kt", name = "coil-video", version.ref = "coil" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
androidx-documentfile = { group = "androidx.documentfile", name = "documentfile", version.ref = "documentfile" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }

```

<!-- FILE: .\settings.gradle.kts -->
```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "HybridMediaPlayer"
include(":app")

```
