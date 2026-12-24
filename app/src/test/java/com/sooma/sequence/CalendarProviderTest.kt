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
import com.shiftmaster.app.calendar.SystemEventDraft
import com.shiftmaster.app.calendar.copyEntry
import com.shiftmaster.app.export.IcsEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** Events·Reminders 표만 흉내 내는 제공자. 조건문은 실제 SQLite가 처리한다. */
class FakeCalendarProvider : ContentProvider() {
    lateinit var db: SQLiteDatabase
    var denied = false

    override fun onCreate(): Boolean {
        db = SQLiteDatabase.create(null)
        db.execSQL(
            "CREATE TABLE events (_id INTEGER PRIMARY KEY AUTOINCREMENT, calendar_id INTEGER, title TEXT, " +
                "dtstart INTEGER, dtend INTEGER, duration TEXT, allDay INTEGER, eventTimezone TEXT, rrule TEXT, " +
                "eventLocation TEXT, description TEXT, original_id TEXT, original_sync_id TEXT, " +
                "eventStatus INTEGER, customAppPackage TEXT, customAppUri TEXT, deleted INTEGER DEFAULT 0)",
        )
        db.execSQL(
            "CREATE TABLE reminders (_id INTEGER PRIMARY KEY AUTOINCREMENT, event_id INTEGER, " +
                "minutes INTEGER, method INTEGER)",
        )
        return true
    }

    private fun table(uri: Uri): String {
        if (denied) throw SecurityException("no permission")
        return uri.pathSegments.first()
    }

    private fun byId(uri: Uri, selection: String?, args: Array<out String>?) =
        if (uri.pathSegments.size > 1) "_id = ?" to arrayOf(uri.lastPathSegment!!) else selection to args

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor =
        db.query(table(uri), projection, selection, args, null, null, order)

    override fun insert(uri: Uri, values: ContentValues?): Uri =
        ContentUris.withAppendedId(uri, db.insert(table(uri), null, values))

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
        val (where, whereArgs) = byId(uri, selection, args)
        return db.delete(table(uri), where, whereArgs)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int {
        val (where, whereArgs) = byId(uri, selection, args)
        return db.update(table(uri), values, where, whereArgs)
    }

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

    private fun reminders(): List<Int> =
        provider.db.rawQuery("SELECT minutes FROM reminders ORDER BY minutes", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getInt(0)) }
        }

    @Test
    fun insertUpdateDeleteEvent() {
        val draft = SystemEventDraft("병원", from, from, 600, 660, location = "광주", reminderMinutes = 30)
        val id = repository.insertEvent(1, draft)!!
        assertEquals(draft, repository.loadEvent(id)!!.draft)
        assertEquals(listOf(30), reminders())

        val changed = draft.copy(title = "치과", rrule = "FREQ=WEEKLY", reminderMinutes = 10)
        assertTrue(repository.updateEvent(id, 1, changed))
        assertEquals(changed, repository.loadEvent(id)!!.draft)
        assertEquals(listOf(10), reminders())
        // 다른 캘린더 id로는 고치지 않는다.
        assertFalse(repository.updateEvent(id, 2, draft))

        assertTrue(repository.deleteEvent(id))
        assertNull(repository.loadEvent(id))
    }

    @Test
    fun missingPermissionReturnsFailureWithoutCrash() {
        provider.denied = true
        val draft = SystemEventDraft("x", from, from, null, null)
        assertNull(repository.insertEvent(1, draft))
        assertFalse(repository.updateEvent(1, 1, draft))
        assertFalse(repository.deleteEvent(1))
    }

    @Test
    fun eventTitlesSkipDeletedCanceledOwnAndOtherCalendars() {
        fun add(calendar: Int, title: String?, extra: String = "NULL, NULL, 0", start: Long = 0, allDay: Int = 1) {
            provider.db.execSQL(
                "INSERT INTO events (calendar_id, title, dtstart, allDay, eventStatus, customAppPackage, deleted) " +
                    "VALUES ($calendar, ${title?.let { "'$it'" }}, $start, $allDay, $extra)",
            )
        }
        add(1, "치과")
        add(2, "저녁", start = 54_000_000, allDay = 0) // 1970-01-01 15:00Z = 서울 1월 2일 0시
        add(1, "삭제", "NULL, NULL, 1")
        add(1, "취소", "2, NULL, 0")
        add(1, "복사", "NULL, 'com.sooma.sequence', 0")
        add(3, "다른 캘린더")
        add(1, null)

        val found = repository.queryEventTitles(setOf(1L, 2L), ZoneId.of("Asia/Seoul"))
        assertEquals(
            listOf("저녁" to LocalDate.of(1970, 1, 2), "치과" to LocalDate.of(1970, 1, 1)),
            found.sortedBy { it.first },
        )
    }
}
