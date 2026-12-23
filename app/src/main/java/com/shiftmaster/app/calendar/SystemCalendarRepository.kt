package com.shiftmaster.app.calendar

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import java.time.LocalDate
import java.time.ZoneId

/**
 * CalendarContract 접근. 읽기는 원본을 건드리지 않으며, 쓰기는 [copyShifts]뿐이고
 * 지우는 대상은 이 앱이 표시를 남긴 일정으로 한정한다.
 * 호출 전에 권한을 확인하고 백그라운드에서 실행한다.
 */
class SystemCalendarRepository(private val resolver: ContentResolver, private val packageName: String) {

    fun queryCalendars(): List<DeviceCalendar> = rows(Calendars.CONTENT_URI, CALENDAR_COLUMNS) { c ->
        DeviceCalendar(
            id = c.getLong(0),
            accountName = c.getString(1).orEmpty(),
            accountType = c.getString(2).orEmpty(),
            displayName = c.getString(3).orEmpty(),
            color = opaque(c.getInt(4)),
            isPrimary = c.getInt(5) == 1,
            accessLevel = c.getInt(6),
            visible = c.getInt(7) == 1,
        )
    }

    fun queryInstances(
        fromDate: LocalDate,
        toDate: LocalDate,
        enabledCalendarIds: Set<Long>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<SystemEvent> {
        if (enabledCalendarIds.isEmpty()) return emptyList()
        val (begin, end) = queryWindow(fromDate, toDate, zone)
        val uri = Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, begin)
        ContentUris.appendId(uri, end)
        val marks = enabledCalendarIds.joinToString(",") { "?" }
        return rows(
            uri.build(),
            INSTANCE_COLUMNS,
            "${Instances.CALENDAR_ID} IN ($marks)",
            enabledCalendarIds.map { it.toString() }.toTypedArray(),
        ) { readEvent(it) }
            .filterNotNull()
            .filter { val range = it.dates(zone); range.endInclusive >= fromDate && range.start <= toDate }
    }

    /** [INSTANCE_COLUMNS] 순서의 한 행. 취소된 일정과 이 앱이 복사해 둔 근무는 `null`. */
    internal fun readEvent(c: Cursor): SystemEvent? {
        if (c.getString(10) == packageName) return null
        if (!c.isNull(11) && c.getInt(11) == Events.STATUS_CANCELED) return null
        return SystemEvent(
            eventId = c.getLong(0),
            calendarId = c.getLong(1),
            title = c.getString(2).orEmpty().ifBlank { "(제목 없음)" },
            startMillis = c.getLong(3),
            endMillis = c.getLong(4),
            allDay = c.getInt(5) == 1,
            location = c.getString(6)?.ifBlank { null },
            description = c.getString(7)?.ifBlank { null },
            color = opaque(c.getInt(8)),
            calendarName = c.getString(9).orEmpty(),
        )
    }

    /** "시퀀스 교대근무" 로컬 캘린더의 id. 없으면 만든다. */
    fun ensureShiftCalendar(): Long {
        queryCalendars().firstOrNull { it.isShiftCalendar }?.let { return it.id }
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, DeviceCalendar.SHIFT_CALENDAR_ACCOUNT)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, DeviceCalendar.SHIFT_CALENDAR_ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, "sequence_shifts")
            put(Calendars.CALENDAR_DISPLAY_NAME, DeviceCalendar.SHIFT_CALENDAR_NAME)
            put(Calendars.CALENDAR_COLOR, 0xFF2563EB.toInt())
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, DeviceCalendar.SHIFT_CALENDAR_ACCOUNT)
            put(Calendars.CALENDAR_TIME_ZONE, ZoneId.systemDefault().id)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.VISIBLE, 1)
        }
        val created = requireNotNull(resolver.insert(uri, values)) { "calendar insert failed" }
        return ContentUris.parseId(created)
    }

    /**
     * [from]~[to] 근무를 [calendarId]에 쓴다. 같은 기간에 전에 복사한 일정은 새 것으로 바꾸고,
     * 제목·시각이 똑같은 일정이 이미 있으면 다시 넣지 않는다. 넣은 수를 돌려준다.
     */
    fun copyShifts(calendarId: Long, from: LocalDate, to: LocalDate, entries: List<CopyEntry>): Int {
        val calendar = arrayOf(calendarId.toString())
        val stale = rows(
            Events.CONTENT_URI,
            arrayOf(Events._ID, Events.CUSTOM_APP_URI),
            "${Events.CALENDAR_ID} = ? AND ${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.DELETED} = 0",
            calendar + packageName,
        ) { c -> c.getLong(0) to c.getString(1).orEmpty() }
            .filter { (_, tag) ->
                val day = tag.removePrefix(TAG_PREFIX).toLongOrNull() ?: return@filter false
                day in from.toEpochDay()..to.toEpochDay()
            }
        apply(
            stale.map { (id, _) ->
                ContentProviderOperation.newDelete(ContentUris.withAppendedId(Events.CONTENT_URI, id)).build()
            },
        )

        val existing = rows(
            Events.CONTENT_URI,
            arrayOf(Events.TITLE, Events.DTSTART, Events.DTEND),
            "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0",
            calendar,
        ) { c -> Triple(c.getString(0).orEmpty(), c.getLong(1), c.getLong(2)) }.toSet()
        val fresh = entries.filter { Triple(it.title, it.startMillis, it.endMillis) !in existing }
        apply(
            fresh.map { entry ->
                ContentProviderOperation.newInsert(Events.CONTENT_URI)
                    .withValue(Events.CALENDAR_ID, calendarId)
                    .withValue(Events.TITLE, entry.title)
                    .withValue(Events.DTSTART, entry.startMillis)
                    .withValue(Events.DTEND, entry.endMillis)
                    .withValue(Events.ALL_DAY, if (entry.allDay) 1 else 0)
                    .withValue(Events.EVENT_TIMEZONE, entry.timeZone)
                    .withValue(Events.DESCRIPTION, entry.description)
                    .withValue(Events.CUSTOM_APP_PACKAGE, packageName)
                    .withValue(Events.CUSTOM_APP_URI, TAG_PREFIX + entry.date.toEpochDay())
                    .build()
            },
        )
        return fresh.size
    }

    private fun apply(operations: List<ContentProviderOperation>) {
        operations.chunked(200).forEach { resolver.applyBatch(CalendarContract.AUTHORITY, ArrayList(it)) }
    }

    private fun <T> rows(
        uri: Uri,
        columns: Array<String>,
        selection: String? = null,
        args: Array<String>? = null,
        read: (Cursor) -> T,
    ): List<T> = requireNotNull(resolver.query(uri, columns, selection, args, null)) { "calendar query failed" }
        .use { c -> buildList { while (c.moveToNext()) add(read(c)) } }

    private fun opaque(color: Int): Int = color or 0xFF000000.toInt()

    companion object {
        private const val TAG_PREFIX = "sequence://shift/"

        private val CALENDAR_COLUMNS = arrayOf(
            Calendars._ID, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.CALENDAR_COLOR, Calendars.IS_PRIMARY, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.VISIBLE,
        )

        internal val INSTANCE_COLUMNS = arrayOf(
            Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
            Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.DESCRIPTION, Instances.DISPLAY_COLOR,
            Instances.CALENDAR_DISPLAY_NAME, Instances.CUSTOM_APP_PACKAGE, Instances.STATUS,
        )
    }
}
