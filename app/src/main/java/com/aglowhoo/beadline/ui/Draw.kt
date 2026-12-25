package com.aglowhoo.beadline.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.DayState
import com.aglowhoo.beadline.core.monthLabels
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DayNameStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 休みの日の三日月（24x24） */
private val MoonPath: Path = PathParser().parsePathString(
    "M12 3a9 9 0 1 0 9 9c0-.46-.04-.92-.1-1.36a5.39 5.39 0 0 1-4.4 2.26 5.4 5.4 0 0 1-3.14-9.8c-.44-.06-.9-.1-1.36-.1z",
).toPath()

fun DrawScope.moon(center: Offset, size: Float, color: Color) {
    translate(center.x - size / 2, center.y - size / 2) {
        scale(size / 24f, pivot = Offset.Zero) { drawPath(MoonPath, color) }
    }
}

/** 糸の上の休みの印：丸の中の三日月 */
fun DrawScope.restKnot(center: Offset, color: Color, hole: Color) {
    drawCircle(hole, 10.dp.toPx(), center)
    drawCircle(color, 10.dp.toPx(), center, style = Stroke(2.dp.toPx()))
    moon(center, 13.2.dp.toPx(), color)
}

/** 糸。続いていないところは点線 */
fun DrawScope.thread(from: Float, to: Float, y: Float, color: Color, solid: Boolean = true) {
    // 実線は、隣の区切りと半ピクセルずつ重ねる（端をそろえるだけだと、境目がうっすら透ける）
    val overlap = if (solid) 0.5f else 0f
    drawLine(
        color, Offset(from - overlap, y), Offset(to + overlap, y), 3.dp.toPx(),
        cap = if (solid) StrokeCap.Butt else StrokeCap.Round,
        pathEffect = if (solid) null else PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx())),
    )
}

/** 目標の日数を粒で並べた輪。粒が細かくなりすぎる日数は、線の輪にする。 */
@Composable
fun BeadRing(done: Int, total: Int, color: Color, size: Dp, modifier: Modifier = Modifier, animate: Boolean = false) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val hole = MaterialTheme.colorScheme.background
    val progress = remember(animate) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) { progress.animateTo(1f, tween(1200, delayMillis = 200)) }
    Canvas(modifier.size(size)) {
        val radius = this.size.width / 2 - 18.dp.toPx()
        val ratio = (done.toFloat() / total).coerceIn(0f, 1f) * progress.value
        val beads = total in 2..120
        drawCircle(track, radius, style = Stroke((if (beads) 3 else 10).dp.toPx()))
        if (ratio > 0f) {
            drawArc(
                color, -90f, 360f * ratio, false,
                Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2),
                style = Stroke((if (beads) 3 else 10).dp.toPx(), cap = StrokeCap.Round),
            )
        }
        if (beads) {
            // 隣の粒と重ならない大きさ
            val r = minOf(9.dp.toPx(), (PI * radius / total).toFloat() * 0.8f)
            for (i in 0 until total) {
                val a = i.toDouble() / total * 2 * PI - PI / 2
                val c = Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
                val on = i < done && i < total * progress.value
                drawCircle(if (on) color else hole, r, c)
                drawCircle(if (on) color else line, r, c, style = Stroke(minOf(2.dp.toPx(), r / 2)))
            }
        }
    }
}

/** 月〜日を縦、週を横に並べる。上に月、左に曜日（月・水・金・日）を書く */
@Composable
fun Heatmap(today: LocalDate, color: Color, modifier: Modifier = Modifier, value: (LocalDate) -> Float) {
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    val weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY)
        .map { it to measurer.measure(it.getDisplayName(DayNameStyle.SHORT, context.appLocale()), style) }
    // 文字を大きくしている端末でも、月の字がマスに重ならない高さにする
    val header = with(LocalDensity.current) { weekdays.first().second.size.height.toDp() } + 4.dp
    Canvas(modifier.fillMaxWidth().height(header + 108.dp)) {
        val cell = 12.dp.toPx()
        val pitch = 16.dp.toPx()
        val top = header.toPx()
        // 左右に20dpずつ残して、左に曜日を書く
        val weeks = minOf(19, ((size.width - 40.dp.toPx()) / pitch).toInt())
        val left = (size.width - (weeks * pitch - 4.dp.toPx())) / 2
        val start = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks(weeks - 1L)
        for ((column, first) in monthLabels(start, weeks, today)) {
            val text = measurer.measure(context.formatDate(first, R.string.pattern_month_short), style)
            drawText(text, topLeft = Offset(minOf(left + column * pitch, size.width - text.size.width), 0f))
        }
        for ((day, text) in weekdays) {
            val middle = top + (day.value - 1) * pitch + cell / 2
            drawText(text, topLeft = Offset(left - 6.dp.toPx() - text.size.width, middle - text.size.height / 2f))
        }
        var date = start
        while (date <= today) {
            val i = (date.toEpochDay() - start.toEpochDay()).toInt()
            val v = value(date)
            drawRoundRect(
                if (v <= 0f) empty else lerp(empty, color, 0.25f + 0.75f * v.coerceAtMost(1f)),
                Offset(left + (i / 7) * pitch, top + (i % 7) * pitch),
                Size(cell, cell), CornerRadius(5.dp.toPx()),
            )
            date = date.plusDays(1)
        }
    }
}

/** ヒートマップに使う、1つの習慣の1日の濃さ */
fun dayValue(state: DayState, amount: Int, target: Int): Float = when (state) {
    DayState.DONE -> 1f
    DayState.PARTIAL, DayState.PENDING -> if (amount > 0) 0.6f * amount / target else 0f
    else -> 0f
}
