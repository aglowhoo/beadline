package com.aglowhoo.beadline.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.aglowhoo.beadline.MainActivity
import com.aglowhoo.beadline.core.dueReminders
import com.aglowhoo.beadline.core.logicalDate
import com.aglowhoo.beadline.core.nextReminder
import com.aglowhoo.beadline.data.AppData
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object Alarms {
    private const val PREFS = "alarms"
    private const val CHECKED = "reminderCheckedAt"

    private fun manager(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun broadcast(context: Context, what: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, AlarmReceiver::class.java).setAction(what),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun millis(time: LocalDateTime) = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** 次の知らせを1つだけ登録する */
    fun scheduleReminder(context: Context, data: AppData) {
        val am = manager(context)
        val intent = broadcast(context, AlarmReceiver.REMINDER)
        val next = nextReminder(data.habits, LocalDateTime.now(), data.settings.cutoffMinutes)
        if (next == null) {
            am.cancel(intent)
        } else if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(next), intent)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(next), intent)
        }
    }

    /** 知らせの時刻が来た。今日の分でまだ要るものを出す */
    fun fireReminders(context: Context, data: AppData) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nowMillis = System.currentTimeMillis()
        // 時計が戻されていたら、今に直す
        val checked = prefs.getLong(CHECKED, nowMillis - 60_000).let { if (it > nowMillis) nowMillis - 60_000 else it }
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        val after = LocalDateTime.ofInstant(Instant.ofEpochMilli(checked), zone)
        val cutoff = data.settings.cutoffMinutes
        val today = logicalDate(now, cutoff)
        val timeout = millis(today.plusDays(1).atStartOfDay().plusMinutes(cutoff.toLong())) - nowMillis
        dueReminders(data.habits, after, now, cutoff).forEach { Notifications.reminder(context, it, today, timeout) }
        prefs.edit().putLong(CHECKED, nowMillis).apply()
    }

    /** 集中の区切り。省電力中でも時刻どおりに起きる */
    fun scheduleFocus(context: Context, at: Long?) {
        val am = manager(context)
        val intent = broadcast(context, AlarmReceiver.FOCUS)
        if (at == null) {
            am.cancel(intent)
        } else if (am.canScheduleExactAlarms()) {
            val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), intent)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }
}
