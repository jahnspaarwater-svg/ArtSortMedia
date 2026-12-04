package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File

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

    suspend fun assignFilesToCollection(
        fileIds: List<Long>,
        collection: MediaCollectionEntity,
        markAsSorted: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        fileIds.forEach { fileId ->
            val current = dao.getFileById(fileId) ?: return@forEach
            dao.addMembership(
                CollectionMembershipEntity(
                    collectionId = collection.id,
                    fileId = fileId,
                    addedAt = now
                )
            )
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
    }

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
        // Bump addedAt backwards so it moves to the bottom of the deck queue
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
        isPinnedFloating: Boolean
    ): Long = withContext(Dispatchers.IO) {
        val order = dao.countCollections()
        dao.insertCollection(
            MediaCollectionEntity(
                name = name.trim(),
                kind = kind,
                colorHex = colorHex,
                iconKey = iconKey,
                isPinnedFloating = isPinnedFloating,
                sortOrder = order
            )
        )
    }

    suspend fun updateCollection(collection: MediaCollectionEntity) = withContext(Dispatchers.IO) {
        dao.updateCollection(collection)
    }

    suspend fun toggleCollectionFloating(collectionId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setCollectionFloating(collectionId, pinned)
    }

    suspend fun deleteCollection(collectionId: Long) = withContext(Dispatchers.IO) {
        dao.deleteCollectionById(collectionId)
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

    suspend fun deleteFile(fileId: Long) = withContext(Dispatchers.IO) {
        dao.deleteFileById(fileId)
    }

    suspend fun createLocalTextFile(fileName: String, content: String, folderName: String = "Texte"): Long =
        withContext(Dispatchers.IO) {
            val safeName = if (fileName.endsWith(".txt") || fileName.endsWith(".md")) {
                fileName.trim()
            } else {
                "${fileName.trim()}.md"
            }
            val dir = File(File(context.filesDir, "SwipeDeckWorkspace"), folderName).apply { mkdirs() }
            val file = File(dir, safeName)
            file.writeText(content)
            dao.insertFile(
                MediaFileEntity(
                    uriString = Uri.fromFile(file).toString(),
                    name = safeName,
                    mediaType = MediaType.TEXT,
                    mimeType = if (safeName.endsWith(".md")) "text/markdown" else "text/plain",
                    sizeBytes = file.length(),
                    folderPath = "Workspace/$folderName",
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

    /**
     * Imports one or multiple URIs returned from Photo Picker or SAF OpenDocument.
     */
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

    /**
     * Imports files from a user-selected directory via Storage Access Framework (OpenDocumentTree).
     */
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
                val buffer = CharArray(4000)
                val read = reader.read(buffer)
                if (read > 0) String(buffer, 0, read) else ""
            } ?: ""
        } catch (_: Exception) {
            "Textvorschau nicht verfügbar"
        }
    }
}
