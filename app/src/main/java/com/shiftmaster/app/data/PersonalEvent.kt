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
)

private const val RANGE =
    "SELECT * FROM personal_events WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, startMinuteOfDay, id"

@Dao
interface PersonalEventDao {
    @Query(RANGE)
    fun observeBetween(from: Long, to: Long): Flow<List<PersonalEvent>>

    @Query(RANGE)
    suspend fun getBetween(from: Long, to: Long): List<PersonalEvent>

    @Insert
    suspend fun insert(event: PersonalEvent): Long

    @Update
    suspend fun update(event: PersonalEvent)

    @Query("DELETE FROM personal_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM personal_events")
    suspend fun deleteAll()
}
