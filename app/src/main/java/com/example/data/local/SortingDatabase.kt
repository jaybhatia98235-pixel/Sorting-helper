package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PostalRecordEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SortingDatabase : RoomDatabase() {
    abstract fun postalRecordDao(): PostalRecordDao

    companion object {
        private const val DB_NAME = "sorting_helper.db"

        fun create(context: Context): SortingDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SortingDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
        }
    }
}
