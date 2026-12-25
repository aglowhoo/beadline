package com.aglowhoo.beadline.data

import android.content.Context
import android.util.AtomicFile
import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Day
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Freq
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Rule
import com.aglowhoo.beadline.core.logicalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** 追加と編集の画面の中身 */
data class HabitForm(
    val name: String = "",
    val color: Int = 0,
    val kind: Kind = Kind.CHECK,
    val target: Int = 10,
    val unit: AmountUnit = AmountUnit.TIME,
    val step: Int = AmountUnit.TIME.defaultStep,
    val freq: Freq = Freq.DAILY,
    val weekdays: Int = 0b0011111,
    val timesPerWeek: Int = 3,
    val goalDays: Int? = null,
    val reminders: List<Int> = emptyList(),
) {
    val valid: Boolean get() = name.isNotBlank() && (freq != Freq.WEEKDAYS || weekdays != 0)

    companion object {
        fun of(h: Habit, today: LocalDate): HabitForm {
            val r = h.ruleAt(today)
            return HabitForm(
                h.name, h.color, r.kind, if (r.kind == Kind.AMOUNT) r.target else 10, r.unit ?: AmountUnit.TIME,
                if (r.kind == Kind.AMOUNT) h.step else AmountUnit.TIME.defaultStep,
                r.freq, r.weekdays, r.timesPerWeek, h.goalDays, h.reminders,
            )
        }
    }
}

/** 書き込みの入口はここだけ。画面、通知、集中が使う。 */
class Repository(context: Context) {
    private val db = openDatabase(context)
    private val dao = db.dao()
    private val undo = AtomicFile(File(context.filesDir, "undo.json"))

    val data: Flow<AppData> = db.invalidationTracker
        .createFlow("habit", "habit_rule", "day_record", "pause", "reminder", "focus_session", "setting")
        .map { dao.read() }

    suspend fun read(): AppData = dao.read()

    suspend fun today(): LocalDate = logicalDate(LocalDateTime.now(), read().settings.cutoffMinutes)

    suspend fun save(existing: Habit?, form: HabitForm, today: LocalDate) {
        val id = existing?.id ?: UUID.randomUUID().toString()
        val amount = form.kind == Kind.AMOUNT
        val rule = Rule(
            today, form.kind, if (amount) form.target else 1, if (amount) form.unit else null,
            form.freq, form.weekdays, form.timesPerWeek,
        )
        val goal = if (form.freq == Freq.WEEKLY) null else form.goalDays
        val row = HabitRow(
            id, form.name.trim(), form.color, if (amount) form.step else 1, goal,
            existing?.goalReachedOn.takeIf { existing?.goalDays == goal },
            existing?.sortOrder ?: dao.nextSortOrder(), existing?.createdOn ?: today,
        )
        val changed = existing == null || !existing.ruleAt(today).sameAs(rule)
        dao.saveHabit(row, if (changed) rule.toRow(id) else null, form.reminders.distinct().sorted())
    }

    /** 1回分を足す。目標で止める。休みにしていた日は、休みを外す。 */
    /** 1回分を足して、足す前の量を返す（取り消しに使う） */
    suspend fun addStep(habit: Habit, date: LocalDate): Int {
        val target = habit.ruleAt(date).target
        var before = 0
        dao.changeDay(habit.id, date) {
            before = it.amount
            val next = if (it.amount >= target) it.amount else minOf(target, it.amount + habit.step)
            it.copy(amount = next, rest = false)
        }
        return before
    }

    suspend fun setAmount(habitId: String, date: LocalDate, amount: Int) =
        dao.changeDay(habitId, date) { it.copy(amount = amount, rest = if (amount > 0) false else it.rest) }

    suspend fun setRest(habitId: String, date: LocalDate, rest: Boolean) =
        dao.changeDay(habitId, date) { it.copy(rest = rest) }

    suspend fun setMemo(habitId: String, date: LocalDate, memo: String) =
        dao.changeDay(habitId, date) { it.copy(memo = memo.trim()) }

    suspend fun pause(habit: Habit, today: LocalDate) {
        if (!habit.paused) dao.upsert(PauseRow(habit.id, today, null))
    }

    suspend fun resume(habit: Habit, today: LocalDate) {
        val open = habit.pauses.firstOrNull { it.until == null } ?: return
        if (open.from >= today) dao.deletePause(habit.id, open.from)
        else dao.upsert(PauseRow(habit.id, open.from, today))
    }

    suspend fun delete(id: String) = dao.deleteHabit(id)

    /** 目標の達成を知らせた日を残す。goal を変えると次の目標になる。 */
    suspend fun setGoal(habit: Habit, goal: Int?, reachedOn: LocalDate?) =
        dao.upsert(habit.toRow().copy(goalDays = goal, goalReachedOn = reachedOn))

    suspend fun setSetting(key: String, value: Int) = dao.upsert(SettingRow(key, value.toString()))

    /** 動いているか、一時停止中の集中 */
    suspend fun sessionRow(): SessionRow? =
        dao.sessions().firstOrNull { it.status == FocusStatus.RUNNING || it.status == FocusStatus.PAUSED }

    suspend fun saveSession(row: SessionRow, change: ((Day) -> Day)? = null) = dao.saveProgress(row, change)

    suspend fun markSessionSeen(id: String) {
        dao.sessions().firstOrNull { it.id == id }?.let { dao.upsert(it.copy(resultSeen = true)) }
    }

    // ---- バックアップ ----

    val canUndoImport: Boolean get() = undo.baseFile.exists()

    /** 今の内容を控えに残してから、読み込んだ内容に入れ替える。 */
    suspend fun import(next: AppData) {
        val current = Backup.write(read())
        val out = undo.startWrite()
        try {
            out.write(current.toByteArray())
            undo.finishWrite(out)
        } catch (e: Exception) {
            undo.failWrite(out)
            throw e
        }
        // 読み直せない控えなら、ここでやめる
        Backup.read(undo.readFully().decodeToString())
        dao.replaceAll(next)
    }

    /** 読み込む前に戻す。1回だけ。 */
    suspend fun undoImport() {
        dao.replaceAll(Backup.read(undo.readFully().decodeToString()))
        undo.delete()
    }
}
