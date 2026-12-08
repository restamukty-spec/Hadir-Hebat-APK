package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        CachedAttendanceEntity::class,
        CachedG7KaihEntity::class,
        CachedSchoolConfigEntity::class,
        CachedProfileEntity::class,
        CachedLoginAccountEntity::class
    ],
    version = 10,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class HadirHebatDatabase : RoomDatabase() {
    abstract fun attendanceDao(): AttendanceCacheDao
    abstract fun g7KaihDao(): G7KaihCacheDao
    abstract fun sessionDao(): SessionCacheDao

    companion object {
        @Volatile
        private var INSTANCE: HadirHebatDatabase? = null

        fun getInstance(context: Context): HadirHebatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HadirHebatDatabase::class.java,
                    "hadir_hebat_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
