package com.waveline.timeline.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.waveline.timeline.data.local.dao.CategoryDao
import com.waveline.timeline.data.local.dao.TaskDao
import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.SubtaskEntity
import com.waveline.timeline.data.local.entity.TimelineTaskEntity

@Database(
    entities = [
        CategoryEntity::class,
        TimelineTaskEntity::class,
        SubtaskEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class WaveLineDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var INSTANCE: WaveLineDatabase? = null

        fun getInstance(context: Context): WaveLineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WaveLineDatabase::class.java,
                    "waveline_timeline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
