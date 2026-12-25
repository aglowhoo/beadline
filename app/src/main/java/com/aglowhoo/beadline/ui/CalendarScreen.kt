@file:OptIn(ExperimentalFoundationApi::class)

package com.aglowhoo.beadline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Overall
import com.aglowhoo.beadline.core.overall
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun CalendarScreen(
    habits: List<Habit>,
    today: LocalDate,
    month: YearMonth,
    selected: LocalDate,
    onMonth: (YearMonth) -> Unit,
    onSelect: (LocalDate) -> Unit,
    onToggle: (Habit, LocalDate) -> Unit,
    onLongPress: (Habit, LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val active = habits.filter { !it.paused }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Arrow("‹", stringResource(R.string.previous_month), true) { onMonth(month.minusMonths(1)) }
            Text(
                context.formatDate(month.atDay(1), R.string.pattern_month),
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
            )
            Arrow("›", stringResource(R.string.next_month), month < YearMonth.from(today)) { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            for (day in DayOfWeek.entries) {
                Text(
                    day.getDisplayName(TextStyle.SHORT, LocalContext.current.appLocale()),
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val rows = (lead + month.lengthOfMonth() + 6) / 7
        val summaries = (1..month.lengthOfMonth()).map { overall(active, month.atDay(it), today) }
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                for (column in 0..6) {
                    val index = row * 7 + column - lead
                    Box(Modifier.weight(1f).height(46.dp)) {
                        if (index in 0 until month.lengthOfMonth()) {
                            val date = month.atDay(index + 1)
                            val summary = summaries[index]
                            val full = summary.full && date <= today
                            DayCell(
                                date, today, summary, date == selected,
                                joinLeft = full && column > 0 && index > 0 && summaries[index - 1].full,
                                joinRight = full && column < 6 && index + 1 < summaries.size &&
                                    date < today && summaries[index + 1].full,
                                onSelect = { onSelect(date) },
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            context.formatDate(selected, R.string.pattern_header),
            Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            fontWeight = FontWeight.Bold,
        )
        // 始める前の日も、あとから付けられる
        for (habit in active.filter { !it.isPausedOn(selected) || selected in it.records }) {
            DayRow(habit, selected, { onToggle(habit, selected) }, { onLongPress(habit, selected) })
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Arrow(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).alpha(if (enabled) 1f else 0.35f).clickable(enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

/** 全部できた日は塗り、続けば線でつなぐ。途中は輪、休みは点線 */
@Composable
private fun DayCell(
    date: LocalDate,
    today: LocalDate,
    summary: Overall,
    isSelected: Boolean,
    joinLeft: Boolean,
    joinRight: Boolean,
    onSelect: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val paper = MaterialTheme.colorScheme.background
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    val blue = LocalThreadColorsValue(0)
    val future = date > today
    val full = summary.full && !future
    Box(
        Modifier.fillMaxSize()
            .clickable(!future, onClick = onSelect)
            .semantics { selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 16.dp.toPx()
            val line = 6.dp.toPx()
            if (joinLeft) drawLine(ink, Offset(0f, center.y), Offset(center.x, center.y), line)
            if (joinRight) drawLine(ink, center, Offset(size.width, center.y), line)
            when {
                future -> Unit
                full -> drawCircle(ink, r)
                summary.rest -> drawCircle(sub, r - 1.dp.toPx(), style = Stroke(
                    2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                ))
                summary.expected > 0 -> drawCircle(ink, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
            if (isSelected) drawCircle(blue, r + 3.5.dp.toPx(), style = Stroke(3.dp.toPx()))
        }
        Text(
            date.dayOfMonth.toString(),
            Modifier.alpha(if (future) 0.5f else 1f),
            color = if (full) paper else if (future) sub else ink,
            fontSize = 13.sp,
            fontWeight = if (full) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun DayRow(habit: Habit, date: LocalDate, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val color = LocalThreadColorsValue(habit.color)
    val paper = MaterialTheme.colorScheme.background
    val rule = habit.ruleAt(date)
    val record = habit.day(date)
    val done = habit.isDone(date)
    val description = when {
        record.rest -> stringResource(R.string.state_rest)
        done -> stringResource(R.string.state_done)
        else -> stringResource(R.string.record_habit, habit.name)
    }
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                if (done) drawCircle(color) else drawCircle(color, size.width / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                if (record.rest) moon(center, 14.dp.toPx(), color)
            }
            if (done) Check(paper, 14.dp, 2.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(habit.name)
            if (record.memo.isNotEmpty()) {
                Text(record.memo, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        if (rule.kind == Kind.AMOUNT && !record.rest) {
            Text(
                "${record.amount} / ${context.amountOf(rule.target, rule.unit!!)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}
