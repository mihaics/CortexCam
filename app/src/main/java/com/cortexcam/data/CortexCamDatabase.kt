package com.cortexcam.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PhotoEntity::class], version = 1, exportSchema = false)
abstract class CortexCamDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao

    companion object {
        @Volatile
        private var INSTANCE: CortexCamDatabase? = null

        fun getDatabase(context: Context): CortexCamDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CortexCamDatabase::class.java,
                    "cortexcam_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
