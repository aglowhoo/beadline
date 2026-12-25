package com.aglowhoo.beadline.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aglowhoo.beadline.MainActivity
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Phase
import com.aglowhoo.beadline.ui.amountOf
import java.time.LocalDate

object Notifications {
    private const val REMINDER = "reminder"
    private const val RUNNING = "focus_running"
    private const val PHASE = "focus_phase"
    private const val RUNNING_ID = 1
    private const val PHASE_ID = 2
    private const val REMINDER_ID = 3

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun createChannels(context: Context) {
        manager(context).createNotificationChannels(
            listOf(
                NotificationChannel(REMINDER, context.getString(R.string.channel_reminder), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(RUNNING, context.getString(R.string.channel_focus_running), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(PHASE, context.getString(R.string.channel_focus_phase), NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }

    private fun builder(context: Context, channel: String): Notification.Builder =
        Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(
                PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )

    private fun action(context: Context, title: Int, intent: Intent): Notification.Action =
        Notification.Action.Builder(
            null, context.getString(title),
            PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        ).build()

    /** timeout が過ぎたら（日付が切り替わったら）消す */
    fun reminder(context: Context, habit: Habit, date: LocalDate, timeout: Long) {
        val rule = habit.ruleAt(date)
        val text = if (rule.kind == Kind.AMOUNT) {
            val unit = rule.unit!!
            context.getString(R.string.reminder_amount, habit.day(date).amount, context.amountOf(rule.target, unit))
        } else {
            context.getString(R.string.reminder_check)
        }
        // 習慣ごとに別の通知にするため、data を分ける
        val record = Intent(context, ActionReceiver::class.java)
            .setAction(ActionReceiver.RECORD)
            .setData(Uri.parse("beadline://habit/${habit.id}"))
            .putExtra(ActionReceiver.DATE, date.toEpochDay())
        manager(context).notify(
            habit.id, REMINDER_ID,
            builder(context, REMINDER)
                .setContentTitle(habit.name)
                .setContentText(text)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(timeout)
                .addAction(action(context, R.string.action_record, record))
                .build(),
        )
    }

    fun cancelReminder(context: Context, habitId: String) = manager(context).cancel(habitId, REMINDER_ID)

    private fun focusIntent(context: Context, what: String) = Intent(context, ActionReceiver::class.java).setAction(what)

    fun focusRunning(context: Context, s: FocusSession, habitName: String?, now: Long) {
        val work = s.step.phase == Phase.WORK
        val set = minOf(s.doneSets + if (work) 1 else 0, s.sets)
        val title = context.getString(if (work) R.string.notify_focus else R.string.notify_break, set, s.sets)
        val running = s.status == FocusStatus.RUNNING
        val name = habitName ?: context.getString(R.string.focus_no_habit_short)
        val b = builder(context, RUNNING)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (running) {
            // 残りの時間は端末が数える
            b.setContentText(name).setUsesChronometer(true).setChronometerCountDown(true).setWhen(s.endsAt).setShowWhen(true)
            b.addAction(action(context, R.string.action_pause, focusIntent(context, ActionReceiver.PAUSE)))
        } else {
            val left = (s.remainingAt(now) + 999) / 1000
            b.setContentText(context.getString(R.string.notify_paused, name, left / 60, left % 60))
            b.addAction(action(context, R.string.action_resume, focusIntent(context, ActionReceiver.RESUME)))
        }
        b.addAction(action(context, R.string.action_stop, focusIntent(context, ActionReceiver.STOP)))
        manager(context).notify(RUNNING_ID, b.build())
    }

    fun cancelFocusRunning(context: Context) = manager(context).cancel(RUNNING_ID)

    fun phase(context: Context, title: String, text: String) {
        manager(context).notify(
            PHASE_ID,
            builder(context, PHASE).setContentTitle(title).setContentText(text).setAutoCancel(true).build(),
        )
    }

    fun cancelAll(context: Context) = manager(context).cancelAll()
}
