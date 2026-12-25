package com.aglowhoo.beadline.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aglowhoo.beadline.BeadlineApp
import com.aglowhoo.beadline.data.AppData
import com.aglowhoo.beadline.data.Repository
import com.aglowhoo.beadline.system.FocusController
import com.aglowhoo.beadline.system.Notifications
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BeadlineApp
    val repository: Repository = app.repository
    val focus: FocusController = app.focus

    /** null は、まだ読めていない */
    val data: StateFlow<AppData?> = repository.data.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun act(block: suspend Repository.() -> Unit) {
        viewModelScope.launch { repository.block() }
    }

    fun focusAct(block: suspend FocusController.() -> Unit) {
        viewModelScope.launch { focus.block() }
    }

    fun cancelReminder(habitId: String) = Notifications.cancelReminder(app, habitId)

    /** バックアップの読み込みのあとは、古い通知を消す */
    suspend fun afterImport() {
        Notifications.cancelAll(app)
        focus.sync()
    }
}
