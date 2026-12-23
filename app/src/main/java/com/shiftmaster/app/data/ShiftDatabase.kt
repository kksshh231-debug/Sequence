package com.shiftmaster.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ShiftType::class, ShiftAssignment::class, WeeklyPattern::class],
    version = 2,
    exportSchema = true,
)
abstract class ShiftDatabase : RoomDatabase() {

    abstract fun shiftDao(): ShiftDao

    companion object {
        private const val DB_NAME = "shiftmaster.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shift_types ADD COLUMN category TEXT NOT NULL DEFAULT 'DAY'")
                db.execSQL("ALTER TABLE shift_types ADD COLUMN presetKey TEXT")
                db.execSQL("ALTER TABLE shift_assignments ADD COLUMN fromPreset INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: ShiftDatabase? = null

        fun get(context: Context): ShiftDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShiftDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
