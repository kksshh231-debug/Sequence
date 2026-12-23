package com.shiftmaster.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ShiftType::class, ShiftAssignment::class, WeeklyPattern::class, PersonalEvent::class],
    version = 4,
    exportSchema = true,
)
abstract class ShiftDatabase : RoomDatabase() {

    abstract fun shiftDao(): ShiftDao

    abstract fun personalEventDao(): PersonalEventDao

    companion object {
        private const val DB_NAME = "shiftmaster.db"

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shift_types ADD COLUMN category TEXT NOT NULL DEFAULT 'DAY'")
                db.execSQL("ALTER TABLE shift_types ADD COLUMN presetKey TEXT")
                db.execSQL("ALTER TABLE shift_assignments ADD COLUMN fromPreset INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** 개인 일정 테이블만 추가한다. 기존 데이터는 건드리지 않는다. */
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `personal_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, `startMinuteOfDay` INTEGER, `endMinuteOfDay` INTEGER, " +
                        "`memo` TEXT, `colorHex` TEXT)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_personal_events_epochDay` ON `personal_events` (`epochDay`)",
                )
            }
        }

        /** 개인 일정에 칸만 더한다(모두 NULL 허용). 기존 행은 그대로다. */
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE personal_events ADD COLUMN endEpochDay INTEGER")
                db.execSQL("ALTER TABLE personal_events ADD COLUMN location TEXT")
                db.execSQL("ALTER TABLE personal_events ADD COLUMN reminderMinutes INTEGER")
                db.execSQL("ALTER TABLE personal_events ADD COLUMN repeatRule TEXT")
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
                    // 파괴적 마이그레이션은 쓰지 않는다. 경로가 빠지면 데이터를 지우는 대신 실패한다.
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
    }
}
