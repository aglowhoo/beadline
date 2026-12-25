package com.aglowhoo.beadline.data

import android.content.Context
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Day
import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Freq
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Pause
import com.aglowhoo.beadline.core.Rule
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate

@Entity(tableName = "habit")
data class HabitRow(
    @PrimaryKey val id: String,
    val name: String,
    val color: Int,
    val step: Int,
    val goalDays: Int?,
    val goalReachedOn: LocalDate?,
    val sortOrder: Int,
    val createdOn: LocalDate,
)

@Entity(tableName = "habit_rule", primaryKeys = ["habitId", "fromDate"])
data class RuleRow(
    val habitId: String,
    val fromDate: LocalDate,
    val kind: Kind,
    val target: Int,
    val unit: AmountUnit?,
    val freq: Freq,
    val weekdays: Int,
    val timesPerWeek: Int,
)

@Entity(tableName = "day_record", primaryKeys = ["habitId", "date"])
data class RecordRow(val habitId: String, val date: LocalDate, val amount: Int, val rest: Boolean, val memo: String)

@Entity(tableName = "pause", primaryKeys = ["habitId", "fromDate"])
data class PauseRow(val habitId: String, val fromDate: LocalDate, val untilDate: LocalDate?)

@Entity(tableName = "reminder", primaryKeys = ["habitId", "minuteOfDay"])
data class ReminderRow(val habitId: String, val minuteOfDay: Int)

@Entity(tableName = "focus_session")
data class SessionRow(
    @PrimaryKey val id: String,
    val habitId: String?,
    val work: Int,
    val rest: Int,
    val sets: Int,
    val startedOn: LocalDate,
    val status: FocusStatus,
    val phaseIndex: Int,
    val doneSets: Int,
    val endsAt: Long,
    val remaining: Long,
    val resultSeen: Boolean,
    /** 時計を変えられても残りが狂わないように、起動からの時間でも持つ */
    val endsElapsed: Long,
    val bootCount: Int,
)

@Entity(tableName = "setting")
data class SettingRow(@PrimaryKey val key: String, val value: String)

class Converters {
    @ColumnTypeConverter fun fromDate(value: LocalDate?): Long? = value?.toEpochDay()
    @ColumnTypeConverter fun toDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)
}

fun SessionRow.toSession() = FocusSession(id, habitId, work, rest, sets, startedOn, status, phaseIndex, doneSets, endsAt, remaining, resultSeen)

fun FocusSession.toRow(endsElapsed: Long = 0, bootCount: Int = 0) =
    SessionRow(id, habitId, work, rest, sets, startedOn, status, phaseIndex, doneSets, endsAt, remaining, resultSeen, endsElapsed, bootCount)

fun Habit.toRow() = HabitRow(id, name, color, step, goalDays, goalReachedOn, sortOrder, createdOn)

fun Rule.toRow(habitId: String) = RuleRow(habitId, from, kind, target, unit, freq, weekdays, timesPerWeek)

@Dao
interface HabitDao {
    @Query("SELECT * FROM habit ORDER BY sortOrder, createdOn, id") suspend fun habits(): List<HabitRow>
    @Query("SELECT * FROM habit_rule ORDER BY fromDate") suspend fun rules(): List<RuleRow>
    @Query("SELECT * FROM day_record") suspend fun records(): List<RecordRow>
    @Query("SELECT * FROM pause ORDER BY fromDate") suspend fun pauses(): List<PauseRow>
    @Query("SELECT * FROM reminder ORDER BY minuteOfDay") suspend fun reminders(): List<ReminderRow>
    @Query("SELECT * FROM focus_session ORDER BY startedOn, id") suspend fun sessions(): List<SessionRow>
    @Query("SELECT * FROM setting") suspend fun settings(): List<SettingRow>

    @Query("SELECT * FROM day_record WHERE habitId = :habitId AND date = :date")
    suspend fun record(habitId: String, date: LocalDate): RecordRow?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM habit") suspend fun nextSortOrder(): Int

    @Upsert suspend fun upsert(row: HabitRow)
    @Upsert suspend fun upsert(row: RuleRow)
    @Upsert suspend fun upsert(row: RecordRow)
    @Upsert suspend fun upsert(row: PauseRow)
    @Upsert suspend fun upsert(row: ReminderRow)
    @Upsert suspend fun upsert(row: SessionRow)
    @Upsert suspend fun upsert(row: SettingRow)

    @Query("DELETE FROM day_record WHERE habitId = :habitId AND date = :date")
    suspend fun deleteRecord(habitId: String, date: LocalDate)
    @Query("DELETE FROM pause WHERE habitId = :habitId AND fromDate = :fromDate")
    suspend fun deletePause(habitId: String, fromDate: LocalDate)
    @Query("DELETE FROM reminder WHERE habitId = :habitId") suspend fun deleteReminders(habitId: String)

    @Query("DELETE FROM habit WHERE id = :id") suspend fun deleteHabitRow(id: String)
    @Query("DELETE FROM habit_rule WHERE habitId = :id") suspend fun deleteRules(id: String)
    @Query("DELETE FROM day_record WHERE habitId = :id") suspend fun deleteRecords(id: String)
    @Query("DELETE FROM pause WHERE habitId = :id") suspend fun deletePauses(id: String)
    @Query("UPDATE focus_session SET habitId = NULL WHERE habitId = :id") suspend fun unlinkSessions(id: String)

    @Query("DELETE FROM habit") suspend fun clearHabits()
    @Query("DELETE FROM habit_rule") suspend fun clearRules()
    @Query("DELETE FROM day_record") suspend fun clearRecords()
    @Query("DELETE FROM pause") suspend fun clearPauses()
    @Query("DELETE FROM reminder") suspend fun clearReminders()
    @Query("DELETE FROM focus_session") suspend fun clearSessions()
    @Query("DELETE FROM setting") suspend fun clearSettings()

    /** 全部を同じ時点で読む */
    @Transaction
    suspend fun read(): AppData {
        val rules = rules().groupBy { it.habitId }
        val records = records().groupBy { it.habitId }
        val pauses = pauses().groupBy { it.habitId }
        val reminders = reminders().groupBy { it.habitId }
        val values = settings().associate { it.key to it.value }
        val d = Settings()
        fun int(key: String, fallback: Int) = values[key]?.toIntOrNull() ?: fallback
        return AppData(
            habits = habits().mapNotNull { row ->
                val own = rules[row.id].orEmpty()
                if (own.isEmpty()) return@mapNotNull null
                Habit(
                    row.id, row.name, row.color, row.step, row.goalDays, row.goalReachedOn, row.sortOrder, row.createdOn,
                    rules = own.map { Rule(it.fromDate, it.kind, it.target, it.unit, it.freq, it.weekdays, it.timesPerWeek) },
                    records = records[row.id].orEmpty().associate { it.date to Day(it.amount, it.rest, it.memo) },
                    pauses = pauses[row.id].orEmpty().map { Pause(it.fromDate, it.untilDate) },
                    reminders = reminders[row.id].orEmpty().map { it.minuteOfDay },
                )
            },
            sessions = sessions().map { it.toSession() },
            settings = Settings(
                int("cutoffMinutes", d.cutoffMinutes), int("focusWork", d.focusWork),
                int("focusBreak", d.focusBreak), int("focusSets", d.focusSets),
            ),
        )
    }

    /** 1日の記録を、今ある値を読んで書き換える。空になったら消す。 */
    @Transaction
    suspend fun changeDay(habitId: String, date: LocalDate, change: (Day) -> Day) {
        val old = record(habitId, date)
        val next = change(old?.let { Day(it.amount, it.rest, it.memo) } ?: Day())
        if (next.isEmpty) deleteRecord(habitId, date)
        else upsert(RecordRow(habitId, date, next.amount, next.rest, next.memo))
    }

    /** 集中の進みと、その分の記録を一緒に保存する（二重に数えないように） */
    @Transaction
    suspend fun saveProgress(row: SessionRow, change: ((Day) -> Day)?) {
        upsert(row)
        if (change != null && row.habitId != null) changeDay(row.habitId, row.startedOn, change)
    }

    @Transaction
    suspend fun saveHabit(habit: HabitRow, rule: RuleRow?, reminders: List<Int>) {
        upsert(habit)
        if (rule != null) upsert(rule)
        deleteReminders(habit.id)
        reminders.forEach { upsert(ReminderRow(habit.id, it)) }
    }

    @Transaction
    suspend fun deleteHabit(id: String) {
        deleteHabitRow(id)
        deleteRules(id)
        deleteRecords(id)
        deletePauses(id)
        deleteReminders(id)
        unlinkSessions(id)
    }

    /** 全部を入れ替える。入れたものが読んだものと違えば、例外にして巻き戻す。 */
    @Transaction
    suspend fun replaceAll(data: AppData) {
        clearHabits()
        clearRules()
        clearRecords()
        clearPauses()
        clearReminders()
        clearSessions()
        clearSettings()
        for (h in data.habits) {
            upsert(h.toRow())
            h.rules.forEach { upsert(it.toRow(h.id)) }
            h.records.forEach { (date, d) -> upsert(RecordRow(h.id, date, d.amount, d.rest, d.memo)) }
            h.pauses.forEach { upsert(PauseRow(h.id, it.from, it.until)) }
            h.reminders.forEach { upsert(ReminderRow(h.id, it)) }
        }
        data.sessions.forEach { upsert(it.toRow()) }
        with(data.settings) {
            upsert(SettingRow("cutoffMinutes", cutoffMinutes.toString()))
            upsert(SettingRow("focusWork", focusWork.toString()))
            upsert(SettingRow("focusBreak", focusBreak.toString()))
            upsert(SettingRow("focusSets", focusSets.toString()))
        }
        val written = read()
        check(written.habits.associateBy { it.id } == data.habits.associateBy { it.id })
        check(written.sessions.toSet() == data.sessions.toSet() && written.settings == data.settings)
    }
}

@Database(
    entities = [HabitRow::class, RuleRow::class, RecordRow::class, PauseRow::class, ReminderRow::class, SessionRow::class, SettingRow::class],
    version = 1,
)
@ColumnTypeConverters(Converters::class)
abstract class HabitDatabase : RoomDatabase() {
    abstract fun dao(): HabitDao
}

fun openDatabase(context: Context): HabitDatabase =
    Room.databaseBuilder<HabitDatabase>(context.applicationContext, "habit.db")
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
