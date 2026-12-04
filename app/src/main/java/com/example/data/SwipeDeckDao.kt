package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SwipeDeckDao {

    @Query("SELECT * FROM media_files ORDER BY addedAt DESC, id DESC")
    fun observeAllFiles(): Flow<List<MediaFileEntity>>

    @Query("SELECT COUNT(*) FROM media_files")
    suspend fun countFiles(): Int

    @Query("SELECT * FROM media_files WHERE id = :fileId LIMIT 1")
    suspend fun getFileById(fileId: Long): MediaFileEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFile(file: MediaFileEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFiles(files: List<MediaFileEntity>): List<Long>

    @Update
    suspend fun updateFile(file: MediaFileEntity)

    @Query("UPDATE media_files SET isSorted = :sorted, isArchived = :archived WHERE id = :fileId")
    suspend fun updateFileSortStatus(fileId: Long, sorted: Boolean, archived: Boolean)

    @Query("UPDATE media_files SET isStarred = :starred WHERE id = :fileId")
    suspend fun updateFileStarred(fileId: Long, starred: Boolean)

    @Query("UPDATE media_files SET name = :newName WHERE id = :fileId")
    suspend fun renameFile(fileId: Long, newName: String)

    @Query("UPDATE media_files SET textPreview = :newText, sizeBytes = :sizeBytes, lastModified = :modified WHERE id = :fileId")
    suspend fun updateTextContent(fileId: Long, newText: String, sizeBytes: Long, modified: Long)

    @Query("DELETE FROM media_files WHERE id = :fileId")
    suspend fun deleteFileById(fileId: Long)

    @Query("UPDATE media_files SET isSorted = 0, isArchived = 0")
    suspend fun resetAllSortedFlags()

    @Query("UPDATE media_files SET isSorted = 0, isArchived = 0 WHERE id IN (:fileIds)")
    suspend fun requeueFiles(fileIds: List<Long>)

    // Collections
    @Query("SELECT * FROM collections ORDER BY sortOrder ASC, id ASC")
    fun observeCollections(): Flow<List<MediaCollectionEntity>>

    @Query("SELECT COUNT(*) FROM collections")
    suspend fun countCollections(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: MediaCollectionEntity): Long

    @Update
    suspend fun updateCollection(collection: MediaCollectionEntity)

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollectionById(collectionId: Long)

    @Query("UPDATE collections SET isPinnedFloating = :pinned WHERE id = :collectionId")
    suspend fun setCollectionFloating(collectionId: Long, pinned: Boolean)

    // Memberships
    @Query("SELECT * FROM collection_memberships ORDER BY addedAt DESC")
    fun observeAllMemberships(): Flow<List<CollectionMembershipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMembership(membership: CollectionMembershipEntity)

    @Query("DELETE FROM collection_memberships WHERE collectionId = :collectionId AND fileId = :fileId")
    suspend fun removeMembership(collectionId: Long, fileId: Long)

    // Swipe History (Undo stack)
    @Query("SELECT * FROM swipe_history ORDER BY id DESC LIMIT 50")
    fun observeSwipeHistory(): Flow<List<SwipeHistoryEntity>>

    @Query("SELECT * FROM swipe_history ORDER BY id DESC LIMIT 1")
    suspend fun getLatestHistory(): SwipeHistoryEntity?

    @Insert
    suspend fun insertHistory(entry: SwipeHistoryEntity): Long

    @Query("DELETE FROM swipe_history WHERE id = :historyId")
    suspend fun deleteHistoryById(historyId: Long)

    // Swipe Bindings
    @Query("SELECT * FROM swipe_bindings")
    fun observeSwipeBindings(): Flow<List<SwipeBindingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSwipeBinding(binding: SwipeBindingEntity)
}
