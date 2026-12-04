package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        MediaFileEntity::class,
        MediaCollectionEntity::class,
        CollectionMembershipEntity::class,
        SwipeHistoryEntity::class,
        SwipeBindingEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(SwipeDeckConverters::class)
abstract class SwipeDeckDatabase : RoomDatabase() {
    abstract fun swipeDeckDao(): SwipeDeckDao

    companion object {
        @Volatile
        private var INSTANCE: SwipeDeckDatabase? = null

        fun getInstance(context: Context): SwipeDeckDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SwipeDeckDatabase::class.java,
                    "swipedeck_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
