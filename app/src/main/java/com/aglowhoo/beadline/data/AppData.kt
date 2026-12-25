package com.aglowhoo.beadline.data

import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.Habit

data class Settings(
    val cutoffMinutes: Int = 120,
    val focusWork: Int = 25,
    val focusBreak: Int = 5,
    val focusSets: Int = 4,
)

/** アプリの中身の全部。画面とバックアップはこれを見る。 */
data class AppData(
    val habits: List<Habit> = emptyList(),
    val sessions: List<FocusSession> = emptyList(),
    val settings: Settings = Settings(),
) {
    fun habit(id: String?): Habit? = habits.firstOrNull { it.id == id }

    /** 動いているか、一時停止中の集中 */
    val activeSession: FocusSession? get() = sessions.firstOrNull { it.active }

    /** 終わって、まだ結果を見ていない集中 */
    val unseenSession: FocusSession? get() = sessions.firstOrNull { !it.active && !it.resultSeen }
}
