package com.aglowhoo.beadline

import android.app.Application
import com.aglowhoo.beadline.data.Repository
import com.aglowhoo.beadline.system.Alarms
import com.aglowhoo.beadline.system.FocusController
import com.aglowhoo.beadline.system.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BeadlineApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repository by lazy { Repository(this) }
    val focus by lazy { FocusController(this, repository) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        // 習慣や記録が変わるたびに、次の知らせを登録し直す
        scope.launch { repository.data.collectLatest { Alarms.scheduleReminder(this@BeadlineApp, it) } }
        scope.launch { focus.sync() }
    }
}
