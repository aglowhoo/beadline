package com.aglowhoo.beadline.system

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Day
import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Phase
import com.aglowhoo.beadline.core.advance
import com.aglowhoo.beadline.core.afterReboot
import com.aglowhoo.beadline.core.newSession
import com.aglowhoo.beadline.data.AppData
import com.aglowhoo.beadline.data.Repository
import com.aglowhoo.beadline.data.toRow
import com.aglowhoo.beadline.data.toSession
import com.aglowhoo.beadline.ui.minutesText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** 集中の進行。画面、アラーム、通知のボタンが同じ入口を使う。 */
class FocusController(private val context: Context, private val repository: Repository) {
    private val mutex = Mutex()

    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    suspend fun start(habitId: String?, sets: Int) = mutex.withLock {
        val data = repository.read()
        if (data.activeSession != null) return@withLock
        val s = data.settings
        val session = newSession(
            UUID.randomUUID().toString(), habitId, s.focusWork, s.focusBreak, sets,
            repository.today(), System.currentTimeMillis(),
        )
        save(session, 0, data)
    }

    suspend fun pause() = change { s, now -> s.pause(now) }
    suspend fun resume() = change { s, now -> s.resume(now) }
    suspend fun stop() = change { s, _ ->
        // 終わったセットがなければ、結果の画面は出さない
        s.stop().copy(resultSeen = s.doneSets == 0)
    }

    /** 過ぎた区切りを進めて、通知とアラームを合わせる */
    suspend fun sync() = change { s, _ -> s }

    private suspend fun change(action: (FocusSession, Long) -> FocusSession) = mutex.withLock {
        val row = repository.sessionRow() ?: run {
            Notifications.cancelFocusRunning(context)
            Alarms.scheduleFocus(context, null)
            return@withLock
        }
        val data = repository.read()
        val now = System.currentTimeMillis()
        var session = row.toSession()
        val sameBoot = row.bootCount == bootCount()
        // 同じ起動の間は、起動からの時間で残りを出す（時計を変えても狂わない）
        if (sameBoot && session.status == FocusStatus.RUNNING) {
            session = session.copy(endsAt = now + (row.endsElapsed - SystemClock.elapsedRealtime()))
        }
        val moved = if (sameBoot) advance(session, now) else afterReboot(session, now)
        save(action(moved.session, now), moved.finishedSets, data)
        if (moved.finishedSets > 0 || moved.session.phaseIndex != session.phaseIndex) announce(moved.session, data)
    }

    private suspend fun save(session: FocusSession, finishedSets: Int, data: AppData) {
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime() + session.remainingAt(now)
        val habit = data.habit(session.habitId)
        var record: ((Day) -> Day)? = null
        if (finishedSets > 0 && habit != null) {
            val rule = habit.ruleAt(session.startedOn)
            record = when {
                rule.kind == Kind.CHECK -> { d -> d.copy(amount = 1, rest = false) }
                rule.unit == AmountUnit.MINUTE -> { d -> d.copy(amount = d.amount + session.work * finishedSets, rest = false) }
                else -> null
            }
        }
        repository.saveSession(session.toRow(elapsed, bootCount()), record)
        if (session.active) {
            Notifications.focusRunning(context, session, habit?.name, now)
            Alarms.scheduleFocus(context, session.endsAt.takeIf { session.status == FocusStatus.RUNNING })
        } else {
            Notifications.cancelFocusRunning(context)
            Alarms.scheduleFocus(context, null)
        }
    }

    private fun announce(s: FocusSession, data: AppData) {
        val habit = data.habit(s.habitId)
        val time = context.minutesText(s.minutesDone)
        when {
            s.status == FocusStatus.FINISHED -> Notifications.phase(
                context, context.getString(R.string.notify_finished),
                if (habit != null && habit.ruleAt(s.startedOn).unit == AmountUnit.MINUTE) {
                    context.getString(R.string.recorded_minutes, habit.name, time)
                } else {
                    context.getString(R.string.focused_minutes, time)
                },
            )
            s.step.phase == Phase.WORK -> Notifications.phase(
                context, context.getString(R.string.notify_work_start), habit?.name ?: "",
            )
            else -> Notifications.phase(
                context, context.getString(R.string.notify_break_start),
                context.getString(R.string.minutes, s.step.minutes),
            )
        }
    }
}
