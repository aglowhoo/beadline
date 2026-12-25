package com.aglowhoo.beadline.core

import java.time.LocalDate

enum class Phase { WORK, BREAK, LONG_BREAK }

data class Step(val phase: Phase, val minutes: Int)

const val LONG_BREAK_MINUTES = 15

/** 最後のセットのあとは休憩なし。5セット以上は、4セット目のあとを15分にする。 */
fun focusPlan(sets: Int, work: Int, rest: Int): List<Step> = buildList {
    for (i in 1..sets) {
        add(Step(Phase.WORK, work))
        if (i < sets) add(if (sets >= 5 && i == 4) Step(Phase.LONG_BREAK, LONG_BREAK_MINUTES) else Step(Phase.BREAK, rest))
    }
}

enum class FocusStatus { RUNNING, PAUSED, FINISHED, STOPPED }

data class FocusSession(
    val id: String,
    val habitId: String?,
    val work: Int,
    val rest: Int,
    val sets: Int,
    val startedOn: LocalDate,
    val status: FocusStatus = FocusStatus.RUNNING,
    val phaseIndex: Int = 0,
    val doneSets: Int = 0,
    /** 動いている間の、今の区切りが終わる時刻（壁時計のミリ秒） */
    val endsAt: Long = 0,
    /** 一時停止中の残り */
    val remaining: Long = 0,
    val resultSeen: Boolean = false,
) {
    val plan: List<Step> get() = focusPlan(sets, work, rest)
    val step: Step get() = plan[phaseIndex.coerceIn(0, plan.lastIndex)]
    val active: Boolean get() = status == FocusStatus.RUNNING || status == FocusStatus.PAUSED
    val minutesDone: Int get() = doneSets * work

    fun remainingAt(now: Long): Long = if (status == FocusStatus.PAUSED) remaining else (endsAt - now).coerceAtLeast(0)

    fun pause(now: Long): FocusSession =
        if (status != FocusStatus.RUNNING) this else copy(status = FocusStatus.PAUSED, remaining = remainingAt(now))

    fun resume(now: Long): FocusSession =
        if (status != FocusStatus.PAUSED) this else copy(status = FocusStatus.RUNNING, endsAt = now + remaining, remaining = 0)

    /** やりかけのセットは数えない */
    fun stop(): FocusSession = if (!active) this else copy(status = FocusStatus.STOPPED)
}

fun newSession(id: String, habitId: String?, work: Int, rest: Int, sets: Int, today: LocalDate, now: Long) =
    FocusSession(id, habitId, work, rest, sets, today, endsAt = now + work * 60_000L)

/** 過ぎた区切りを進める。finishedSets は、この呼び出しで終わった作業の数。 */
data class Advanced(val session: FocusSession, val finishedSets: Int)

fun advance(session: FocusSession, now: Long): Advanced {
    var s = session
    var finished = 0
    while (s.status == FocusStatus.RUNNING && now >= s.endsAt) {
        if (s.step.phase == Phase.WORK) {
            finished++
            s = s.copy(doneSets = s.doneSets + 1)
        }
        val next = s.phaseIndex + 1
        s = if (next >= s.plan.size) {
            s.copy(status = FocusStatus.FINISHED)
        } else {
            s.copy(phaseIndex = next, endsAt = s.endsAt + s.plan[next].minutes * 60_000L)
        }
    }
    return Advanced(s, finished)
}

/** 再起動をまたいだとき。終わっていた区切り1つだけを済みにして、次の区切りの頭で待つ。 */
fun afterReboot(session: FocusSession, now: Long): Advanced {
    if (session.status != FocusStatus.RUNNING || now < session.endsAt) return Advanced(session, 0)
    val one = advance(session.copy(), session.endsAt)
    val s = one.session
    if (s.status != FocusStatus.RUNNING) return one
    return Advanced(s.copy(status = FocusStatus.PAUSED, remaining = s.step.minutes * 60_000L), one.finishedSets)
}
