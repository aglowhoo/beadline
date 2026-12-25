@file:OptIn(ExperimentalMaterial3Api::class)

package com.aglowhoo.beadline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.DayState
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Period
import com.aglowhoo.beadline.core.Rate
import com.aglowhoo.beadline.core.dayState
import com.aglowhoo.beadline.core.overall
import com.aglowhoo.beadline.core.rate
import com.aglowhoo.beadline.core.streak
import java.time.LocalDate

/** 休止中の習慣は、統計に入れない */
@Composable
fun StatsScreen(
    habits: List<Habit>,
    today: LocalDate,
    period: Period,
    onPeriod: (Period) -> Unit,
    onOpen: (Habit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = habits.filter { !it.paused }
    val rates = active.map { rate(it, period, today) }
    val total = rates.fold(Rate(0, 0), Rate::plus)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            val names = listOf(R.string.period_week, R.string.period_month, R.string.period_year)
            Period.entries.forEachIndexed { i, p ->
                SegmentedButton(
                    p == period, { onPeriod(p) }, SegmentedButtonDefaults.itemShape(i, names.size), icon = {},
                ) { Text(stringResource(names[i])) }
            }
        }
        Row(Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp)) {
            Text(percentText(total), Modifier.alignByBaseline(), fontSize = 44.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.overall_rate),
                Modifier.alignByBaseline(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 「—」が出ているときだけ、意味を書く
        if (total.percent == null || rates.any { it.percent == null }) {
            Text(
                stringResource(R.string.rate_none),
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        Heatmap(today, MaterialTheme.colorScheme.onBackground) { date ->
            val o = overall(active, date, today)
            if (o.expected == 0) 0f else o.done.toFloat() / o.expected
        }
        Spacer(Modifier.height(12.dp))
        active.forEachIndexed { i, habit ->
            val color = LocalThreadColorsValue(habit.color)
            val paper = MaterialTheme.colorScheme.background
            val s = streak(habit, today)
            val unit = if (s.weekly) R.string.weeks else R.string.days
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.fillMaxWidth().clickable { onOpen(habit) }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(habit.name, Modifier.weight(1f, fill = false), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Text(percentText(rates[i]), color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.lane_streaks, stringResource(unit, s.current), stringResource(unit, s.longest)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                // 直近30日の糸
                Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(12.dp)) {
                    val y = size.height / 2
                    drawLine(color.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                    val pitch = size.width / 30
                    val r = minOf(4.dp.toPx(), pitch * 0.4f)
                    for (j in 0 until 30) {
                        val date = today.minusDays(29L - j)
                        val c = Offset(pitch * (j + 0.5f), y)
                        when (dayState(habit, date, today)) {
                            DayState.DONE -> drawCircle(color, r, c)
                            DayState.MISS, DayState.PARTIAL, DayState.PENDING -> {
                                drawCircle(paper, r, c)
                                drawCircle(color, r, c, style = Stroke(1.5.dp.toPx()))
                            }
                            DayState.REST -> moon(c, r * 2.4f, color)
                            DayState.OFF -> Unit
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun percentText(rate: Rate): String = rate.percent?.let { stringResource(R.string.percent, it) } ?: "—"
