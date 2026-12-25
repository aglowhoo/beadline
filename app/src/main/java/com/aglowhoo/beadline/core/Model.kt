package com.aglowhoo.beadline.core

import java.time.LocalDate

enum class Kind { CHECK, AMOUNT }

enum class AmountUnit {
    TIME, MINUTE, CUP, PAGE;

    /** 1タップで増える量の初めの値 */
    val defaultStep: Int get() = if (this == MINUTE || this == PAGE) 10 else 1
}

enum class Freq { DAILY, WEEKDAYS, WEEKLY }

/** ある日から効く記録のしかた。変えても、それより前の日は前の規則で判定する。 */
data class Rule(
    val from: LocalDate,
    val kind: Kind = Kind.CHECK,
    val target: Int = 1,
    val unit: AmountUnit? = null,
    val freq: Freq = Freq.DAILY,
    /** bit0 が月曜 */
    val weekdays: Int = 0b0011111,
    val timesPerWeek: Int = 3,
) {
    fun sameAs(other: Rule): Boolean = copy(from = other.from) == other

    fun includes(date: LocalDate): Boolean =
        freq != Freq.WEEKDAYS || weekdays and (1 shl (date.dayOfWeek.value - 1)) != 0
}

data class Day(val amount: Int = 0, val rest: Boolean = false, val memo: String = "") {
    val isEmpty: Boolean get() = amount == 0 && !rest && memo.isEmpty()
}

/** 休止の期間。[from, until) */
data class Pause(val from: LocalDate, val until: LocalDate?) {
    operator fun contains(date: LocalDate): Boolean = date >= from && (until == null || date < until)
}

data class Habit(
    val id: String,
    val name: String,
    val color: Int,
    val step: Int = 1,
    val goalDays: Int? = null,
    val goalReachedOn: LocalDate? = null,
    val sortOrder: Int = 0,
    val createdOn: LocalDate,
    /** from の古い順。1件以上 */
    val rules: List<Rule>,
    val records: Map<LocalDate, Day> = emptyMap(),
    val pauses: List<Pause> = emptyList(),
    /** 0時からの分 */
    val reminders: List<Int> = emptyList(),
) {
    fun ruleAt(date: LocalDate): Rule = rules.lastOrNull { it.from <= date } ?: rules.first()

    fun isPausedOn(date: LocalDate): Boolean = pauses.any { date in it }

    val paused: Boolean get() = pauses.any { it.until == null }

    fun day(date: LocalDate): Day = records[date] ?: Day()

    fun isDone(date: LocalDate): Boolean {
        val d = records[date] ?: return false
        return !d.rest && d.amount >= ruleAt(date).target
    }

    /** 作成日と最初の記録の早いほう。これより前は対象外 */
    val startedOn: LocalDate by lazy {
        records.entries.filter { it.value.amount > 0 || it.value.rest }
            .minOfOrNull { it.key }?.let { minOf(it, createdOn) } ?: createdOn
    }
}
