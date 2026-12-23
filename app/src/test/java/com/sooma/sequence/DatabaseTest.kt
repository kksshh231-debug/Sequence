package com.sooma.sequence

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.data.ShiftDatabase
import com.shiftmaster.app.data.ShiftRepository
import com.shiftmaster.app.shift.ShiftPreset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

private fun context(): Context = ApplicationProvider.getApplicationContext()

private fun repository(db: ShiftDatabase) =
    ShiftRepository(db.shiftDao(), db.personalEventDao()) { block -> db.withTransaction { block() } }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DatabaseTest {

    private fun memoryDb() = Room.inMemoryDatabaseBuilder(context(), ShiftDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @Test
    fun personalEventCrudAndRange() = runBlocking {
        val db = memoryDb()
        val repo = repository(db)
        val day = LocalDate.of(2026, 12, 23)
        val id = repo.addPersonalEvent(PersonalEvent(epochDay = day.toEpochDay(), title = " 병원 ", memo = " "))
        repo.addPersonalEvent(PersonalEvent(epochDay = day.plusDays(40).toEpochDay(), title = "여행"))

        val saved = repo.personalEvents(day, day).single()
        assertEquals("병원", saved.title)
        assertNull(saved.memo)
        assertEquals("#0EA5E9", saved.colorHex)
        assertEquals(2, repo.observePersonalEvents(day, day.plusDays(40)).first().size)

        repo.updatePersonalEvent(saved.copy(title = "치과", startMinuteOfDay = 600, endMinuteOfDay = 660))
        assertEquals(600, repo.personalEvents(day, day).single().startMinuteOfDay)

        repo.deletePersonalEvent(id)
        assertEquals(0, repo.personalEvents(day, day).size)
        db.close()
    }

    @Test
    fun twoYearFillCoversEveryDay() = runBlocking {
        val db = memoryDb()
        val repo = repository(db)
        val preset = ShiftPreset.parse(File("src/main/assets/presets/korean_shift_presets.json").readText()).first()
        val from = LocalDate.of(2027, 1, 1)

        repo.applyPreset(preset, "A", from, from, true, emptyList(), years = 2)
        val days = repo.assignmentsBetween(from, from.plusYears(5)).map { it.epochDay }
        assertEquals(731, days.distinct().size) // 2027 + 2028(윤년)
        assertEquals(LocalDate.of(2028, 12, 31).toEpochDay(), days.max())

        repo.applyPreset(preset, "A", from, from, true, emptyList())
        assertEquals(365, repo.assignmentsBetween(from, from.plusYears(5)).size)
        db.close()
    }

    @Test
    fun migrationFromVersion1KeepsData() = migrateFrom(1)

    @Test
    fun migrationFromVersion2KeepsData() = migrateFrom(2)

    @Test
    fun migrationFromVersion3KeepsData() = migrateFrom(3)

    /** 내보낸 v1 스키마로 옛 DB를 만들고, Room이 열면서 검증·이전하게 한다. */
    private fun migrateFrom(version: Int) = runBlocking {
        val name = "migration$version.db"
        val schema = JSONObject(File("schemas/com.shiftmaster.app.data.ShiftDatabase/1.json").readText())
            .getJSONObject("database").getJSONArray("entities")
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                for (i in 0 until schema.length()) {
                    val entity = schema.getJSONObject(i)
                    val table = entity.getString("tableName")
                    val indices = entity.getJSONArray("indices")
                    val statements = listOf(entity.getString("createSql")) +
                        (0 until indices.length()).map { indices.getJSONObject(it).getString("createSql") }
                    statements.forEach { db.execSQL(it.replace("${'$'}{TABLE_NAME}", table)) }
                }
                if (version >= 2) ShiftDatabase.MIGRATION_1_2.migrate(db)
                if (version == 3) {
                    ShiftDatabase.MIGRATION_2_3.migrate(db)
                    db.execSQL(
                        "INSERT INTO personal_events (id, epochDay, title, startMinuteOfDay, memo, colorHex) " +
                            "VALUES (5, 100, '기존 일정', 600, '메모', '#EF4444')",
                    )
                }
                db.execSQL(
                    "INSERT INTO shift_types (id, name, startMinuteOfDay, endMinuteOfDay, colorArgb, " +
                        "alarmEnabled, alarmOffsetMinutes, alarmAtFixedTime, alarmMinuteOfDay, soundEnabled, " +
                        "vibrate, snoozeMinutes) VALUES (7, '주간', 480, 1020, 0, 1, 60, 0, 0, 1, 1, 10)",
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context()).name(name).callback(callback).build(),
        ).apply {
            writableDatabase
            close()
        }

        val db = Room.databaseBuilder(context(), ShiftDatabase::class.java, name)
            .addMigrations(ShiftDatabase.MIGRATION_1_2, ShiftDatabase.MIGRATION_2_3, ShiftDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        assertEquals("주간", db.shiftDao().getShiftTypes().single().name)
        if (version == 3) {
            assertEquals(
                PersonalEvent(5, 100, "기존 일정", 600, null, "메모", "#EF4444"),
                db.personalEventDao().getById(5),
            )
        }
        repository(db).addPersonalEvent(PersonalEvent(epochDay = 1, title = "확인"))
        assertEquals(1, db.personalEventDao().getBetween(0, 2).size)
        db.close()
    }
}
