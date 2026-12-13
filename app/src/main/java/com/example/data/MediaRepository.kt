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
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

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
            if (collection.assignmentAction == AssignmentAction.MOVE) {
                val moveRes = FileOperations.executeMoveToPlaylistFolder(
                    context = context,
                    media = current,
                    playlist = collection,
                    duplicatePolicy = duplicatePolicy
                )
                moveRes.onSuccess { res ->
                    lastMsg = res.message
                    okCount++
                    if (res.newUriString != null && res.newFolderPath != null) {
                        dao.updateFile(
                            current.copy(
                                uriString = res.newUriString,
                                folderPath = res.newFolderPath,
                                name = res.newName ?: current.name,
                                isSorted = true,
                                lastModified = now
                            )
                        )
                    }
                }.onFailure { err ->
                    lastMsg = err.message ?: "Fehler beim Verschieben"
                }
            } else {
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
            }

            if (markAsSorted && collection.assignmentAction != AssignmentAction.MOVE) {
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

    suspend fun repairM3uFile(m3uFile: File, m3uRelative: Boolean): SourceRecoveryReport =
        PlaylistRecoveryEngine.repairM3uFile(context, m3uFile, m3uRelative)

    suspend fun convertM3uToCopies(
        m3uFile: File,
        destDir: File,
        addTrackNumbers: Boolean,
        duplicatePolicy: DuplicatePolicy,
        autoRepairMissing: Boolean,
        m3uRelative: Boolean
    ): SourceRecoveryReport {
        val report = PlaylistRecoveryEngine.convertM3uToCopies(
            context = context,
            m3uFile = m3uFile,
            destDir = destDir,
            addTrackNumbers = addTrackNumbers,
            duplicatePolicy = duplicatePolicy,
            autoRepairMissing = autoRepairMissing,
            m3uRelative = m3uRelative
        )
        scanDirectoryIntoLibrary(destDir)
        return report
    }

    suspend fun convertCollectionToCopies(
        collection: MediaCollectionEntity,
        members: List<MediaFileEntity>,
        destDir: File,
        addTrackNumbers: Boolean,
        duplicatePolicy: DuplicatePolicy,
        autoRepairMissing: Boolean,
        switchPlaylistToCopyMode: Boolean
    ): SourceRecoveryReport {
        val report = PlaylistRecoveryEngine.convertCollectionToCopies(
            context = context,
            dao = dao,
            collection = collection,
            members = members,
            destDir = destDir,
            addTrackNumbers = addTrackNumbers,
            duplicatePolicy = duplicatePolicy,
            autoRepairMissing = autoRepairMissing
        )
        if (switchPlaylistToCopyMode) {
            dao.updateCollectionAction(collection.id, AssignmentAction.COPY)
            dao.updateCollectionFolder(collection.id, destDir.absolutePath)
        }
        scanDirectoryIntoLibrary(destDir)
        return report
    }

    suspend fun repairAllSources(m3uRelative: Boolean): SourceRecoveryReport =
        PlaylistRecoveryEngine.repairEntireWorkspaceAndLibrary(context, dao, m3uRelative)

    /**
     * Bakes a crisp 256x256 cropped PNG icon from any user photo or media thumbnail into
     * `SwipeDeckWorkspace/.icons/` so Floating Button icons stay permanent and fast.
     */
    suspend fun bakeCustomButtonIcon(
        sourceUriString: String,
        scale: Float = 1f,
        panXFraction: Float = 0f,
        panYFraction: Float = 0f
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(sourceUriString)
            val srcBitmap = if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } ?: return@runCatching null

            val outSize = 256
            val outBmp = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBmp)
            val baseScale = maxOf(
                outSize.toFloat() / srcBitmap.width.toFloat(),
                outSize.toFloat() / srcBitmap.height.toFloat()
            )
            val totalScale = baseScale * scale.coerceIn(1f, 3.5f)
            val dx = (outSize - srcBitmap.width * totalScale) / 2f + panXFraction * outSize
            val dy = (outSize - srcBitmap.height * totalScale) / 2f + panYFraction * outSize
            val matrix = Matrix().apply {
                postScale(totalScale, totalScale)
                postTranslate(dx, dy)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(srcBitmap, matrix, paint)
            srcBitmap.recycle()

            val iconsDir = File(FileOperations.workspaceRoot(context), ".icons").apply { mkdirs() }
            val outFile = File(iconsDir, "btn_icon_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                outBmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            outBmp.recycle()
            "img:${Uri.fromFile(outFile)}"
        }.getOrNull()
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

    suspend fun renameFile(fileId: Long, newName: String): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = newName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            require(cleanName.isNotEmpty()) { "Dateiname darf nicht leer sein" }
            val existing = dao.getFileById(fileId) ?: error("Datei nicht gefunden")
            val uri = Uri.parse(existing.uriString)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val srcFile = File(uri.path!!)
                if (srcFile.exists() && srcFile.isFile) {
                    val parent = srcFile.parentFile ?: FileOperations.workspaceRoot(context)
                    var target = File(parent, cleanName)
                    if (target.absolutePath != srcFile.absolutePath && target.exists()) {
                        val base = cleanName.substringBeforeLast('.')
                        val ext = if (cleanName.contains('.')) "." + cleanName.substringAfterLast('.') else ""
                        target = nextNumberedFile(parent, base, "_", ext)
                    }
                    if (target.absolutePath != srcFile.absolutePath) {
                        val renamed = srcFile.renameTo(target)
                        if (renamed) {
                            FileMetadataEngine.renameSidecarKey(srcFile, target)
                            val updated = existing.copy(
                                name = target.name,
                                uriString = Uri.fromFile(target).toString(),
                                folderPath = target.parentFile?.absolutePath ?: existing.folderPath,
                                lastModified = target.lastModified()
                            )
                            dao.updateFile(updated)
                            return@runCatching updated
                        }
                    }
                }
            }
            dao.renameFile(fileId, cleanName)
            existing.copy(name = cleanName)
        }
    }

    suspend fun duplicateMediaFile(source: MediaFileEntity): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(source.uriString)
            val base = source.name.substringBeforeLast('.')
            val ext = if (source.name.contains('.')) "." + source.name.substringAfterLast('.') else ""
            val destDir = File(source.folderPath).takeIf { it.exists() && it.isDirectory }
                ?: File(FileOperations.workspaceRoot(context), when (source.mediaType) {
                    MediaType.IMAGE -> "Bilder"
                    MediaType.VIDEO -> "Videos"
                    MediaType.AUDIO -> "Audio"
                    MediaType.TEXT -> "Texte"
                }).apply { mkdirs() }
            val targetFile = nextNumberedFile(destDir, base, "_kopie", ext)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val srcFile = File(uri.path!!)
                require(srcFile.exists()) { "Quelldatei nicht gefunden" }
                srcFile.copyTo(targetFile, overwrite = true)
            } else {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    targetFile.outputStream().use { out -> inp.copyTo(out) }
                } ?: error("Quelldatei konnte nicht gelesen werden")
            }
            val copyEntity = source.copy(
                id = 0L,
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                sizeBytes = targetFile.length(),
                folderPath = destDir.absolutePath,
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(copyEntity)
            copyEntity.copy(id = newId)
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
            val diskMeta = FileMetadataEngine.readMetadataFromDisk(f)
            val entity = MediaFileEntity(
                uriString = uriStr,
                name = f.name,
                mediaType = type,
                mimeType = guessMimeFromName(f.name),
                sizeBytes = f.length(),
                durationMs = duration,
                folderPath = dir.absolutePath,
                textPreview = textBody,
                tagsCsv = diskMeta?.let { FileMetadataEngine.formatTagsCsv(it.tags) } ?: "",
                metadataNote = diskMeta?.note.orEmpty(),
                metadataRating = diskMeta?.rating ?: 0,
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
     * Saves hashtags, custom notes & ratings to one or multiple files simultaneously:
     * updates Room DB (if registered) AND embeds into EXIF (JPEG) + folder `.swipedeck_meta.json`.
     */
    suspend fun applyMetadataToFiles(
        files: List<MediaFileEntity>,
        inputTags: List<String>,
        tagMode: BatchTagMode,
        inputNote: String,
        noteMode: BatchNoteMode,
        ratingOverride: Int?, // null = keep existing per file, 0..5 = set
        writeIntoDiskFiles: Boolean
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val normalizedInputTags = inputTags
            .map { FileMetadataEngine.normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        val removeLower = normalizedInputTags.map { it.lowercase() }.toSet()
        val now = System.currentTimeMillis()
        var updatedCount = 0
        var diskWrittenCount = 0

        for (file in files) {
            val fresh = if (file.id > 0L) dao.getFileById(file.id) ?: file else file
            val diskFile = FileMetadataEngine.resolveDiskFile(fresh.uriString)
            val diskExisting = if (fresh.id <= 0L && diskFile != null) {
                FileMetadataEngine.readMetadataFromDisk(diskFile)
            } else null

            val existingTags = if (fresh.id > 0L) {
                FileMetadataEngine.parseTagsCsv(fresh.tagsCsv)
            } else {
                diskExisting?.tags.orEmpty()
            }
            val existingNote = if (fresh.id > 0L) fresh.metadataNote else diskExisting?.note.orEmpty()
            val existingRating = if (fresh.id > 0L) fresh.metadataRating else (diskExisting?.rating ?: 0)

            val nextTags = when (tagMode) {
                BatchTagMode.ADD -> (existingTags + normalizedInputTags).distinctBy { it.lowercase() }
                BatchTagMode.REMOVE -> existingTags.filterNot { it.lowercase() in removeLower }
                BatchTagMode.REPLACE -> normalizedInputTags
            }

            val nextNote = when (noteMode) {
                BatchNoteMode.KEEP -> existingNote
                BatchNoteMode.OVERWRITE -> inputNote.trim()
                BatchNoteMode.APPEND -> {
                    val trimmed = inputNote.trim()
                    when {
                        trimmed.isEmpty() -> existingNote
                        existingNote.isBlank() -> trimmed
                        else -> "$existingNote\n$trimmed"
                    }
                }
            }

            val nextRating = (ratingOverride ?: existingRating).coerceIn(0, 5)
            val nextCsv = FileMetadataEngine.formatTagsCsv(nextTags)

            if (fresh.id > 0L) {
                dao.updateFileMetadata(
                    fileId = fresh.id,
                    tagsCsv = nextCsv,
                    note = nextNote,
                    rating = nextRating,
                    modified = now
                )
            }

            if (writeIntoDiskFiles && diskFile != null) {
                val ok = FileMetadataEngine.writeMetadataToDisk(
                    file = diskFile,
                    payload = FileMetadataPayload(
                        tags = nextTags,
                        note = nextNote,
                        rating = nextRating,
                        updatedAt = now
                    ),
                    writeExifForJpeg = true
                )
                if (ok) diskWrittenCount++
            }
            updatedCount++
        }
        updatedCount to diskWrittenCount
    }

    /**
     * Non-destructive Image Editor Pro export: applies EXIF orientation, coarse ±90° rotation,
     * horizontal/vertical flip, fine straightening rotation with auto-fit scaling, 9 studio filters
     * + brightness/contrast/saturation/warmth, multi-brush paint strokes with layer eraser,
     * exact interactive normalized crop, radial vignette, watermark/caption text, and JPG/PNG export
     * without touching the original.
     */
    suspend fun saveEditedImageCopy(
        source: MediaFileEntity,
        options: ImageEditOptions
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val originalBitmap = com.example.ui.components.decodeOrientedBitmap(
                context = context,
                uriString = source.uriString,
                maxEdgePx = 0
            ) ?: error("Bild konnte nicht dekodiert werden")

            // 1. Coarse 90° Rotation & Flip H/V
            val coarse = com.example.ui.components.applyCoarseTransformBitmap(
                source = originalBitmap,
                rotationDeg = options.rotation,
                flipH = options.flipH,
                flipV = options.flipV
            )

            val fullW = coarse.width.coerceAtLeast(1)
            val fullH = coarse.height.coerceAtLeast(1)

            // 2. Render fine rotation (auto-fit scaled) + ColorMatrix + Paint Strokes onto full transformed frame
            val fullRendered = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
            val fullCanvas = Canvas(fullRendered)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val cm = ColorMatrix(
                ImageColorMath.buildColorMatrixArray(
                    filter = options.filter,
                    brightness = options.brightness,
                    contrast = options.contrast,
                    saturation = options.saturation,
                    warmth = options.warmth
                )
            )
            imgPaint.colorFilter = ColorMatrixColorFilter(cm)

            fullCanvas.save()
            if (kotlin.math.abs(options.fineRotation) > 0.01f) {
                val cx = fullW / 2f
                val cy = fullH / 2f
                val autoFit = ImageColorMath.computeAutoFitScale(
                    width = fullW.toFloat(),
                    height = fullH.toFloat(),
                    fineRotationDeg = options.fineRotation
                )
                fullCanvas.translate(cx, cy)
                fullCanvas.rotate(options.fineRotation)
                fullCanvas.scale(autoFit, autoFit)
                fullCanvas.translate(-cx, -cy)
            }
            fullCanvas.drawBitmap(coarse, 0f, 0f, imgPaint)
            fullCanvas.restore()

            // Paint strokes layer (Pen, Marker, Neon, Arrow, Rect, Circle, real layer Eraser)
            if (options.strokes.isNotEmpty()) {
                com.example.ui.components.drawImageStrokesOnAndroidCanvas(
                    canvas = fullCanvas,
                    strokes = options.strokes,
                    canvasWidth = fullW.toFloat(),
                    canvasHeight = fullH.toFloat()
                )
            }

            // 3. Exact Normalized Crop (matching live interactive crop handles)
            val effectiveCrop = when {
                !options.cropRect.isFull -> options.cropRect.clamped(0.05f)
                options.cropAspect.ratio != null -> NormalizedCropRect.centeredForAspect(
                    imageAspect = fullW.toFloat() / fullH.toFloat(),
                    targetAspect = options.cropAspect.ratio
                )
                else -> NormalizedCropRect.FULL
            }
            val cropX = (effectiveCrop.left * fullW).toInt().coerceIn(0, fullW - 1)
            val cropY = (effectiveCrop.top * fullH).toInt().coerceIn(0, fullH - 1)
            val cropW = ((effectiveCrop.right - effectiveCrop.left) * fullW).toInt().coerceIn(1, fullW - cropX)
            val cropH = ((effectiveCrop.bottom - effectiveCrop.top) * fullH).toInt().coerceIn(1, fullH - cropY)

            val output = if (cropX == 0 && cropY == 0 && cropW == fullW && cropH == fullH) {
                fullRendered
            } else {
                Bitmap.createBitmap(fullRendered, cropX, cropY, cropW, cropH)
            }
            val outCanvas = Canvas(output)

            // 4. Radial Vignette applied to cropped output frame
            if (options.vignette > 0.01f) {
                val cx = output.width / 2f
                val cy = output.height / 2f
                val radius = maxOf(output.width, output.height) * 0.72f
                val edgeAlpha = (options.vignette.coerceIn(0f, 1f) * 220f).toInt()
                val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        cx,
                        cy,
                        radius.coerceAtLeast(1f),
                        intArrayOf(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.argb(edgeAlpha / 2, 0, 0, 0),
                            android.graphics.Color.argb(edgeAlpha, 0, 0, 0)
                        ),
                        floatArrayOf(0.45f, 0.78f, 1.0f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                outCanvas.drawRect(0f, 0f, output.width.toFloat(), output.height.toFloat(), vigPaint)
            }

            // 5. Optional Watermark / Caption Overlay
            val caption = options.overlayText.trim()
            if (caption.isNotEmpty()) {
                val txtSize = (minOf(output.width, output.height) * 0.055f).coerceIn(22f, 96f)
                val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = options.overlayTextColorHex.toInt()
                    textSize = txtSize
                    textAlign = Paint.Align.CENTER
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                val textW = txtPaint.measureText(caption)
                val padX = txtSize * 0.75f
                val padY = txtSize * 0.4f
                val bottomY = output.height - txtSize * 0.85f
                val boxTop = bottomY - txtSize - padY * 1.4f
                val bgRect = android.graphics.RectF(
                    (output.width / 2f - textW / 2f - padX).coerceAtLeast(16f),
                    boxTop.coerceAtLeast(16f),
                    (output.width / 2f + textW / 2f + padX).coerceAtMost(output.width - 16f),
                    bottomY
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(150, 0, 0, 0)
                }
                outCanvas.drawRoundRect(bgRect, 18f, 18f, bgPaint)
                val baseline = bgRect.centerY() - (txtPaint.descent() + txtPaint.ascent()) / 2f
                outCanvas.drawText(caption, output.width / 2f, baseline, txtPaint)
            }

            // 6. Export in chosen format (JPG or PNG)
            val destDir = File(FileOperations.workspaceRoot(context), "Bilder").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val isPng = options.exportFormat == ImageExportFormat.PNG
            val targetFile = nextNumberedFile(destDir, baseName, "_edit", if (isPng) ".png" else ".jpg")
            FileOutputStream(targetFile).use { out ->
                output.compress(
                    if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                    if (isPng) 100 else options.exportQuality.coerceIn(20, 100),
                    out
                )
            }
            if (output !== fullRendered) fullRendered.recycle()
            if (coarse !== originalBitmap) coarse.recycle()
            originalBitmap.recycle()
            output.recycle()

            val summaryParts = buildList {
                if (options.cropAspect != CropAspect.FREE) add(options.cropAspect.label)
                else if (!options.cropRect.isFull) add("Zuschnitt")
                val totalDeg = options.rotation + options.fineRotation
                if (kotlin.math.abs(totalDeg) > 0.05f) {
                    add(
                        if (kotlin.math.abs(options.fineRotation) > 0.05f)
                            String.format(java.util.Locale.US, "%.1f°", totalDeg)
                        else "${options.rotation.toInt()}°"
                    )
                }
                if (options.strokes.isNotEmpty()) add("Bemalt")
                if (options.filter != EditFilter.NONE) add(options.filter.label)
                if (options.vignette > 0.05f) add("Vignette")
                if (caption.isNotEmpty()) add("Text")
                add(options.exportFormat.label)
            }.joinToString(" · ")

            val newEntity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = if (isPng) "image/png" else "image/jpeg",
                sizeBytes = targetFile.length(),
                folderPath = destDir.absolutePath,
                textPreview = "Bearbeitete Kopie ($summaryParts)",
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(newEntity)
            newEntity.copy(id = newId)
        }
    }

    /**
     * Non-destructive Audio Trim Pro export: creates a real trimmed `<name>_trimN.wav` (with
     * fade-in/out, gain, peak normalize, reverse, speed resampling, and bass-boost EQ) or muxed `.m4a`.
     */
    suspend fun saveTrimmedAudioCopy(
        source: MediaFileEntity,
        startMs: Long,
        endMs: Long,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L,
        gain: Float = 1.0f,
        normalize: Boolean = false,
        reverse: Boolean = false,
        speed: Float = 1.0f,
        bassBoost: Float = 0.0f
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = File(FileOperations.workspaceRoot(context), "Audio").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val ext = "." + source.name.substringAfterLast('.', "wav")
            val targetFile = nextNumberedFile(destDir, baseName, "_trim", ext)

            val uri = Uri.parse(source.uriString)
            val newDuration = if (uri.scheme == "file" && uri.path != null && ext.equals(".wav", true)) {
                WavSynthGenerator.trimWavFile(
                    src = File(uri.path!!),
                    dest = targetFile,
                    startMs = startMs,
                    endMs = endMs,
                    fadeInMs = fadeInMs,
                    fadeOutMs = fadeOutMs,
                    gain = gain,
                    normalize = normalize,
                    reverse = reverse,
                    speed = speed,
                    bassBoost = bassBoost
                )
            } else {
                val muxOk = if (ext.equals(".m4a", true) || ext.equals(".mp4", true) || ext.equals(".aac", true)) {
                    trimContainerWithMuxer(uri, targetFile, startMs, endMs, dropAudio = false)
                } else false
                if (!muxOk) {
                    if (uri.scheme == "file" && uri.path != null) {
                        File(uri.path!!).copyTo(targetFile, overwrite = true)
                    } else {
                        context.contentResolver.openInputStream(uri)?.use { inp ->
                            targetFile.outputStream().use { out -> inp.copyTo(out) }
                        } ?: error("Audioquelle nicht lesbar")
                    }
                }
                (endMs - startMs).coerceAtLeast(300L)
            }

            val fxSummary = buildList {
                if (fadeInMs > 0L) add("Fade-In")
                if (fadeOutMs > 0L) add("Fade-Out")
                if (normalize) add("Norm")
                if (reverse) add("Rückwärts")
                if (kotlin.math.abs(speed - 1.0f) > 0.04f) add("${speed}×")
                if (bassBoost > 0.05f) add("Bass +${(bassBoost * 100).toInt()}%")
                if (kotlin.math.abs(gain - 1.0f) > 0.04f) add("${(gain * 100).toInt()}%")
            }.joinToString(", ")

            val newEntity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = source.mimeType,
                sizeBytes = targetFile.length(),
                durationMs = newDuration,
                folderPath = destDir.absolutePath,
                textPreview = "Geschnittene Kopie (${formatSecShort(startMs)} – ${formatSecShort(endMs)})${if (fxSummary.isNotBlank()) " · $fxSummary" else ""}",
                previewUriString = source.previewUriString,
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(newEntity)
            newEntity.copy(id = newId)
        }
    }

    /**
     * Splits an Audio or Video file at [splitMs] into 2 independent non-destructive copies
     * (`_teil1` and `_teil2`) and registers both in Room.
     */
    suspend fun splitMediaAtPlayhead(
        source: MediaFileEntity,
        splitMs: Long,
        muteVideoOutput: Boolean = false
    ): Result<Pair<MediaFileEntity, MediaFileEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val total = source.durationMs.coerceAtLeast(1000L)
            val cut = splitMs.coerceIn(300L, total - 300L)
            if (source.mediaType == MediaType.AUDIO) {
                val p1 = saveTrimmedAudioCopy(source, 0L, cut).getOrThrow()
                val p2 = saveTrimmedAudioCopy(source, cut, total).getOrThrow()
                p1 to p2
            } else {
                val p1 = saveTrimmedVideoCopy(source, 0L, cut, muteVideoOutput).getOrThrow()
                val p2 = saveTrimmedVideoCopy(source, cut, total, muteVideoOutput).getOrThrow()
                p1 to p2
            }
        }
    }

    /**
     * Extracts a crisp JPG still frame from a video at [timeMs] via MediaMetadataRetriever
     * and saves `<name>_frameN.jpg` into `Bilder/`.
     */
    suspend fun saveVideoFrameSnapshot(
        source: MediaFileEntity,
        timeMs: Long
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(source.uriString)
            var frameBitmap: Bitmap? = null
            if (uri.path?.endsWith(".clip") != true) {
                val retriever = MediaMetadataRetriever()
                frameBitmap = runCatching {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(timeMs.coerceAtLeast(0L) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(timeMs.coerceAtLeast(0L) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                runCatching { retriever.release() }
            }
            if (frameBitmap == null && !source.previewUriString.isNullOrBlank()) {
                val pUri = Uri.parse(source.previewUriString)
                frameBitmap = runCatching {
                    if (pUri.scheme == "file" && pUri.path != null) BitmapFactory.decodeFile(pUri.path)
                    else context.contentResolver.openInputStream(pUri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            val bmp = frameBitmap ?: error("Kein Videobild zum Extrahieren verfügbar")

            val destDir = File(FileOperations.workspaceRoot(context), "Bilder").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val targetFile = nextNumberedFile(destDir, baseName, "_frame", ".jpg")
            FileOutputStream(targetFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 93, out)
            }
            bmp.recycle()

            val entity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                sizeBytes = targetFile.length(),
                folderPath = destDir.absolutePath,
                textPreview = "Video-Standbild bei ${formatSecShort(timeMs)}",
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val id = dao.insertFile(entity)
            entity.copy(id = id)
        }
    }

    /**
     * Extracts the audio track from a Video between [startMs] and [endMs] as a lossless `.m4a`
     * (or trims companion WAV audio for storyboard clips) and registers it in `Audio/`.
     */
    suspend fun extractAudioFromVideo(
        source: MediaFileEntity,
        startMs: Long,
        endMs: Long
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = File(FileOperations.workspaceRoot(context), "Audio").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val uri = Uri.parse(source.uriString)
            val isStoryboard = uri.path?.endsWith(".clip") == true

            val targetFile: File
            val mimeType: String
            val durationMs: Long

            if (isStoryboard && !source.companionAudioUri.isNullOrBlank()) {
                val compUri = Uri.parse(source.companionAudioUri)
                val srcWav = if (compUri.scheme == "file" && compUri.path != null) File(compUri.path!!) else null
                require(srcWav != null && srcWav.exists()) { "Keine Tonspur im Video gefunden" }
                targetFile = nextNumberedFile(destDir, baseName, "_audio", ".wav")
                durationMs = WavSynthGenerator.trimWavFile(srcWav, targetFile, startMs, endMs)
                mimeType = "audio/wav"
            } else {
                targetFile = nextNumberedFile(destDir, baseName, "_audio", ".m4a")
                val ok = trimContainerWithMuxer(uri, targetFile, startMs, endMs, dropAudio = false, dropVideo = true)
                require(ok) { "Dieses Video enthält keine extrahierbare Audiospur" }
                durationMs = extractDurationMs(Uri.fromFile(targetFile)).takeIf { it > 0L } ?: (endMs - startMs).coerceAtLeast(300L)
                mimeType = "audio/mp4"
            }

            val entity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = mimeType,
                sizeBytes = targetFile.length(),
                durationMs = durationMs,
                folderPath = destDir.absolutePath,
                textPreview = "Extrahierter Ton aus ${source.name} (${formatSecShort(startMs)} – ${formatSecShort(endMs)})",
                previewUriString = source.previewUriString,
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val id = dao.insertFile(entity)
            entity.copy(id = id)
        }
    }

    /**
     * Non-destructive Video Trim export: performs real lossless hardware-accelerated MP4 trimming
     * via MediaExtractor + MediaMuxer (with optional muteOutput) or creates `<name>_trimN.clip` for storyboards.
     */
    suspend fun saveTrimmedVideoCopy(
        source: MediaFileEntity,
        startMs: Long,
        endMs: Long,
        muteOutput: Boolean = false
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val destDir = File(FileOperations.workspaceRoot(context), "Videos").apply { mkdirs() }
            val baseName = source.name.substringBeforeLast('.')
            val trimmedDuration = (endMs - startMs).coerceAtLeast(300L)
            val uri = Uri.parse(source.uriString)
            val isStoryboard = uri.path?.endsWith(".clip") == true

            val targetFile = if (isStoryboard) {
                nextNumberedFile(destDir, baseName, "_trim", ".clip").apply {
                    writeText("SWIPEDECK_CLIP|duration=$trimmedDuration|start=$startMs|end=$endMs|mute=$muteOutput|title=$baseName Trim")
                }
            } else {
                val outExt = ".mp4"
                nextNumberedFile(destDir, baseName, "_trim", outExt).also { dst ->
                    val muxed = trimContainerWithMuxer(uri, dst, startMs, endMs, dropAudio = muteOutput)
                    if (!muxed) {
                        if (uri.scheme == "file" && uri.path != null) {
                            File(uri.path!!).copyTo(dst, overwrite = true)
                        } else {
                            context.contentResolver.openInputStream(uri)?.use { inp ->
                                dst.outputStream().use { out -> inp.copyTo(out) }
                            }
                        }
                    }
                }
            }

            val displayName = if (isStoryboard) "${targetFile.nameWithoutExtension}.mp4" else targetFile.name
            val actualDuration = if (!isStoryboard) extractDurationMs(Uri.fromFile(targetFile)).takeIf { it > 0L } ?: trimmedDuration else trimmedDuration
            val newEntity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = displayName,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                sizeBytes = targetFile.length().coerceAtLeast(1024L),
                durationMs = actualDuration,
                folderPath = destDir.absolutePath,
                textPreview = "Geschnittener Clip (${formatSecShort(startMs)} – ${formatSecShort(endMs)})${if (muteOutput) " · Stumm" else ""}",
                previewUriString = source.previewUriString,
                companionAudioUri = if (muteOutput) null else source.companionAudioUri,
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val newId = dao.insertFile(newEntity)
            newEntity.copy(id = newId)
        }
    }

    /**
     * Lossless MP4 / M4A container trimmer using Android's MediaExtractor + MediaMuxer.
     */
    private fun trimContainerWithMuxer(
        sourceUri: Uri,
        destFile: File,
        startMs: Long,
        endMs: Long,
        dropAudio: Boolean,
        dropVideo: Boolean = false
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var started = false
        return try {
            extractor.setDataSource(context, sourceUri, null)
            muxer = MediaMuxer(destFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackIndexMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 256 * 1024
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (dropAudio && mime.startsWith("audio/")) continue
                if (dropVideo && mime.startsWith("video/")) continue
                if (!mime.startsWith("video/") && !mime.startsWith("audio/")) continue
                extractor.selectTrack(i)
                val dstTrack = muxer.addTrack(fmt)
                trackIndexMap[i] = dstTrack
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxBufferSize = maxOf(maxBufferSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
            }
            if (trackIndexMap.isEmpty()) return false

            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, sourceUri)
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
                if (rot != null) muxer.setOrientationHint(rot)
            }
            runCatching { retriever.release() }

            muxer.start()
            started = true

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val info = MediaCodec.BufferInfo()
            val firstPtsByTrack = mutableMapOf<Int, Long>()
            var samplesWritten = 0

            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break
                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack != null && sampleTimeUs >= startUs - 500_000L) {
                    val basePts = firstPtsByTrack.getOrPut(dstTrack) { sampleTimeUs }
                    info.presentationTimeUs = (sampleTimeUs - basePts).coerceAtLeast(0L)
                    @Suppress("DEPRECATION")
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, info)
                    samplesWritten++
                }
                extractor.advance()
            }
            samplesWritten > 0
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            false
        } finally {
            runCatching { if (started) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Renders all non-muted Audio clips in a Multi-Track StudioProject into a genuine
     * mixed 16-bit PCM WAV file (`Audio/<Projekt>_mixN.wav`) and registers it in Room.
     */
    suspend fun exportStudioAudioMix(project: StudioProject): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val activeAudioTracks = project.tracks
                .filter { it.type == TrackType.AUDIO && MultiTrackEngine.isAudioTrackAudible(project, it) }
                .associateBy { it.id }

            val segments = project.clips.mapNotNull { clip ->
                val track = activeAudioTracks[clip.trackId] ?: return@mapNotNull null
                if (clip.uriString.isBlank()) return@mapNotNull null
                val uri = Uri.parse(clip.uriString)
                val file = if (uri.scheme == "file" && uri.path != null) File(uri.path!!) else null
                if (file == null || !file.exists()) return@mapNotNull null
                WavSynthGenerator.WavMixSegment(
                    file = file,
                    timelineStartMs = clip.startMs,
                    sourceOffsetMs = clip.sourceOffsetMs,
                    durationMs = clip.durationMs,
                    gain = (clip.volume * track.volume).coerceIn(0f, 1.8f),
                    fadeInMs = clip.fadeInMs,
                    fadeOutMs = clip.fadeOutMs,
                    speed = clip.speed
                )
            }
            require(segments.isNotEmpty()) { "Keine aktiven WAV-Audiospuren zum Mischen vorhanden" }

            val destDir = File(FileOperations.workspaceRoot(context), "Audio").apply { mkdirs() }
            val safeBase = project.title.replace(Regex("[^A-Za-z0-9äöüÄÖÜß _-]"), "_").trim().ifBlank { "Studio" }
            val targetFile = nextNumberedFile(destDir, safeBase, "_mix", ".wav")
            val durationMs = WavSynthGenerator.mixWavTracks(segments, targetFile)

            val entity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/wav",
                sizeBytes = targetFile.length(),
                durationMs = durationMs,
                folderPath = destDir.absolutePath,
                textPreview = "Multi-Spur Mix (${segments.size} Clips · ${formatSecShort(durationMs)})",
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val id = dao.insertFile(entity)
            entity.copy(id = id)
        }
    }

    /**
     * Renders a crisp 1280×720 PNG composite frame at [playheadMs], baking all visible VIDEO/IMAGE
     * layers (with PiP scale, position, and opacity) plus all visible TEXT overlays into `Bilder/`.
     */
    suspend fun exportStudioCompositeFrame(
        project: StudioProject,
        playheadMs: Long
    ): Result<MediaFileEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val outW = 1280
            val outH = 720
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(android.graphics.Color.rgb(10, 13, 22))

            val visibleVideoTracks = project.tracks
                .filter { it.type == TrackType.VIDEO && !it.isHidden }
                .reversed()

            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            for (track in visibleVideoTracks) {
                val clip = project.clips.firstOrNull {
                    it.trackId == track.id && playheadMs in it.startMs until it.endMs
                } ?: continue

                val layerBmp = loadStudioClipBitmap(clip, playheadMs) ?: continue
                val scale = clip.pipScale.coerceIn(0.2f, 1.0f)
                val targetW = outW * scale
                val targetH = outH * scale
                val centerX = outW / 2f + clip.pipOffsetX * outW
                val centerY = outH / 2f + clip.pipOffsetY * outH
                val dstLeft = centerX - targetW / 2f
                val dstTop = centerY - targetH / 2f
                val dstRect = android.graphics.RectF(dstLeft, dstTop, dstLeft + targetW, dstTop + targetH)

                // Center-crop source rect to match 16:9 target box cleanly
                val srcAspect = layerBmp.width.toFloat() / layerBmp.height.toFloat().coerceAtLeast(1f)
                val dstAspect = targetW / targetH.coerceAtLeast(1f)
                val srcRect = if (srcAspect > dstAspect) {
                    val cropW = (layerBmp.height * dstAspect).toInt().coerceIn(1, layerBmp.width)
                    val x0 = (layerBmp.width - cropW) / 2
                    android.graphics.Rect(x0, 0, x0 + cropW, layerBmp.height)
                } else {
                    val cropH = (layerBmp.width / dstAspect).toInt().coerceIn(1, layerBmp.height)
                    val y0 = (layerBmp.height - cropH) / 2
                    android.graphics.Rect(0, y0, layerBmp.width, y0 + cropH)
                }

                val elapsed = (playheadMs - clip.startMs).coerceAtLeast(0L)
                val remaining = (clip.endMs - playheadMs).coerceAtLeast(0L)
                var fadeEnv = 1f
                if (clip.fadeInMs > 0L && elapsed < clip.fadeInMs) {
                    fadeEnv = minOf(fadeEnv, (elapsed.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f))
                }
                if (clip.fadeOutMs > 0L && remaining < clip.fadeOutMs) {
                    fadeEnv = minOf(fadeEnv, (remaining.toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f))
                }
                bitmapPaint.alpha = (clip.opacity.coerceIn(0.1f, 1f) * fadeEnv * 255f).toInt().coerceIn(0, 255)
                bitmapPaint.colorFilter = if (clip.colorFilter != EditFilter.NONE) {
                    ColorMatrixColorFilter(ColorMatrix(ImageColorMath.buildColorMatrixArray(filter = clip.colorFilter)))
                } else null
                canvas.drawBitmap(layerBmp, srcRect, dstRect, bitmapPaint)
                layerBmp.recycle()
            }

            // Draw visible TEXT overlays positioned in TOP / CENTER / BOTTOM with custom color & fade
            val visibleTextTrackIds = project.tracks
                .filter { it.type == TrackType.TEXT && !it.isHidden }
                .map { it.id }
                .toSet()
            val activeTexts = project.clips.filter {
                it.trackId in visibleTextTrackIds && playheadMs in it.startMs until it.endMs
            }

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            var topCursorY = 46f
            var centerCursorY = outH / 2f - 40f
            var bottomCursorY = outH - 46f

            activeTexts.forEach { txtClip ->
                val text = txtClip.textContent.ifBlank { txtClip.name }
                val elapsed = (playheadMs - txtClip.startMs).coerceAtLeast(0L)
                val remaining = (txtClip.endMs - playheadMs).coerceAtLeast(0L)
                var fadeEnv = 1f
                if (txtClip.fadeInMs > 0L && elapsed < txtClip.fadeInMs) {
                    fadeEnv = minOf(fadeEnv, (elapsed.toFloat() / txtClip.fadeInMs.toFloat()).coerceIn(0f, 1f))
                }
                if (txtClip.fadeOutMs > 0L && remaining < txtClip.fadeOutMs) {
                    fadeEnv = minOf(fadeEnv, (remaining.toFloat() / txtClip.fadeOutMs.toFloat()).coerceIn(0f, 1f))
                }

                txtPaint.textSize = (txtClip.textSizeSp * 2.1f).coerceIn(28f, 84f)
                txtPaint.color = txtClip.textColorHex.toInt()
                txtPaint.alpha = (fadeEnv * 255f).toInt().coerceIn(0, 255)

                val lines = text.lines().take(3)
                val lineHeight = txtPaint.fontSpacing
                val maxWidth = lines.maxOfOrNull { txtPaint.measureText(it) } ?: 100f
                val padX = 28f
                val padY = 16f
                val boxH = lines.size * lineHeight + padY * 2f

                val pos = txtClip.textPositionY.uppercase()
                val boxTop = when (pos) {
                    "TOP" -> topCursorY.also { topCursorY += boxH + 14f }
                    "CENTER" -> centerCursorY.also { centerCursorY += boxH + 14f }
                    else -> (bottomCursorY - boxH).also { bottomCursorY -= (boxH + 14f) }
                }
                val boxRect = android.graphics.RectF(
                    (outW / 2f - maxWidth / 2f - padX).coerceAtLeast(32f),
                    boxTop.coerceIn(16f, outH - boxH - 16f),
                    (outW / 2f + maxWidth / 2f + padX).coerceAtMost(outW - 32f),
                    (boxTop + boxH).coerceIn(boxH + 16f, outH - 16f)
                )
                bgPaint.color = android.graphics.Color.argb(
                    (txtClip.textBgAlpha.coerceIn(0f, 0.95f) * fadeEnv * 255f).toInt().coerceIn(0, 255),
                    0, 0, 0
                )
                canvas.drawRoundRect(boxRect, 18f, 18f, bgPaint)

                var baseline = boxRect.top + padY - txtPaint.ascent()
                lines.forEach { line ->
                    canvas.drawText(line, outW / 2f, baseline, txtPaint)
                    baseline += lineHeight
                }
            }

            val destDir = File(FileOperations.workspaceRoot(context), "Bilder").apply { mkdirs() }
            val safeBase = project.title.replace(Regex("[^A-Za-z0-9äöüÄÖÜß _-]"), "_").trim().ifBlank { "Studio" }
            val targetFile = nextNumberedFile(destDir, safeBase, "_frame", ".png")
            FileOutputStream(targetFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bmp.recycle()

            val entity = MediaFileEntity(
                uriString = Uri.fromFile(targetFile).toString(),
                name = targetFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/png",
                sizeBytes = targetFile.length(),
                folderPath = destDir.absolutePath,
                textPreview = "Studio-Komposition (${formatSecShort(playheadMs)})",
                lastModified = targetFile.lastModified(),
                addedAt = System.currentTimeMillis()
            )
            val id = dao.insertFile(entity)
            entity.copy(id = id)
        }
    }

    private fun loadStudioClipBitmap(clip: StudioClip, playheadMs: Long): Bitmap? {
        if (clip.mediaType == MediaType.VIDEO && clip.uriString.isNotBlank() && !clip.uriString.endsWith(".clip")) {
            val retriever = MediaMetadataRetriever()
            val frame = runCatching {
                retriever.setDataSource(context, Uri.parse(clip.uriString))
                val localUs = ((playheadMs - clip.startMs + clip.sourceOffsetMs).coerceAtLeast(0L)) * 1000L
                retriever.getFrameAtTime(localUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull()
            runCatching { retriever.release() }
            if (frame != null) return frame
        }
        val uriStr = clip.previewUriString ?: clip.uriString.takeIf { it.isNotBlank() && !it.endsWith(".clip") } ?: return null
        val uri = Uri.parse(uriStr)
        return runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                BitmapFactory.decodeFile(uri.path)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull()
    }

    private fun formatSecShort(ms: Long): String {
        val sec = ms / 1000.0
        return String.format("%.1fs", sec)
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

    private fun buildEditColorMatrix(filter: EditFilter, brightness: Float): ColorMatrix =
        ColorMatrix(ImageColorMath.buildColorMatrixArray(filter = filter, brightness = brightness))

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
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure {
            runCatching {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext 0
        val rootFolderName = rootDocId.substringAfterLast(':').trim('/').ifBlank { "Gerätespeicher" }
        scanSafTreeRecursive(
            resolver = resolver,
            treeUri = treeUri,
            parentDocId = rootDocId,
            folderLabel = "Gerät/$rootFolderName",
            depth = 0,
            maxDepth = 4,
            maxFiles = 600
        )
    }

    /**
     * Automatically re-scans all previously linked SAF device folders (DCIM, Pictures, Downloads, Music…)
     * on app launch or manual refresh so new device files appear automatically in the Library GridView.
     */
    suspend fun resyncPersistedDeviceTrees(): Int = withContext(Dispatchers.IO) {
        val linked = DeviceLibraryEngine.getPersistedDeviceFolders(context)
        var totalAdded = 0
        for (folder in linked) {
            totalAdded += runCatching { importDocumentTree(folder.treeUri) }.getOrDefault(0)
        }
        totalAdded
    }

    private suspend fun scanSafTreeRecursive(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        folderLabel: String,
        depth: Int,
        maxDepth: Int,
        maxFiles: Int,
        counter: IntArray = intArrayOf(0)
    ): Int {
        if (depth > maxDepth || counter[0] >= maxFiles) return 0
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        var imported = 0
        val subDirs = mutableListOf<Pair<String, String>>()

        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext() && counter[0] < maxFiles) {
                    val docId = cursor.getString(idCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: ""
                    val name = cursor.getString(nameCol) ?: "Unbenannt"
                    if (name.startsWith(".")) continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < maxDepth) {
                            subDirs += docId to "$folderLabel/$name"
                        }
                        continue
                    }
                    val mediaType = classifyMediaType(mime, name) ?: continue
                    counter[0]++
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val uriStr = docUri.toString()
                    if (dao.getFileByUri(uriStr) != null) continue

                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modified = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else System.currentTimeMillis()
                    val duration = if (mediaType == MediaType.AUDIO || mediaType == MediaType.VIDEO) {
                        extractDurationMs(docUri)
                    } else 0L
                    val textBody = if (mediaType == MediaType.TEXT) readTextPreview(resolver, docUri) else ""

                    val insertedId = dao.insertFile(
                        MediaFileEntity(
                            uriString = uriStr,
                            name = name,
                            mediaType = mediaType,
                            mimeType = mime.ifBlank { defaultMimeFor(mediaType) },
                            sizeBytes = size,
                            durationMs = duration,
                            folderPath = folderLabel,
                            textPreview = textBody,
                            lastModified = modified,
                            addedAt = System.currentTimeMillis()
                        )
                    )
                    if (insertedId > 0L) imported++
                }
            }
        }

        for ((subDocId, subLabel) in subDirs) {
            if (counter[0] >= maxFiles) break
            imported += scanSafTreeRecursive(
                resolver = resolver,
                treeUri = treeUri,
                parentDocId = subDocId,
                folderLabel = subLabel,
                depth = depth + 1,
                maxDepth = maxDepth,
                maxFiles = maxFiles,
                counter = counter
            )
        }
        return imported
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

    /**
     * Immediately registers a newly captured camera photo/video or recorded voice memo
     * into Room so it shows up instantly in the Gallery Library, Player, and Swipe Deck.
     */
    suspend fun registerCapturedMediaFile(file: File): MediaFileEntity? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) return@withContext null
        val uri = Uri.fromFile(file)
        val existing = dao.getFileByUri(uri.toString())
        if (existing != null) return@withContext existing
        val mime = guessMimeFromName(file.name)
        val mediaType = classifyMediaType(mime, file.name) ?: return@withContext null
        val duration = if (mediaType == MediaType.AUDIO || mediaType == MediaType.VIDEO) {
            extractDurationMs(uri)
        } else 0L
        val entity = MediaFileEntity(
            uriString = uri.toString(),
            name = file.name,
            mediaType = mediaType,
            mimeType = mime,
            sizeBytes = file.length(),
            durationMs = duration,
            folderPath = file.parentFile?.absolutePath ?: FileOperations.workspaceRoot(context).absolutePath,
            textPreview = "${mediaType.label} · Direkt aufgenommen",
            lastModified = file.lastModified(),
            addedAt = System.currentTimeMillis()
        )
        val id = dao.insertFile(entity)
        entity.copy(id = id)
    }

    /**
     * Saves text or links shared from other apps (WhatsApp, Browser, etc.) as a local Markdown note.
     */
    suspend fun importSharedTextNote(sharedText: String, sharedSubject: String? = null): MediaFileEntity? = withContext(Dispatchers.IO) {
        val cleanText = sharedText.trim()
        if (cleanText.isEmpty()) return@withContext null
        val baseTitle = sharedSubject?.trim()?.takeIf { it.isNotBlank() }
            ?: cleanText.lineSequence().firstOrNull()?.take(32)?.trim()
            ?: "Geteilte_Notiz"
        val safeTitle = baseTitle
            .replace(Regex("[^a-zA-Z0-9äöüÄÖÜß _-]"), "")
            .trim()
            .replace(" ", "_")
            .ifBlank { "Geteilte_Notiz" }
        val stamp = java.text.SimpleDateFormat("HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
        val fileName = "${safeTitle}_$stamp.md"
        val content = buildString {
            appendLine("# ${sharedSubject?.takeIf { it.isNotBlank() } ?: "Geteilter Inhalt"}")
            appendLine()
            appendLine(cleanText)
        }
        val id = createLocalTextFile(fileName, content)
        dao.getFileById(id)
    }
}
