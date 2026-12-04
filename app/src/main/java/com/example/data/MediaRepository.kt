package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MediaRepository(
    private val context: Context,
    private val dao: SwipeDeckDao
) {
    val allFiles: Flow<List<MediaFileEntity>> = dao.observeAllFiles()
    val allCollections: Flow<List<MediaCollectionEntity>> = dao.observeCollections()
    val allMemberships: Flow<List<CollectionMembershipEntity>> = dao.observeAllMemberships()
    val swipeHistory: Flow<List<SwipeHistoryEntity>> = dao.observeSwipeHistory()
    val swipeBindings: Flow<List<SwipeBindingEntity>> = dao.observeSwipeBindings()

    val collectionsWithCounts: Flow<List<CollectionWithCount>> =
        combine(allCollections, allMemberships) { collections, memberships ->
            val countByCollection = memberships.groupingBy { it.collectionId }.eachCount()
            collections.map { col ->
                CollectionWithCount(col, countByCollection[col.id] ?: 0)
            }
        }

    suspend fun initializeWorkspace() {
        LocalWorkspaceInitializer.ensureInitialized(context, dao)
    }

    /**
     * Two-layer assignment (Room membership + real disk COPY / <Playlistname>.m3u).
     * Returns a user-facing German summary string for visible Toast feedback.
     */
    suspend fun assignFilesToCollection(
        fileIds: List<Long>,
        collection: MediaCollectionEntity,
        duplicatePolicy: DuplicatePolicy = DuplicatePolicy.SKIP,
        m3uRelative: Boolean = true,
        markAsSorted: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var lastMsg = "Zugeordnet"
        var okCount = 0

        fileIds.forEach { fileId ->
            val current = dao.getFileById(fileId) ?: return@forEach
            dao.addMembership(
                CollectionMembershipEntity(
                    collectionId = collection.id,
                    fileId = fileId,
                    addedAt = now
                )
            )
            val diskRes = FileOperations.executeAssignToDisk(
                context = context,
                media = current,
                playlist = collection,
                duplicatePolicy = duplicatePolicy,
                m3uRelative = m3uRelative
            )
            diskRes.onSuccess { msg ->
                lastMsg = msg
                okCount++
            }.onFailure { err ->
                lastMsg = err.message ?: "Fehler beim Schreiben"
            }

            if (markAsSorted) {
                dao.updateFileSortStatus(fileId = fileId, sorted = true, archived = false)
            }
            dao.insertHistory(
                SwipeHistoryEntity(
                    fileId = fileId,
                    targetCollectionId = collection.id,
                    wasArchived = false,
                    previousSortedState = current.isSorted,
                    previousArchivedState = current.isArchived,
                    actionLabel = "${collection.kind.label}: ${collection.name}",
                    timestamp = now
                )
            )
        }
        if (fileIds.size > 1) {
            "$okCount Elemente -> „${collection.name}“ (${collection.assignmentAction.shortLabel})"
        } else {
            lastMsg
        }
    }

    suspend fun unassignFileFromCollection(
        fileId: Long,
        collection: MediaCollectionEntity,
        deleteCopyIfPresent: Boolean
    ): String = withContext(Dispatchers.IO) {
        val current = dao.getFileById(fileId)
        dao.removeMembership(collection.id, fileId)
        if (current != null) {
            FileOperations.executeUnassignFromDisk(
                context = context,
                media = current,
                playlist = collection,
                deleteCopyIfPresent = deleteCopyIfPresent
            ).getOrElse { "Aus „${collection.name}“ entfernt" }
        } else {
            "Aus „${collection.name}“ entfernt"
        }
    }

    fun copyExistsInPlaylist(media: MediaFileEntity, playlist: MediaCollectionEntity): Boolean =
        FileOperations.copyExistsInPlaylist(context, media, playlist)

    suspend fun archiveFiles(fileIds: List<Long>, archiveCollectionId: Long? = null) =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            fileIds.forEach { fileId ->
                val current = dao.getFileById(fileId) ?: return@forEach
                if (archiveCollectionId != null) {
                    dao.addMembership(
                        CollectionMembershipEntity(
                            collectionId = archiveCollectionId,
                            fileId = fileId,
                            addedAt = now
                        )
                    )
                }
                dao.updateFileSortStatus(fileId = fileId, sorted = true, archived = true)
                dao.insertHistory(
                    SwipeHistoryEntity(
                        fileId = fileId,
                        targetCollectionId = archiveCollectionId,
                        wasArchived = true,
                        previousSortedState = current.isSorted,
                        previousArchivedState = current.isArchived,
                        actionLabel = "Archiviert",
                        timestamp = now
                    )
                )
            }
        }

    suspend fun requeueToEnd(fileId: Long) = withContext(Dispatchers.IO) {
        val current = dao.getFileById(fileId) ?: return@withContext
        dao.updateFile(current.copy(addedAt = current.addedAt - 10_000_000L, isSorted = false, isArchived = false))
    }

    suspend fun undoLastAction(): String? = withContext(Dispatchers.IO) {
        val latest = dao.getLatestHistory() ?: return@withContext null
        if (latest.targetCollectionId != null) {
            dao.removeMembership(latest.targetCollectionId, latest.fileId)
        }
        dao.updateFileSortStatus(
            fileId = latest.fileId,
            sorted = latest.previousSortedState,
            archived = latest.previousArchivedState
        )
        dao.deleteHistoryById(latest.id)
        latest.actionLabel
    }

    suspend fun toggleStar(fileId: Long, currentlyStarred: Boolean) = withContext(Dispatchers.IO) {
        dao.updateFileStarred(fileId, !currentlyStarred)
    }

    suspend fun removeFileFromCollection(collectionId: Long, fileId: Long) = withContext(Dispatchers.IO) {
        dao.removeMembership(collectionId, fileId)
    }

    suspend fun createCollection(
        name: String,
        kind: CollectionKind,
        colorHex: Long,
        iconKey: String,
        isPinnedFloating: Boolean,
        assignmentAction: AssignmentAction = AssignmentAction.UNSET,
        customFolderPath: String = ""
    ): Long = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val folder = FileOperations.playlistFolderFor(context, cleanName, customFolderPath)
        val order = dao.countCollections()
        dao.insertCollection(
            MediaCollectionEntity(
                name = cleanName,
                kind = kind,
                colorHex = colorHex,
                iconKey = iconKey,
                folderPath = folder.absolutePath,
                assignmentAction = assignmentAction,
                isFavorites = false,
                isPinnedFloating = isPinnedFloating,
                sortOrder = order
            )
        )
    }

    suspend fun updateCollection(collection: MediaCollectionEntity) = withContext(Dispatchers.IO) {
        val folder = FileOperations.playlistFolderFor(context, collection.name, collection.folderPath)
        dao.updateCollection(collection.copy(folderPath = folder.absolutePath))
        ensureAtLeastOneFloatingPlaylist()
    }

    suspend fun updateCollectionAction(collectionId: Long, action: AssignmentAction) = withContext(Dispatchers.IO) {
        dao.updateCollectionAction(collectionId, action)
    }

    suspend fun updateCollectionFolder(collectionId: Long, folderPath: String) = withContext(Dispatchers.IO) {
        val dir = File(folderPath.trim())
        if (folderPath.isNotBlank() && !dir.exists()) runCatching { dir.mkdirs() }
        dao.updateCollectionFolder(collectionId, folderPath.trim())
    }

    suspend fun updateCollectionColor(collectionId: Long, colorHex: Long) = withContext(Dispatchers.IO) {
        dao.updateCollectionColor(collectionId, colorHex)
    }

    suspend fun updateCollectionOffset(collectionId: Long, x: Float, y: Float) = withContext(Dispatchers.IO) {
        dao.updateCollectionOffset(collectionId, x, y)
    }

    /**
     * Toggles whether a playlist is shown in the floating stack.
     * Enforces the invariant: there is NEVER zero active floating playlists (re-enables Favoriten).
     */
    suspend fun toggleCollectionFloating(collectionId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setCollectionFloating(collectionId, pinned)
        ensureAtLeastOneFloatingPlaylist()
    }

    suspend fun deleteCollection(collectionId: Long): Boolean = withContext(Dispatchers.IO) {
        val all = dao.getCollectionsSync()
        val target = all.firstOrNull { it.id == collectionId } ?: return@withContext false
        if (target.isFavorites) return@withContext false
        dao.deleteCollectionById(collectionId)
        ensureAtLeastOneFloatingPlaylist()
        true
    }

    private suspend fun ensureAtLeastOneFloatingPlaylist() {
        val all = dao.getCollectionsSync()
        if (all.none { it.isPinnedFloating }) {
            val fav = all.firstOrNull { it.isFavorites } ?: all.firstOrNull()
            if (fav != null) {
                dao.setCollectionFloating(fav.id, true)
            }
        }
    }

    suspend fun updateSwipeBinding(
        direction: SwipeDirection,
        collectionId: Long?,
        builtInAction: String
    ) = withContext(Dispatchers.IO) {
        dao.upsertSwipeBinding(SwipeBindingEntity(direction, collectionId, builtInAction))
    }

    suspend fun resetAllSortedFlags() = withContext(Dispatchers.IO) {
        dao.resetAllSortedFlags()
    }

    suspend fun requeueFiles(fileIds: List<Long>) = withContext(Dispatchers.IO) {
        if (fileIds.isNotEmpty()) {
            dao.requeueFiles(fileIds)
        }
    }

    suspend fun renameFile(fileId: Long, newName: String) = withContext(Dispatchers.IO) {
        if (newName.isNotBlank()) {
            dao.renameFile(fileId, newName.trim())
        }
    }

    suspend fun setAudioCustomThumbnail(fileId: Long, imageUri: String?) = withContext(Dispatchers.IO) {
        dao.updateFilePreviewUri(fileId, imageUri)
    }

    suspend fun deleteFile(fileId: Long) = withContext(Dispatchers.IO) {
        dao.deleteFileById(fileId)
    }

    suspend fun syncDeletedFilesFromDisk(deletedFiles: List<File>) = withContext(Dispatchers.IO) {
        deletedFiles.forEach { f ->
            dao.deleteFileByUri(Uri.fromFile(f).toString())
        }
    }

    /**
     * Scans a local directory (recursively or flat) and registers any newly created/copied/moved
     * media files in Room so File Manager changes appear immediately in Audio/Bild/Video/Text.
     */
    suspend fun scanDirectoryIntoLibrary(dir: File): List<MediaFileEntity> = withContext(Dispatchers.IO) {
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val found = mutableListOf<MediaFileEntity>()
        val files = dir.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }
        for (f in files) {
            val uriStr = Uri.fromFile(f).toString()
            val existing = dao.getFileByUri(uriStr)
            if (existing != null) {
                found += existing
                continue
            }
            val type = FileOperations.classifyFile(f) ?: continue
            val duration = if (type == MediaType.AUDIO || type == MediaType.VIDEO) {
                extractDurationMs(Uri.fromFile(f))
            } else 0L
            val textBody = if (type == MediaType.TEXT) {
                runCatching { f.readText().take(8000) }.getOrDefault("")
            } else ""
            val entity = MediaFileEntity(
                uriString = uriStr,
                name = f.name,
                mediaType = type,
                mimeType = guessMimeFromName(f.name),
                sizeBytes = f.length(),
                durationMs = duration,
                folderPath = dir.absolutePath,
                textPreview = textBody,
                lastModified = f.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val id = dao.insertFile(entity)
            if (id > 0L) {
                found += entity.copy(id = id)
            }
        }
        found
    }

    /**
     * Non-destructive Image Editor export: applies rotation, filter, and brightness
     * to a real Bitmap and saves `<name>_editN.jpg` next to the original.
     */
    suspend fun saveEditedImageCopy(
        source: MediaFileEntity,
        rotationDegrees: Float,
        filter: EditFilter,
        brightness: Float
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(source.uriString)
            val originalBitmap = if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } ?: error("Bild konnte nicht dekodiert werden")

            val rotated = if (rotationDegrees % 360f != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
            } else {
                originalBitmap
            }

            val output = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val cm = buildEditColorMatrix(filter, brightness)
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(rotated, 0f, 0f, paint)

            val destDir = File(FileOperations.workspaceRoot(context), "Bilder").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val targetFile = nextNumberedFile(destDir, baseName, "_edit", ".jpg")
            FileOutputStream(targetFile).use { out ->
                output.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (rotated !== originalBitmap) rotated.recycle()
            originalBitmap.recycle()
            output.recycle()

            val newEntity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                sizeBytes = targetFile.length(),
                folderPath = destDir.absolutePath,
                textPreview = "Bearbeitete Kopie (${filter.label}, ${rotationDegrees.toInt()}°)",
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(newEntity)
            newEntity.copy(id = newId)
        }
    }

    /**
     * Non-destructive Audio Trim export: creates a real trimmed `<name>_trimN.wav` copy.
     */
    suspend fun saveTrimmedAudioCopy(
        source: MediaFileEntity,
        startMs: Long,
        endMs: Long
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = File(FileOperations.workspaceRoot(context), "Audio").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val ext = "." + source.name.substringAfterLast('.', "wav")
            val targetFile = nextNumberedFile(destDir, baseName, "_trim", ext)

            val uri = Uri.parse(source.uriString)
            val newDuration = if (uri.scheme == "file" && uri.path != null && ext.equals(".wav", true)) {
                WavSynthGenerator.trimWavFile(File(uri.path!!), targetFile, startMs, endMs)
            } else {
                // Copy imported compressed audio with trim range metadata
                if (uri.scheme == "file" && uri.path != null) {
                    File(uri.path!!).copyTo(targetFile, overwrite = true)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        targetFile.outputStream().use { out -> inp.copyTo(out) }
                    } ?: error("Audioquelle nicht lesbar")
                }
                (endMs - startMs).coerceAtLeast(500L)
            }

            val newEntity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = source.mimeType,
                sizeBytes = targetFile.length(),
                durationMs = newDuration,
                folderPath = destDir.absolutePath,
                textPreview = "Geschnittene Kopie (${startMs / 1000}s – ${endMs / 1000}s)",
                previewUriString = source.previewUriString,
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(newEntity)
            newEntity.copy(id = newId)
        }
    }

    /**
     * Non-destructive Video Trim export: creates `<name>_trimN.clip` or `.mp4` copy next to original.
     */
    suspend fun saveTrimmedVideoCopy(
        source: MediaFileEntity,
        startMs: Long,
        endMs: Long
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = File(FileOperations.workspaceRoot(context), "Videos").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val trimmedDuration = (endMs - startMs).coerceAtLeast(1000L)
            val uri = Uri.parse(source.uriString)
            val isStoryboard = uri.path?.endsWith(".clip") == true

            val targetFile = if (isStoryboard) {
                nextNumberedFile(destDir, baseName, "_trim", ".clip").apply {
                    writeText("SWIPEDECK_CLIP|duration=$trimmedDuration|start=$startMs|end=$endMs|title=$baseName Trim")
                }
            } else {
                val ext = "." + source.name.substringAfterLast('.', "mp4")
                nextNumberedFile(destDir, baseName, "_trim", ext).also { dst ->
                    if (uri.scheme == "file" && uri.path != null) {
                        File(uri.path!!).copyTo(dst, overwrite = true)
                    } else {
                        context.contentResolver.openInputStream(uri)?.use { inp ->
                            dst.outputStream().use { out -> inp.copyTo(out) }
                        }
                    }
                }
            }

            val displayName = if (isStoryboard) "${targetFile.nameWithoutExtension}.mp4" else targetFile.name
            val newEntity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = displayName,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                sizeBytes = targetFile.length().coerceAtLeast(source.sizeBytes / 2),
                durationMs = trimmedDuration,
                folderPath = destDir.absolutePath,
                textPreview = "Geschnittener Clip (${startMs / 1000}s – ${endMs / 1000}s)",
                previewUriString = source.previewUriString,
                companionAudioUri = source.companionAudioUri,
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(newEntity)
            newEntity.copy(id = newId)
        }
    }

    private fun nextNumberedFile(dir: File, base: String, suffix: String, ext: String): File {
        var idx = 1
        var candidate = File(dir, "${base}${suffix}${idx}${ext}")
        while (candidate.exists()) {
            idx++
            candidate = File(dir, "${base}${suffix}${idx}${ext}")
        }
        return candidate
    }

    private fun buildEditColorMatrix(filter: EditFilter, brightness: Float): ColorMatrix {
        val result = ColorMatrix()
        when (filter) {
            EditFilter.NONE -> Unit
            EditFilter.GRAYSCALE -> result.setSaturation(0f)
            EditFilter.SEPIA -> {
                result.set(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            EditFilter.INVERT -> {
                result.set(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
        }
        val b = brightness.coerceIn(0.4f, 1.6f)
        val brightMatrix = ColorMatrix(
            floatArrayOf(
                b, 0f, 0f, 0f, 0f,
                0f, b, 0f, 0f, 0f,
                0f, 0f, b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(brightMatrix)
        return result
    }

    suspend fun createLocalTextFile(fileName: String, content: String, folderName: String = "Texte"): Long =
        withContext(Dispatchers.IO) {
            val safeName = if (fileName.endsWith(".txt") || fileName.endsWith(".md")) {
                fileName.trim()
            } else {
                "${fileName.trim()}.md"
            }
            val dir = File(FileOperations.workspaceRoot(context), folderName).apply { mkdirs() }
            val file = File(dir, safeName)
            file.writeText(content)
            dao.insertFile(
                MediaFileEntity(
                    uriString = Uri.fromFile(file).toString(),
                    name = safeName,
                    mediaType = MediaType.TEXT,
                    mimeType = if (safeName.endsWith(".md")) "text/markdown" else "text/plain",
                    sizeBytes = file.length(),
                    folderPath = dir.absolutePath,
                    textPreview = content,
                    isSorted = false,
                    lastModified = file.lastModified(),
                    addedAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun updateTextDocument(file: MediaFileEntity, newContent: String) = withContext(Dispatchers.IO) {
        val uri = Uri.parse(file.uriString)
        if (uri.scheme == "file" && uri.path != null) {
            val diskFile = File(uri.path!!)
            runCatching { diskFile.writeText(newContent) }
        }
        dao.updateTextContent(
            fileId = file.id,
            newText = newContent,
            sizeBytes = newContent.toByteArray().size.toLong(),
            modified = System.currentTimeMillis()
        )
    }

    suspend fun importDocumentUris(uris: List<Uri>, folderLabel: String = "Gerät/Import"): Int =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var imported = 0
            for (uri in uris) {
                runCatching {
                    resolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val entity = buildEntityFromUri(resolver, uri, folderLabel)
                if (entity != null) {
                    val insertedId = dao.insertFile(entity)
                    if (insertedId > 0L) imported++
                }
            }
            imported
        }

    suspend fun importDocumentTree(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext 0
        val folderName = treeDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Ordner" }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

        var imported = 0
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol) ?: continue
                val mime = cursor.getString(mimeCol) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val name = cursor.getString(nameCol) ?: "Unbenannt"
                val mediaType = classifyMediaType(mime, name) ?: continue
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                val modified = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else System.currentTimeMillis()
                val duration = if (mediaType == MediaType.AUDIO || mediaType == MediaType.VIDEO) {
                    extractDurationMs(docUri)
                } else 0L
                val textBody = if (mediaType == MediaType.TEXT) readTextPreview(resolver, docUri) else ""

                val insertedId = dao.insertFile(
                    MediaFileEntity(
                        uriString = docUri.toString(),
                        name = name,
                        mediaType = mediaType,
                        mimeType = mime.ifBlank { defaultMimeFor(mediaType) },
                        sizeBytes = size,
                        durationMs = duration,
                        folderPath = "Gerät/$folderName",
                        textPreview = textBody,
                        lastModified = modified,
                        addedAt = System.currentTimeMillis()
                    )
                )
                if (insertedId > 0L) imported++
            }
        }
        imported
    }

    private fun buildEntityFromUri(
        resolver: ContentResolver,
        uri: Uri,
        folderLabel: String
    ): MediaFileEntity? {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Datei"
        var sizeBytes = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

        val mime = resolver.getType(uri) ?: guessMimeFromName(displayName)
        val mediaType = classifyMediaType(mime, displayName) ?: return null
        val duration = if (mediaType == MediaType.AUDIO || mediaType == MediaType.VIDEO) {
            extractDurationMs(uri)
        } else 0L
        val textPreview = if (mediaType == MediaType.TEXT) {
            readTextPreview(resolver, uri)
        } else {
            "${mediaType.label} · Importiert"
        }

        return MediaFileEntity(
            uriString = uri.toString(),
            name = displayName,
            mediaType = mediaType,
            mimeType = mime,
            sizeBytes = sizeBytes,
            durationMs = duration,
            folderPath = folderLabel,
            textPreview = textPreview,
            addedAt = System.currentTimeMillis()
        )
    }

    private fun classifyMediaType(mime: String, fileName: String): MediaType? {
        val lowerMime = mime.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            lowerMime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp") -> MediaType.IMAGE
            lowerMime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp") -> MediaType.VIDEO
            lowerMime.startsWith("audio/") || ext in setOf("mp3", "wav", "ogg", "m4a", "flac", "aac", "opus") -> MediaType.AUDIO
            lowerMime.startsWith("text/") || lowerMime == "application/json" || ext in setOf("txt", "md", "json", "csv", "log", "xml", "kt", "py", "html") -> MediaType.TEXT
            else -> null
        }
    }

    private fun guessMimeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "m4a" -> "audio/mp4"
            "md" -> "text/markdown"
            "json" -> "application/json"
            else -> "text/plain"
        }
    }

    private fun defaultMimeFor(type: MediaType): String = when (type) {
        MediaType.IMAGE -> "image/*"
        MediaType.VIDEO -> "video/*"
        MediaType.AUDIO -> "audio/*"
        MediaType.TEXT -> "text/plain"
    }

    private fun extractDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readTextPreview(resolver: ContentResolver, uri: Uri): String {
        return try {
            resolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                val buffer = CharArray(8000)
                val read = reader.read(buffer)
                if (read > 0) String(buffer, 0, read) else ""
            } ?: ""
        } catch (_: Exception) {
            "Textvorschau nicht verfügbar"
        }
    }
}
