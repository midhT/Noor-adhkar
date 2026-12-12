package com.neo.browser.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [HistoryEntity::class, BookmarkEntity::class], version = 1, exportSchema = false)
abstract class NeoDatabase : RoomDatabase() {
    abstract fun neoDao(): NeoDao

    companion object {
        @Volatile
        private var INSTANCE: NeoDatabase? = null

        fun getInstance(context: Context): NeoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NeoDatabase::class.java,
                    "neo_browser.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
