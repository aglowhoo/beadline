package com.aglowhoo.beadline.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.LONG_BREAK_MINUTES
import com.aglowhoo.beadline.core.Phase
import com.aglowhoo.beadline.core.Step
import com.aglowhoo.beadline.core.focusPlan
import com.aglowhoo.beadline.data.Settings
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 始める前 */
@Composable
fun FocusSetup(
    habits: List<Habit>,
    settings: Settings,
    habitId: String?,
    onHabit: (String?) -> Unit,
    onStart: (habitId: String?, sets: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val habit = habits.firstOrNull { it.id == habitId && !it.paused }
    var sets by rememberSaveable(settings.focusSets) { mutableIntStateOf(settings.focusSets) }
    var picking by remember { mutableStateOf(false) }
    // 断られても集中は使える。知らせが出ないだけ
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onStart(habit?.id, sets)
    }
    val color = habit?.let { LocalThreadColorsValue(it.color) } ?: MaterialTheme.colorScheme.onBackground
    val plan = focusPlan(sets, settings.focusWork, settings.focusBreak)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        HabitTag(habit?.name ?: stringResource(R.string.focus_no_habit), color, "  ▾") { picking = true }
        Spacer(Modifier.height(44.dp))
        Text("%d:00".format(settings.focusWork), fontSize = 88.sp, fontWeight = FontWeight.ExtraLight, lineHeight = 100.sp)
        PlanBar(plan, color)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            FilledTonalButton({ sets = (sets - 1).coerceAtLeast(1) }) { Text("−", fontSize = 24.sp) }
            Text(
                stringResource(R.string.sets, sets),
                Modifier.width(120.dp),
                textAlign = TextAlign.Center,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            FilledTonalButton({ sets = (sets + 1).coerceAtMost(8) }) { Text("＋", fontSize = 24.sp) }
        }
        val lines = buildList {
            add(stringResource(R.string.focus_times, settings.focusWork, settings.focusBreak))
            if (sets >= 5) add(stringResource(R.string.focus_long_break, LONG_BREAK_MINUTES))
            add(stringResource(R.string.focus_total, context.minutesText(plan.sumOf { it.minutes })))
        }
        Text(
            lines.joinToString("\n"),
            Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(36.dp))
        Button(
            {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else onStart(habit?.id, sets)
            },
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(56.dp),
        ) { Text(stringResource(R.string.start), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        Spacer(Modifier.height(24.dp))
    }
    if (picking) {
        Sheet(stringResource(R.string.pick_habit), { picking = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (h in habits.filter { !it.paused }) {
                    PickItem(h.name, LocalThreadColorsValue(h.color), h.id == habit?.id) { onHabit(h.id); picking = false }
                }
                PickItem(stringResource(R.string.focus_no_habit), null, habit == null) { onHabit(null); picking = false }
            }
        }
    }
}

@Composable
private fun HabitTag(name: String, color: Color, suffix: String = "", onClick: (() -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(name + suffix, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PickItem(name: String, color: Color?, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (chosen) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val outline = MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            Modifier.size(14.dp).then(
                if (color != null) Modifier.background(color, CircleShape) else Modifier.border(2.dp, outline, CircleShape),
            ),
        )
        Spacer(Modifier.width(14.dp))
        Text(name, Modifier.weight(1f))
        if (chosen) Check(MaterialTheme.colorScheme.onBackground, 18.dp, 2.dp)
    }
}

/** 作業は太い帯、休憩は丸。幅は時間の長さ */
@Composable
private fun PlanBar(plan: List<Step>, color: Color) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val paper = MaterialTheme.colorScheme.background
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val y = size.height / 2
        drawLine(line, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        val gap = 4.dp.toPx()
        val left = 24.dp.toPx()
        val unit = (size.width - left * 2 - gap * (plan.size - 1)) / plan.sumOf { it.minutes }
        var x = left
        for (step in plan) {
            val w = step.minutes * unit
            if (step.phase == Phase.WORK) {
                drawRoundRect(color, Offset(x, y - 7.dp.toPx()), Size(w, 14.dp.toPx()), CornerRadius(7.dp.toPx()))
            } else {
                val r = (if (step.phase == Phase.LONG_BREAK) 6 else 3).dp.toPx()
                drawCircle(paper, r, Offset(x + w / 2, y))
                drawCircle(color, r, Offset(x + w / 2, y), style = Stroke(2.dp.toPx()))
            }
            x += w + gap
        }
    }
}

/** 作業中と休憩中 */
@Composable
fun FocusRunning(
    session: FocusSession,
    habit: Habit?,
    onDue: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = session.status == FocusStatus.RUNNING
    LaunchedEffect(session.endsAt, running) {
        while (running) {
            now = System.currentTimeMillis()
            if (now >= session.endsAt) {
                onDue()
                break
            }
            delay(250)
        }
    }
    val color = habit?.let { LocalThreadColorsValue(it.color) } ?: MaterialTheme.colorScheme.onBackground
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val length = session.step.minutes * 60_000L
    val left = session.remainingAt(now).coerceIn(0, length)
    val ratio = 1f - left.toFloat() / length
    val seconds = (left + 999) / 1000
    val work = session.step.phase == Phase.WORK
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        HabitTag(habit?.name ?: stringResource(R.string.focus_no_habit), color)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.width / 2 - 16.dp.toPx()
                drawCircle(track, radius, style = Stroke(3.dp.toPx()))
                drawArc(
                    color, -90f, 360f * ratio, false,
                    Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2),
                    style = Stroke(6.dp.toPx(), cap = StrokeCap.Round),
                )
                val a = ratio * 2 * PI - PI / 2
                drawCircle(color, 11.dp.toPx(), Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat()))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "%d:%02d".format(seconds / 60, seconds % 60),
                    fontSize = 72.sp,
                    fontWeight = FontWeight.ExtraLight,
                    lineHeight = 82.sp,
                )
                Text(
                    if (work) stringResource(R.string.set_progress, session.doneSets + 1, session.sets)
                    else stringResource(R.string.break_label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.padding(top = 24.dp, bottom = 36.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(session.sets) { i ->
                val current = work && i == session.doneSets
                val width = if (current) 44.dp else 16.dp
                Box(Modifier.size(width, 16.dp).clip(RoundedCornerShape(8.dp)).background(if (i < session.doneSets) color else track)) {
                    if (current) Box(Modifier.size(width * ratio, 16.dp).background(color))
                }
            }
        }
        Button(if (running) onPause else onResume, Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(56.dp)) {
            Text(
                stringResource(if (running) R.string.action_pause else R.string.action_resume),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
        TextButton(onStop, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).height(56.dp)) {
            Text(stringResource(R.string.action_stop), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** 終わったとき */
@Composable
fun FocusResult(
    session: FocusSession,
    habit: Habit?,
    onClose: () -> Unit,
    onMemo: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val color = habit?.let { LocalThreadColorsValue(it.color) } ?: MaterialTheme.colorScheme.onBackground
    val time = context.minutesText(session.minutesDone)
    val date: LocalDate = session.startedOn
    val minutesHabit = habit != null && habit.ruleAt(date).unit == AmountUnit.MINUTE
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = 124.dp.toPx()
                drawCircle(color, radius, style = Stroke(6.dp.toPx()))
                for (i in 0 until session.doneSets) {
                    val a = i.toDouble() / session.doneSets * 2 * PI - PI / 2
                    drawCircle(color, 15.dp.toPx(), Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat()))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(time, fontSize = 48.sp, fontWeight = FontWeight.Light, maxLines = 1)
                Text(
                    stringResource(R.string.sets_of, session.work, session.doneSets),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(30.dp))
        Text(
            if (habit != null && minutesHabit) stringResource(R.string.recorded_minutes, habit.name, time)
            else stringResource(R.string.focused_minutes, time),
            Modifier.padding(horizontal = 20.dp),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (habit?.isDone(date) == true) {
            Text(stringResource(R.string.done_today), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(56.dp))
        Button(onClose, Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(56.dp)) {
            Text(stringResource(R.string.close), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        if (onMemo != null) {
            TextButton(onMemo, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(56.dp)) {
                Text(stringResource(R.string.write_memo), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}
