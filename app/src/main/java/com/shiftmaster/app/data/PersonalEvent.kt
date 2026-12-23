package com.shiftmaster.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 근무와 별개인 개인 일정. 시간이 `null`이면 종일 일정이다. */
@Entity(tableName = "personal_events", indices = [Index("epochDay")])
data class PersonalEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val epochDay: Long,
    val title: String,
    val startMinuteOfDay: Int? = null,
    val endMinuteOfDay: Int? = null,
    val memo: String? = null,
    val colorHex: String? = "#0EA5E9",
    /** 여러 날 일정의 마지막 날. 하루짜리면 `null`. */
    val endEpochDay: Long? = null,
    val location: String? = null,
    /** 시작 몇 분 전에 알릴지. `null`이면 알림 없음. 종일 일정은 오전 9시 기준. */
    val reminderMinutes: Int? = null,
    /** [com.shiftmaster.app.calendar.RepeatRule]의 이름. `null`이면 반복 없음. */
    val repeatRule: String? = null,
)

/** 기간에 걸치는 일정. 반복 일정은 시작만 지났으면 모두 가져와 코드에서 펼친다. */
private const val RANGE =
    "SELECT * FROM personal_events WHERE epochDay <= :to " +
        "AND (repeatRule IS NOT NULL OR COALESCE(endEpochDay, epochDay) >= :from) " +
        "ORDER BY epochDay, startMinuteOfDay, id"

@Dao
interface PersonalEventDao {
    @Query(RANGE)
    fun observeBetween(from: Long, to: Long): Flow<List<PersonalEvent>>

    @Query(RANGE)
    suspend fun getBetween(from: Long, to: Long): List<PersonalEvent>

    @Query("SELECT * FROM personal_events ORDER BY epochDay, startMinuteOfDay, id")
    suspend fun getAll(): List<PersonalEvent>

    @Query("SELECT * FROM personal_events WHERE reminderMinutes IS NOT NULL")
    suspend fun getWithReminder(): List<PersonalEvent>

    @Query("SELECT * FROM personal_events WHERE id = :id")
    suspend fun getById(id: Long): PersonalEvent?

    @Insert
    suspend fun insert(event: PersonalEvent): Long

    @Update
    suspend fun update(event: PersonalEvent)

    @Query("DELETE FROM personal_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM personal_events")
    suspend fun deleteAll()
}
