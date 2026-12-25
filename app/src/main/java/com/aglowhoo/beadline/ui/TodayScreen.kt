@file:OptIn(ExperimentalFoundationApi::class)

package com.aglowhoo.beadline.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.DayState
import com.aglowhoo.beadline.core.Freq
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.dayState
import com.aglowhoo.beadline.core.doneInWeek
import com.aglowhoo.beadline.core.streak
import com.aglowhoo.beadline.core.threadBroken
import java.time.LocalDate
import java.time.format.TextStyle

/** 過去6日の位置。幅が変わっても比で置く（基準は幅360dpのときの264dp） */
private val DayX = listOf(24f, 62f, 100f, 138f, 176f, 214f)
private const val THREAD_BASE = 264f

@Composable
fun TodayScreen(
    habits: List<Habit>,
    today: LocalDate,
    onOpen: (Habit) -> Unit,
    onTap: (Habit) -> Unit,
    onLongPress: (Habit) -> Unit,
    onPaused: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = habits.filter { !it.paused }
    val pausedCount = habits.size - active.size
    if (active.isEmpty()) {
        Empty(pausedCount, onAdd, onPaused, modifier)
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        item { DayHeader(today) }
        items(active, key = { it.id }) { habit ->
            HabitRow(habit, today, { onOpen(habit) }, { onTap(habit) }, { onLongPress(habit) })
        }
        item { LongPressHint() }
        if (pausedCount > 0) item { PausedLink(pausedCount, onPaused) }
        // 右下のボタンに最後の行が隠れないように
        item { Spacer(Modifier.height(88.dp)) }
    }
}

@Composable
private fun DayHeader(today: LocalDate) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(30.dp)) {
        val scale = (maxWidth - 96.dp) / THREAD_BASE
        DayX.forEachIndexed { i, x ->
            val date = today.minusDays(6L - i)
            Text(
                date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalContext.current.appLocale()),
                Modifier.offset(x = scale * x - 20.dp, y = 6.dp).width(40.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        Text(
            stringResource(R.string.tab_today),
            Modifier.offset(x = maxWidth - 80.dp, y = 6.dp).width(48.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun HabitRow(habit: Habit, today: LocalDate, onOpen: () -> Unit, onTap: () -> Unit, onLongPress: () -> Unit) {
    val color = LocalThreadColorsValue(habit.color)
    val hole = MaterialTheme.colorScheme.background
    val s = streak(habit, today)
    val todayState = dayState(habit, today, today)
    val joined = todayState == DayState.DONE || todayState == DayState.REST
    Box(
        Modifier.fillMaxWidth().height(100.dp)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val y = 56.dp.toPx()
            val width = size.width - 96.dp.toPx()
            val xs = DayX.map { it / THREAD_BASE * width }
            val states = (6 downTo 1).map { today.minusDays(it.toLong()) }
                .map { date -> date to dayState(habit, date, today) }
            // 抜けたところと、始める前の日のところは、糸が切れる
            val broken = states.map { (date, _) -> threadBroken(habit, date, today) }
            var from = 0f
            for (i in xs.indices) {
                thread(from, xs[i], y, color, solid = !broken[i] && (i == 0 || !broken[i - 1]))
                from = xs[i]
            }
            thread(from, width, y, color, solid = joined && !broken.last())
            states.forEachIndexed { i, (_, state) ->
                when (state) {
                    DayState.DONE -> drawCircle(color, 8.dp.toPx(), Offset(xs[i], y))
                    DayState.REST -> restKnot(Offset(xs[i], y), color, hole)
                    else -> Unit
                }
            }
        }
        Row(Modifier.padding(start = 20.dp, top = 10.dp, end = 108.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                habit.name,
                Modifier.weight(1f, fill = false),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (s.weekly) R.string.weeks else R.string.days, s.current),
                color = color,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 20.sp)
        }
        Tile(habit, today, color, onTap, onLongPress, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp))
    }
}

@Composable
fun LocalThreadColorsValue(index: Int): Color =
    com.aglowhoo.beadline.ui.theme.LocalThreadColors.current[index.coerceIn(0, 5)]

/** 右の面。押すと記録する。量の習慣は下から満ちる。習慣の画面でも使う */
@Composable
fun Tile(habit: Habit, today: LocalDate, color: Color, onTap: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.background
    val rule = habit.ruleAt(today)
    val record = habit.day(today)
    val rest = record.rest
    val done = habit.isDone(today)
    val weekly = rule.freq == Freq.WEEKLY
    val inWeek = if (weekly) doneInWeek(habit, today) else 0
    val target = when {
        rest -> 0f
        done -> 1f
        rule.kind == Kind.AMOUNT -> record.amount.toFloat() / rule.target
        weekly -> inWeek.toFloat() / rule.timesPerWeek
        else -> 0f
    }.coerceIn(0f, 1f)
    val fill by animateFloatAsState(target, tween(450), label = "fill")
    val label = if (rest) stringResource(R.string.undo_rest) else stringResource(R.string.record_habit, habit.name)
    val fillColor = if (done) color else color.copy(alpha = 0.36f).compositeOver(background)
    // 「やった」の習慣のまだの面は、点線の枠だけにする（薄いチェックは済みに見える）
    val open = !rest && !done && !weekly && rule.kind == Kind.CHECK
    Box(
        modifier
            .size(88.dp, 84.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (open) background else color.copy(alpha = 0.13f).compositeOver(background))
            .drawBehind {
                if (open) {
                    val line = 2.dp.toPx()
                    drawRoundRect(
                        color, Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
                        CornerRadius(24.dp.toPx() - line / 2),
                        style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                    )
                    return@drawBehind
                }
                val h = size.height * fill
                drawRect(fillColor, Offset(0f, size.height - h), Size(size.width, h))
            }
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val ink = MaterialTheme.colorScheme.onBackground
        when {
            rest -> Canvas(Modifier.size(48.dp)) { moon(center, 36.dp.toPx(), color) }
            done -> Check(background)
            rule.kind == Kind.AMOUNT -> Count(record.amount.toString(), stringResource(R.string.of_target, context.amountOf(rule.target, rule.unit!!)), ink)
            weekly -> Count(inWeek.toString(), stringResource(R.string.of_target, stringResource(R.string.times, rule.timesPerWeek)), ink)
            else -> Unit
        }
    }
}

@Composable
private fun Count(value: String, of: String, ink: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(value, color = ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp, maxLines = 1)
        Text(of, color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp, maxLines = 1)
    }
}

/** 記録の印は、文字を使わず線で描く */
@Composable
fun Check(color: Color, size: androidx.compose.ui.unit.Dp = 30.dp, width: androidx.compose.ui.unit.Dp = 4.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val path = Path().apply {
            moveTo(w * 0.14f, w * 0.54f)
            lineTo(w * 0.39f, w * 0.78f)
            lineTo(w * 0.86f, w * 0.26f)
        }
        drawPath(path, color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 長押しに気づくための一行 */
@Composable
private fun LongPressHint() {
    Text(
        stringResource(R.string.long_press_hint),
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
    )
}

@Composable
private fun PausedLink(count: Int, onClick: () -> Unit) {
    Text(
        stringResource(R.string.paused_count, count),
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
}

@Composable
private fun Empty(pausedCount: Int, onAdd: () -> Unit, onPaused: () -> Unit, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onBackground
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(120.dp))
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val c = center
            thread(0f, c.x - 24.dp.toPx(), c.y, sub, solid = false)
            drawCircle(ink, 22.dp.toPx(), c, style = Stroke(3.dp.toPx()))
            val a = 9.dp.toPx()
            drawLine(ink, Offset(c.x, c.y - a), Offset(c.x, c.y + a), 3.dp.toPx(), StrokeCap.Round)
            drawLine(ink, Offset(c.x - a, c.y), Offset(c.x + a, c.y), 3.dp.toPx(), StrokeCap.Round)
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.empty_title), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.empty_text), color = sub)
        Spacer(Modifier.height(28.dp))
        Button(onAdd, Modifier.fillMaxWidth().padding(horizontal = 72.dp).height(56.dp)) {
            Text(stringResource(R.string.add_habit), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (pausedCount > 0) PausedLink(pausedCount, onPaused)
    }
}
