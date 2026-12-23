package com.sooma.sequence

import android.app.Application
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import androidx.test.core.app.ApplicationProvider
import com.shiftmaster.app.calendar.SystemCalendarRepository
import com.shiftmaster.app.calendar.copyEntry
import com.shiftmaster.app.export.IcsEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** Events 표만 흉내 내는 제공자. 조건문은 실제 SQLite가 처리한다. */
class FakeCalendarProvider : ContentProvider() {
    lateinit var db: SQLiteDatabase

    override fun onCreate(): Boolean {
        db = SQLiteDatabase.create(null)
        db.execSQL(
            "CREATE TABLE events (_id INTEGER PRIMARY KEY AUTOINCREMENT, calendar_id INTEGER, title TEXT, " +
                "dtstart INTEGER, dtend INTEGER, allDay INTEGER, eventTimezone TEXT, description TEXT, " +
                "customAppPackage TEXT, customAppUri TEXT, deleted INTEGER DEFAULT 0)",
        )
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor =
        db.query("events", projection, selection, args, null, null, order)

    override fun insert(uri: Uri, values: ContentValues?): Uri =
        ContentUris.withAppendedId(uri, db.insert("events", null, values))

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int =
        db.delete("events", "_id = ?", arrayOf(ContentUris.parseId(uri).toString()))

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    override fun getType(uri: Uri): String? = null
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CalendarProviderTest {
    private val provider = Robolectric.buildContentProvider(FakeCalendarProvider::class.java)
        .create(CalendarContract.AUTHORITY).get()
    private val repository = SystemCalendarRepository(
        ApplicationProvider.getApplicationContext<Application>().contentResolver,
        "com.sooma.sequence",
    )
    private val from = LocalDate.of(2027, 1, 1)
    private val to = from.plusMonths(1).minusDays(1)

    private fun entry(date: LocalDate, title: String) =
        copyEntry(IcsEvent("x", title, date, 8 * 60, 17 * 60), ZoneId.of("Asia/Seoul"))

    private fun titles(): List<String> =
        provider.db.rawQuery("SELECT title FROM events ORDER BY title", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }

    @Test
    fun recopyReplacesOwnEventsOnly() {
        // 사용자가 직접 만든 일정과, 복사 기간 밖에 전에 복사한 근무.
        provider.db.execSQL("INSERT INTO events (calendar_id, title, dtstart, dtend) VALUES (1, '내 약속', 1, 2)")
        repository.copyShifts(1, from.minusMonths(1), from.minusDays(1), listOf(entry(from.minusDays(1), "지난달")))

        assertEquals(1, repository.copyShifts(1, from, to, listOf(entry(from, "주간"))))
        assertEquals(1, repository.copyShifts(1, from, to, listOf(entry(from, "야간"))))
        assertEquals(listOf("내 약속", "야간", "지난달"), titles())
    }

    @Test
    fun identicalEventIsNotDuplicatedWhenTagIsLost() {
        val entries = listOf(entry(from, "주간"))
        repository.copyShifts(1, from, to, entries)
        provider.db.execSQL("UPDATE events SET customAppPackage = NULL, customAppUri = NULL")
        assertEquals(0, repository.copyShifts(1, from, to, entries))
        assertEquals(listOf("주간"), titles())
    }

    @Test
    fun instanceRowsAreMappedAndOwnCopiesHidden() {
        val columns = arrayOf(
            "event_id", "calendar_id", "title", "begin", "end", "allDay", "eventLocation", "description",
            "displayColor", "calendar_displayName", "customAppPackage", "eventStatus",
        )
        val cursor = MatrixCursor(columns).apply {
            addRow(arrayOf<Any?>(1, 2, "", 10L, 20L, 1, "", null, 0x112233, "가족", null, null))
            addRow(arrayOf<Any?>(2, 2, "복사본", 10L, 20L, 0, null, null, 0, "가족", "com.sooma.sequence", null))
            addRow(arrayOf<Any?>(3, 2, "취소", 10L, 20L, 0, null, null, 0, "가족", null, Events.STATUS_CANCELED))
        }
        cursor.moveToFirst()
        val first = repository.readEvent(cursor)!!
        assertEquals("(제목 없음)", first.title)
        assertNull(first.location)
        assertEquals(0xFF112233.toInt(), first.color)
        cursor.moveToNext()
        assertNull(repository.readEvent(cursor))
        cursor.moveToNext()
        assertNull(repository.readEvent(cursor))
    }
}
