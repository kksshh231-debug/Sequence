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
import android.provider.CalendarContract.Reminders
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * CalendarContract 접근. 읽기는 원본을 건드리지 않는다. 쓰기는 사용자가 고른 일정 한 건
 * (추가·수정·삭제)과 교대근무 복사([copyShifts])뿐이다.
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
            ownerAccount = c.getString(8).orEmpty(),
        )
    }

    /**
     * 제목 추천용. 펼친 회차([Instances]) 대신 원본 행을 읽어 전체 기간을 가볍게 훑는다.
     * 날짜는 시작일(반복 일정은 첫 회차)이다. 조회에 실패하면 예외를 던진다.
     */
    fun queryEventTitles(calendarIds: Set<Long>, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, LocalDate>> {
        if (calendarIds.isEmpty()) return emptyList()
        return rows(
            Events.CONTENT_URI,
            arrayOf(Events.TITLE, Events.DTSTART, Events.ALL_DAY),
            "${Events.CALENDAR_ID} IN (${calendarIds.joinToString(",")}) AND ${Events.DELETED} = 0" +
                " AND ${Events.TITLE} IS NOT NULL AND ${Events.DTSTART} IS NOT NULL" +
                " AND (${Events.STATUS} IS NULL OR ${Events.STATUS} != ${Events.STATUS_CANCELED})" +
                " AND (${Events.CUSTOM_APP_PACKAGE} IS NULL OR ${Events.CUSTOM_APP_PACKAGE} != ?)",
            arrayOf(packageName),
        ) { c ->
            // 종일 일정은 UTC 자정으로 저장된다.
            val dateZone = if (c.getInt(2) == 1) ZoneOffset.UTC else zone
            c.getString(0) to Instant.ofEpochMilli(c.getLong(1)).atZone(dateZone).toLocalDate()
        }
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

    /** 편집 화면에 불러온 기존 일정. [isException]은 반복 일정에서 하루만 따로 고친 것. */
    data class StoredEvent(val calendarId: Long, val draft: SystemEventDraft, val isException: Boolean)

    /** 직접 일정을 넣을 수 있는 캘린더(읽기 전용 공휴일·구독과 교대근무 복사본 제외). */
    fun writableCalendars(calendars: List<DeviceCalendar> = queryCalendars()): List<DeviceCalendar> =
        calendars.filter { it.writable && !it.isShiftCalendar }

    /** 일정과 알림. 없거나 읽지 못하면 `null`. */
    fun loadEvent(eventId: Long): StoredEvent? = runCatching {
        val reminder = rows(
            Reminders.CONTENT_URI,
            arrayOf(Reminders.MINUTES),
            "${Reminders.EVENT_ID} = ?",
            arrayOf(eventId.toString()),
        ) { it.getInt(0) }.filter { it >= 0 }.minOrNull()
        rows(
            Events.CONTENT_URI,
            EVENT_COLUMNS,
            "${Events._ID} = ? AND ${Events.DELETED} = 0",
            arrayOf(eventId.toString()),
        ) { c ->
            val start = c.getLong(2)
            val allDay = c.getInt(5) == 1
            val end = if (c.isNull(3)) start + (durationMillis(c.getString(4)) ?: 0L) else c.getLong(3)
            val draft = draftTimes(start, end, allDay).copy(
                title = c.getString(1).orEmpty(),
                location = c.getString(7),
                description = c.getString(8),
                rrule = c.getString(6)?.ifBlank { null },
                reminderMinutes = reminder,
            )
            StoredEvent(c.getLong(0), draft, !c.isNull(9) || !c.isNull(10))
        }.firstOrNull()
    }.getOrNull()

    /** 새 일정의 id. 권한이 없거나 실패하면 `null`. */
    fun insertEvent(calendarId: Long, event: SystemEventDraft): Long? {
        val id = runCatching {
            val values = ContentValues().apply {
                put(Events.CALENDAR_ID, calendarId)
                put(Events.TITLE, event.title)
                put(Events.EVENT_LOCATION, event.location)
                put(Events.DESCRIPTION, event.description)
                putTiming(event)
            }
            ContentUris.parseId(requireNotNull(resolver.insert(Events.CONTENT_URI, values)))
        }.getOrNull() ?: return null
        // 일정은 이미 들어갔으므로 알림만 실패하면 성공으로 둔다(다시 저장하면 중복된다).
        runCatching { insertReminder(id, event.reminderMinutes) }
        return id
    }

    /** 바뀐 칸만 고친다. 알림을 바꿨으면 기존 알림을 모두 새것으로 교체한다. */
    fun updateEvent(eventId: Long, calendarId: Long, event: SystemEventDraft): Boolean = runCatching {
        val current = loadEvent(eventId)?.takeIf { it.calendarId == calendarId } ?: return false
        val plan = planUpdate(current.draft, event) ?: return false
        val values = ContentValues().apply {
            if (plan.title) put(Events.TITLE, event.title)
            if (plan.location) put(Events.EVENT_LOCATION, event.location)
            if (plan.description) put(Events.DESCRIPTION, event.description)
            plan.timing?.let { putTiming(it) }
        }
        if (values.size() > 0) {
            val uri = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
            if (resolver.update(uri, values, null, null) == 0) return false
        }
        if (plan.reminders) {
            resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()))
            insertReminder(eventId, event.reminderMinutes)
        }
        true
    }.getOrDefault(false)

    /** 반복 일정은 전체를 지운다. 하루만 따로 고친 일정은 그 회차만 취소 처리한다. */
    fun deleteEvent(eventId: Long): Boolean = runCatching {
        val current = loadEvent(eventId) ?: return false
        val uri = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
        if (current.isException) {
            val values = ContentValues().apply { put(Events.STATUS, Events.STATUS_CANCELED) }
            resolver.update(uri, values, null, null) > 0
        } else {
            resolver.delete(uri, null, null) > 0
        }
    }.getOrDefault(false)

    private fun ContentValues.putTiming(event: SystemEventDraft) {
        val timing = event.timing()
        put(Events.DTSTART, timing.start)
        put(Events.DTEND, timing.end)
        put(Events.DURATION, timing.duration)
        put(Events.ALL_DAY, if (timing.allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, timing.timeZone)
        put(Events.RRULE, event.rrule)
    }

    private fun insertReminder(eventId: Long, minutes: Int?) {
        if (minutes == null) return
        val values = ContentValues().apply {
            put(Reminders.EVENT_ID, eventId)
            put(Reminders.MINUTES, minutes)
            put(Reminders.METHOD, Reminders.METHOD_ALERT)
        }
        requireNotNull(resolver.insert(Reminders.CONTENT_URI, values))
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

        private val EVENT_COLUMNS = arrayOf(
            Events.CALENDAR_ID, Events.TITLE, Events.DTSTART, Events.DTEND, Events.DURATION, Events.ALL_DAY,
            Events.RRULE, Events.EVENT_LOCATION, Events.DESCRIPTION, Events.ORIGINAL_ID, Events.ORIGINAL_SYNC_ID,
        )

        private val CALENDAR_COLUMNS = arrayOf(
            Calendars._ID, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.CALENDAR_COLOR, Calendars.IS_PRIMARY, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.VISIBLE,
            Calendars.OWNER_ACCOUNT,
        )

        internal val INSTANCE_COLUMNS = arrayOf(
            Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
            Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.DESCRIPTION, Instances.DISPLAY_COLOR,
            Instances.CALENDAR_DISPLAY_NAME, Instances.CUSTOM_APP_PACKAGE, Instances.STATUS,
        )
    }
}
