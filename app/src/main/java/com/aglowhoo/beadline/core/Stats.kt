package com.aglowhoo.beadline.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** 切り替え時刻までは前の日。 */
fun logicalDate(now: LocalDateTime, cutoffMinutes: Int): LocalDate =
    now.minusMinutes(cutoffMinutes.toLong()).toLocalDate()

fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

private fun dates(from: LocalDate, to: LocalDate): Sequence<LocalDate> =
    generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }

enum class DayState { DONE, PARTIAL, MISS, REST, OFF, PENDING }

fun dayState(h: Habit, date: LocalDate, today: LocalDate): DayState {
    val record = h.day(date)
    return when {
        record.rest -> DayState.REST
        h.isDone(date) -> DayState.DONE
        date < h.startedOn || h.isPausedOn(date) || !h.ruleAt(date).includes(date) -> DayState.OFF
        date >= today -> DayState.PENDING
        record.amount > 0 -> DayState.PARTIAL
        else -> DayState.MISS
    }
}

data class Streak(val current: Int, val longest: Int, val weekly: Boolean, val startedOn: LocalDate?)

/** 連続。休み・対象外・休止は通り抜ける。「日」と「週」を行き来したら、そこで区切る。 */
fun streak(h: Habit, today: LocalDate): Streak {
    val weekly = h.ruleAt(today).freq == Freq.WEEKLY
    // 今の数え方が続いている区間の始まり
    var from = h.startedOn
    for (i in h.rules.indices.reversed()) {
        if ((h.rules[i].freq == Freq.WEEKLY) != weekly && h.rules[i].from <= today) {
            from = h.rules.getOrNull(i + 1)?.from ?: h.startedOn
            break
        }
    }
    if (from > today) from = today
    return if (weekly) weekStreak(h, from, today) else dayStreak(h, from, today)
}

private fun dayStreak(h: Habit, from: LocalDate, today: LocalDate): Streak {
    var run = 0
    var longest = 0
    var runStart: LocalDate? = null
    for (date in dates(from, today)) {
        when (dayState(h, date, today)) {
            DayState.DONE -> {
                if (run == 0) runStart = date
                run++
                longest = maxOf(longest, run)
            }
            DayState.MISS, DayState.PARTIAL -> {
                run = 0
                runStart = null
            }
            else -> Unit
        }
    }
    return Streak(run, longest, false, runStart)
}

/** その週のうち、数に入れられる日 */
private fun usableDays(h: Habit, weekStart: LocalDate, from: LocalDate): List<LocalDate> =
    (0L..6L).map { weekStart.plusDays(it) }.filter { it >= from && !h.day(it).rest && !h.isPausedOn(it) }

private fun weekNeed(h: Habit, weekStart: LocalDate, usable: Int, today: LocalDate): Int =
    minOf(h.ruleAt(minOf(weekStart.plusDays(6), today)).timesPerWeek, usable)

private fun weekStreak(h: Habit, from: LocalDate, today: LocalDate): Streak {
    var run = 0
    var longest = 0
    var runStart: LocalDate? = null
    val thisWeek = today.weekStart()
    var week = from.weekStart()
    while (week <= thisWeek) {
        val usable = usableDays(h, week, from)
        val need = weekNeed(h, week, usable.size, today)
        val done = usable.count { it <= today && h.isDone(it) }
        if (need > 0) {
            if (done >= need) {
                if (run == 0) runStart = week
                run++
                longest = maxOf(longest, run)
            } else if (week != thisWeek) {
                run = 0
                runStart = null
            }
        }
        week = week.plusWeeks(1)
    }
    return Streak(run, longest, true, runStart)
}

/** 今日の画面の糸が、その日で切れるか。週にN回は、やらない日では切らず、足りなかった週だけ切る。 */
fun threadBroken(h: Habit, date: LocalDate, today: LocalDate): Boolean {
    if (date < h.startedOn) return true
    if (h.ruleAt(date).freq != Freq.WEEKLY) {
        return dayState(h, date, today).let { it == DayState.MISS || it == DayState.PARTIAL }
    }
    val week = date.weekStart()
    if (week == today.weekStart()) return false
    val usable = usableDays(h, week, h.startedOn)
    return usable.count { h.isDone(it) } < weekNeed(h, week, usable.size, today)
}

/** 今週に達成した回数 */
fun doneInWeek(h: Habit, today: LocalDate): Int =
    dates(today.weekStart(), today).count { h.isDone(it) }

fun totalDone(h: Habit, today: LocalDate): Int = h.records.keys.count { it <= today && h.isDone(it) }

enum class Period { WEEK, MONTH, YEAR }

data class Rate(val done: Int, val expected: Int) {
    /** 対象がまだないときは null */
    val percent: Int? get() = if (expected == 0) null else (done * 100 + expected / 2) / expected

    operator fun plus(other: Rate) = Rate(done + other.done, expected + other.expected)
}

fun periodStart(period: Period, today: LocalDate): LocalDate = when (period) {
    Period.WEEK -> today.weekStart()
    Period.MONTH -> today.withDayOfMonth(1)
    Period.YEAR -> today.withDayOfYear(1)
}

/** 達成率。分母に開始日（作成日と最初の記録の早いほう）より前は入れない。今日は達成したときだけ分母に入れる。 */
fun rate(h: Habit, period: Period, today: LocalDate): Rate {
    val start = periodStart(period, today)
    var done = 0
    var expected = 0
    // 日で数える規則の日
    for (date in dates(maxOf(start, h.startedOn), today)) {
        val rule = h.ruleAt(date)
        if (rule.freq == Freq.WEEKLY) continue
        when (dayState(h, date, today)) {
            DayState.DONE -> if (rule.includes(date) && !h.isPausedOn(date)) {
                done++
                expected++
            }
            DayState.MISS, DayState.PARTIAL -> expected++
            else -> Unit
        }
    }
    // 週にN回の週。週は、最後の日（今週は今日）が入る期間に数える
    val thisWeek = today.weekStart()
    var week = maxOf(start, h.startedOn).weekStart()
    while (week <= thisWeek) {
        val end = minOf(week.plusDays(6), today)
        if (end >= start && h.ruleAt(end).freq == Freq.WEEKLY) {
            val usable = usableDays(h, week, h.startedOn).filter { h.ruleAt(it).freq == Freq.WEEKLY }
            val need = weekNeed(h, week, usable.size, today)
            val got = minOf(usable.count { it <= today && h.isDone(it) }, need)
            done += got
            expected += if (week == thisWeek) {
                val left = usable.count { it >= today && !h.isDone(it) }
                maxOf(got, need - left)
            } else {
                need
            }
        }
        week = week.plusWeeks(1)
    }
    return Rate(done, expected)
}

/**
 * ヒートマップ（1列が1週）の上に書く月。返すのは、列の番号と、その月の日付。
 * その月の1日が入る列に書く。左端の列には、次の月の字と重ならないときだけ、始まりの月を書く。
 */
fun monthLabels(start: LocalDate, weeks: Int, today: LocalDate): List<Pair<Int, LocalDate>> {
    val firsts = (0 until weeks).mapNotNull { column ->
        dates(start.plusWeeks(column.toLong()), minOf(start.plusWeeks(column.toLong()).plusDays(6), today))
            .firstOrNull { it.dayOfMonth == 1 }
            ?.let { column to it }
    }
    return if (firsts.isEmpty() || firsts.first().first >= 3) listOf(0 to start) + firsts else firsts
}

/** 全部の習慣をまとめた1日。カレンダーとヒートマップに使う。 */
data class Overall(val done: Int, val expected: Int, val rested: Int) {
    val full: Boolean get() = expected > 0 && done >= expected
    val rest: Boolean get() = expected == 0 && rested > 0
}

fun overall(habits: List<Habit>, date: LocalDate, today: LocalDate): Overall {
    var done = 0
    var expected = 0
    var rested = 0
    for (h in habits) {
        val state = dayState(h, date, today)
        if (h.ruleAt(date).freq == Freq.WEEKLY) {
            // 週にN回は、やった日だけ数える
            if (state == DayState.DONE) {
                done++
                expected++
            } else if (state == DayState.REST) {
                rested++
            }
            continue
        }
        val scheduled = date >= h.startedOn && !h.isPausedOn(date) && h.ruleAt(date).includes(date)
        when {
            state == DayState.REST -> rested++
            !scheduled -> Unit
            state == DayState.DONE -> {
                done++
                expected++
            }
            else -> expected++
        }
    }
    return Overall(done, expected, rested)
}

/** 目標の日数に届いて、まだ知らせていないか */
fun goalJustReached(h: Habit, today: LocalDate): Boolean {
    val goal = h.goalDays ?: return false
    val s = streak(h, today)
    if (s.weekly || s.current < goal) return false
    val told = h.goalReachedOn ?: return true
    return s.startedOn != null && told < s.startedOn
}
