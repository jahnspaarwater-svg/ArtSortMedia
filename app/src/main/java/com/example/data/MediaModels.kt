package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class MediaType(val label: String, val shortLabel: String) {
    IMAGE("Bilder", "BILD"),
    VIDEO("Videos", "VIDEO"),
    AUDIO("Audio", "AUDIO"),
    TEXT("Text", "TEXT")
}

enum class CollectionKind(val label: String) {
    FOLDER("Ordner"),
    PLAYLIST("Playlist")
}

enum class SwipeDirection(val label: String) {
    RIGHT("Rechts"),
    LEFT("Links"),
    UP("Hoch"),
    DOWN("Runter")
}

enum class DeckViewMode {
    FOCUS,
    PARALLEL
}

enum class ExplorerSortOrder(val label: String) {
    DATE_DESC("Neueste"),
    NAME_ASC("Name A–Z"),
    SIZE_DESC("Größe"),
    TYPE("Medientyp")
}

@Entity(
    tableName = "media_files",
    indices = [Index(value = ["uriString"], unique = true)]
)
data class MediaFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uriString: String,
    val name: String,
    val mediaType: MediaType,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val folderPath: String,
    val textPreview: String = "",
    val previewUriString: String? = null,
    val companionAudioUri: String? = null,
    val isSorted: Boolean = false,
    val isArchived: Boolean = false,
    val isStarred: Boolean = false,
    val lastModified: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "collections")
data class MediaCollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: CollectionKind,
    val colorHex: Long,
    val iconKey: String,
    val isPinnedFloating: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "collection_memberships",
    primaryKeys = ["collectionId", "fileId"],
    foreignKeys = [
        ForeignKey(
            entity = MediaCollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("fileId"), Index("collectionId")]
)
data class CollectionMembershipEntity(
    val collectionId: Long,
    val fileId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "swipe_history")
data class SwipeHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileId: Long,
    val targetCollectionId: Long?,
    val wasArchived: Boolean,
    val previousSortedState: Boolean,
    val previousArchivedState: Boolean,
    val actionLabel: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "swipe_bindings")
data class SwipeBindingEntity(
    @PrimaryKey val direction: SwipeDirection,
    val collectionId: Long?,
    val builtInAction: String // "COLLECTION", "ARCHIVE", "REQUEUE", "STAR"
)

data class CollectionWithCount(
    val collection: MediaCollectionEntity,
    val itemCount: Int
)

class SwipeDeckConverters {
    @TypeConverter
    fun fromMediaType(value: MediaType): String = value.name

    @TypeConverter
    fun toMediaType(value: String): MediaType = MediaType.valueOf(value)

    @TypeConverter
    fun fromCollectionKind(value: CollectionKind): String = value.name

    @TypeConverter
    fun toCollectionKind(value: String): CollectionKind = CollectionKind.valueOf(value)

    @TypeConverter
    fun fromSwipeDirection(value: SwipeDirection): String = value.name

    @TypeConverter
    fun toSwipeDirection(value: String): SwipeDirection = SwipeDirection.valueOf(value)
}
