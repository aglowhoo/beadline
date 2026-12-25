package com.aglowhoo.beadline.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aglowhoo.beadline.BeadlineApp
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 受け口の処理を、終わるまで端末に待ってもらいながら行う */
private fun BroadcastReceiver.work(context: Context, block: suspend (BeadlineApp) -> Unit) {
    val app = context.applicationContext as BeadlineApp
    val result = goAsync()
    app.scope.launch {
        try {
            block(app)
        } finally {
            result.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        when (intent.action) {
            REMINDER -> {
                val data = app.repository.read()
                Alarms.fireReminders(app, data)
                Alarms.scheduleReminder(app, data)
            }
            FOCUS -> app.focus.sync()
        }
    }

    companion object {
        const val REMINDER = "reminder"
        const val FOCUS = "focus"
    }
}

/** 通知のボタン。画面は開かない */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        when (intent.action) {
            RECORD -> {
                val id = intent.data?.lastPathSegment ?: return@work
                val date = LocalDate.ofEpochDay(intent.getLongExtra(DATE, 0))
                val habit = app.repository.read().habit(id) ?: return@work
                app.repository.addStep(habit, date)
                val data = app.repository.read()
                val after = data.habit(id) ?: return@work
                if (after.isDone(date)) {
                    Notifications.cancelReminder(app, id)
                } else {
                    Notifications.reminder(app, after, date, 12 * 60 * 60_000L)
                }
                Alarms.scheduleReminder(app, data)
            }
            PAUSE -> app.focus.pause()
            RESUME -> app.focus.resume()
            STOP -> app.focus.stop()
        }
    }

    companion object {
        const val RECORD = "record"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val STOP = "stop"
        const val DATE = "date"
    }
}

/** 再起動、更新、時刻の変更のあとに、登録し直す */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        Alarms.scheduleReminder(app, app.repository.read())
        app.focus.sync()
    }
}
