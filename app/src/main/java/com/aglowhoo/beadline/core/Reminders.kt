package com.aglowhoo.beadline.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** その日の分の知らせが要るか。達成、休み、休止、対象外、今週の回数を満たした週は要らない。 */
fun needsReminder(h: Habit, date: LocalDate): Boolean {
    if (h.paused || h.isPausedOn(date) || h.isDone(date) || h.day(date).rest) return false
    val rule = h.ruleAt(date)
    if (rule.freq == Freq.WEEKLY) return doneInWeek(h, date) < rule.timesPerWeek
    return rule.includes(date)
}

private fun at(date: LocalDate, minute: Int): LocalDateTime = date.atTime(LocalTime.of(minute / 60, minute % 60))

/** 次に鳴らす時刻。なければ null */
fun nextReminder(habits: List<Habit>, now: LocalDateTime, cutoffMinutes: Int): LocalDateTime? {
    val active = habits.filter { !it.paused && it.reminders.isNotEmpty() }
    if (active.isEmpty()) return null
    for (offset in 0L..14L) {
        val day = now.toLocalDate().plusDays(offset)
        val next = active.flatMap { h -> h.reminders.map { h to at(day, it) } }
            .filter { (h, time) -> time > now && needsReminder(h, logicalDate(time, cutoffMinutes)) }
            .minOfOrNull { it.second }
        if (next != null) return next
    }
    return null
}

/** (after, now] に来た知らせのうち、今日の分でまだ要るもの。習慣ごとに1つ。 */
fun dueReminders(habits: List<Habit>, after: LocalDateTime, now: LocalDateTime, cutoffMinutes: Int): List<Habit> {
    val today = logicalDate(now, cutoffMinutes)
    return habits.filter { h ->
        needsReminder(h, today) && h.reminders.any { minute ->
            listOf(now.toLocalDate().minusDays(1), now.toLocalDate()).any { day ->
                val time = at(day, minute)
                time > after && time <= now && logicalDate(time, cutoffMinutes) == today
            }
        }
    }
}
