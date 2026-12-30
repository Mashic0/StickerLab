package com.whatsticker.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.whatsticker.app.data.model.CapturedSticker
import com.whatsticker.app.data.model.StickerPack

@Database(
    entities = [CapturedSticker::class, StickerPack::class],
    version = 1,
    exportSchema = false
)
abstract class StickerLabDatabase : RoomDatabase() {
    abstract fun stickerDao(): StickerDao

    companion object {
        @Volatile
        private var INSTANCE: StickerLabDatabase? = null

        fun getInstance(context: Context): StickerLabDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    StickerLabDatabase::class.java,
                    "stickerlab_db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
