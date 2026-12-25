package com.aglowhoo.beadline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 2026-12-25 は金曜 */
class CoreTest {
    private val today = LocalDate.of(2026, 12, 25)
    private fun d(day: Int) = LocalDate.of(2026, 12, day)
    private val done = Day(amount = 1)
    private val rest = Day(rest = true)

    private fun habit(
        records: Map<LocalDate, Day> = emptyMap(),
        created: LocalDate = d(1),
        rule: Rule = Rule(from = created),
        rules: List<Rule> = listOf(rule),
        pauses: List<Pause> = emptyList(),
        reminders: List<Int> = emptyList(),
        goal: Int? = null,
    ) = Habit("h", "読書", 0, goalDays = goal, createdOn = created, rules = rules, records = records, pauses = pauses, reminders = reminders)

    private fun days(range: IntRange, value: Day = done) = range.associate { d(it) to value }

    @Test fun cutoff() {
        assertEquals(d(24), logicalDate(LocalDateTime.of(2026, 12, 25, 1, 59), 120))
        assertEquals(d(25), logicalDate(LocalDateTime.of(2026, 12, 25, 2, 0), 120))
        assertEquals(d(25), logicalDate(LocalDateTime.of(2026, 12, 25, 0, 0), 0))
        assertEquals(LocalDate.of(2025, 12, 31), logicalDate(LocalDateTime.of(2026, 1, 1, 1, 0), 120))
    }

    @Test fun todayNotYetDoneKeepsStreak() {
        val h = habit(days(22..24), created = d(22))
        assertEquals(3, streak(h, today).current)
        assertEquals(4, streak(h.copy(records = days(22..25)), today).current)
    }

    @Test fun restPassesThrough() {
        val h = habit(mapOf(d(23) to done, d(24) to rest, d(25) to done), created = d(23))
        assertEquals(2, streak(h, today).current)
        assertEquals(0, streak(habit(days(23..25, rest), created = d(23)), today).current)
    }

    @Test fun missBreaksAndLongestStays() {
        val h = habit(days(1..10) + days(12..13))
        val s = streak(h, d(14))
        assertEquals(2, s.current)
        assertEquals(10, s.longest)
        assertEquals(13, streak(h.copy(records = days(1..13)), d(14)).current)
    }

    @Test fun weekdaysSkipWeekend() {
        val rule = Rule(from = d(18), freq = Freq.WEEKDAYS)
        val h = habit(mapOf(d(18) to done, d(21) to done), created = d(18), rule = rule)
        assertEquals(2, streak(h, d(21)).current)
        assertEquals(3, streak(h.copy(records = h.records + (d(19) to done)), d(21)).current)
    }

    @Test fun pauseDoesNotBreak() {
        val h = habit(days(1..5) + (d(25) to done), pauses = listOf(Pause(d(6), d(25))))
        assertEquals(6, streak(h, today).current)
    }

    @Test fun backfilledDayBeforeCreationDoesNotSkipGap() {
        val h = habit(mapOf(d(10) to done, d(25) to done), created = d(25))
        assertEquals(1, streak(h, today).current)
    }

    private fun weekly(created: LocalDate, n: Int = 3) = Rule(from = created, freq = Freq.WEEKLY, timesPerWeek = n)

    @Test fun weeklyCountsWeeks() {
        // 12/7〜13 と 12/14〜20 は3回ずつ。今週はまだ2回
        val records = days(7..9) + days(14..16) + days(21..22)
        val h = habit(records, created = d(7), rule = weekly(d(7)))
        assertEquals(2, streak(h, today).current)
        assertEquals(3, streak(h.copy(records = records + (d(23) to done)), today).current)
    }

    @Test fun weeklyNeedShrinksWithRest() {
        // 5日休むと、残り2日で足りる
        val h = habit(days(14..18, rest) + days(19..20), created = d(14), rule = weekly(d(14)))
        assertEquals(1, streak(h, d(20)).current)
        // 全部休みの週は通り抜ける
        val off = habit(days(7..9) + days(14..20, rest), created = d(7), rule = weekly(d(7)))
        assertEquals(1, streak(off, d(21)).current)
    }

    @Test fun weeklyThreadBreaksOnlyOnFailedWeeks() {
        val h = habit(days(7..9) + days(14..14), created = d(7), rule = weekly(d(7)))
        assertTrue(!threadBroken(h, d(12), today))
        assertTrue(threadBroken(h, d(16), today))
        assertTrue(!threadBroken(h, d(22), today))
    }

    @Test fun changingCountingUnitCutsStreak() {
        val rules = listOf(Rule(from = d(1)), weekly(d(14), 1))
        val h = habit(days(1..20), rules = rules)
        val s = streak(h, d(20))
        assertTrue(s.weekly)
        assertEquals(1, s.current)
    }

    @Test fun changingTargetKeepsThePast() {
        val rules = listOf(
            Rule(from = d(20), kind = Kind.AMOUNT, target = 8, unit = AmountUnit.CUP),
            Rule(from = d(25), kind = Kind.AMOUNT, target = 10, unit = AmountUnit.CUP),
        )
        val h = habit(mapOf(d(24) to Day(amount = 8), d(25) to Day(amount = 8)), created = d(24), rules = rules)
        assertTrue(h.isDone(d(24)))
        assertEquals(DayState.PENDING, dayState(h, d(25), today))
    }

    @Test fun rates() {
        // 月曜の朝は、まだ対象がない
        assertNull(rate(habit(created = d(21)), Period.WEEK, d(21)).percent)
        // 水曜は休み、木曜は未達、今日（金）は未達なので分母に入れない
        val h = habit(days(21..22) + (d(23) to rest), created = d(21))
        assertEquals(Rate(2, 3), rate(h, Period.WEEK, today))
        // 週に3回。今週1回で、金土日の3日が残る → まだ間に合う分は失敗にしない
        val w = habit(days(21..21), created = d(21), rule = weekly(d(21)))
        assertEquals(Rate(1, 1), rate(w, Period.WEEK, today))
    }

    @Test fun rateCountsRecordsBeforeCreation() {
        // 金曜に作って、水曜と木曜の分をあとから付けた
        val h = habit(days(23..24), created = d(25))
        assertEquals(Rate(2, 2), rate(h, Period.WEEK, today))
    }

    @Test fun overallDay() {
        val a = habit(days(24..24), created = d(20))
        val b = habit(emptyMap(), created = d(20))
        assertEquals(Overall(1, 2, 0), overall(listOf(a, b), d(24), today))
        assertTrue(overall(listOf(a), d(24), today).full)
        assertTrue(overall(listOf(habit(days(24..24, rest))), d(24), today).rest)
    }

    @Test fun goalIsAnnouncedOncePerStreak() {
        val h = habit(days(1..24), goal = 24)
        assertTrue(goalJustReached(h, d(24)))
        assertTrue(!goalJustReached(h.copy(goalReachedOn = d(24)), d(24)))
    }

    @Test fun reminders() {
        val h = habit(created = d(1), reminders = listOf(21 * 60))
        val noon = LocalDateTime.of(2026, 12, 25, 12, 0)
        assertEquals(LocalDateTime.of(2026, 12, 25, 21, 0), nextReminder(listOf(h), noon, 120))
        val finished = h.copy(records = days(25..25))
        assertEquals(LocalDateTime.of(2026, 12, 26, 21, 0), nextReminder(listOf(finished), noon, 120))
        assertNull(nextReminder(listOf(h.copy(pauses = listOf(Pause(d(20), null)))), noon, 120))
        assertEquals(1, dueReminders(listOf(h), noon, LocalDateTime.of(2026, 12, 25, 21, 1), 120).size)
        assertEquals(0, dueReminders(listOf(finished), noon, LocalDateTime.of(2026, 12, 25, 21, 1), 120).size)
        // 1時の知らせは、切り替えが2時なら前の日の分
        val late = habit(days(24..24), reminders = listOf(60))
        val night = LocalDateTime.of(2026, 12, 25, 0, 30)
        assertEquals(LocalDateTime.of(2026, 12, 26, 1, 0), nextReminder(listOf(late), night, 120))
    }

    @Test fun focusPlanRests() {
        assertEquals(listOf(25, 5, 25, 5, 25, 5, 25), focusPlan(4, 25, 5).map { it.minutes })
        assertEquals(Phase.LONG_BREAK, focusPlan(5, 25, 5)[7].phase)
        assertEquals(1, focusPlan(1, 25, 5).size)
    }

    @Test fun focusAdvances() {
        val m = 60_000L
        val s = newSession("s", null, 25, 5, 2, today, now = 0)
        assertEquals(0, advance(s, 24 * m).finishedSets)
        val first = advance(s, 25 * m)
        assertEquals(1, first.finishedSets)
        assertEquals(Phase.BREAK, first.session.step.phase)
        val all = advance(s, 999 * m)
        assertEquals(2, all.finishedSets)
        assertEquals(FocusStatus.FINISHED, all.session.status)
        val paused = s.pause(10 * m)
        assertEquals(15 * m, paused.remaining)
        assertEquals(0, advance(paused, 999 * m).finishedSets)
        assertEquals(20 * m + 15 * m, paused.resume(20 * m).endsAt)
        assertEquals(0, s.stop().doneSets)
    }

    @Test fun rebootCountsOnlyOnePhase() {
        val s = newSession("s", null, 25, 5, 4, today, now = 0)
        val r = afterReboot(s, 999 * 60_000L)
        assertEquals(1, r.finishedSets)
        assertEquals(FocusStatus.PAUSED, r.session.status)
        assertEquals(5 * 60_000L, r.session.remaining)
    }

    @Test fun heatmapMonthLabels() {
        fun date(m: Int, day: Int) = LocalDate.of(2026, m, day)
        // 左端の列の8月は、9月の字と近いので書かない
        assertEquals(
            listOf(2 to date(9, 1), 6 to date(10, 1), 10 to date(11, 1), 15 to date(12, 1)),
            monthLabels(date(8, 17), 19, today),
        )
        // 次の月まで離れていれば、左端にも始まりの月を書く
        assertEquals(listOf(0 to date(10, 5), 3 to date(11, 1)), monthLabels(date(10, 5), 6, today))
        // まだ来ていない1日は書かない
        assertEquals(listOf(0 to date(12, 7)), monthLabels(date(12, 7), 4, date(12, 31)))
    }
}
