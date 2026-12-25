@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.aglowhoo.beadline.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Freq
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.data.HabitForm
import com.aglowhoo.beadline.ui.theme.LocalThreadColors
import java.time.DayOfWeek
import java.time.format.TextStyle

private val GoalChoices = listOf(30, 66, 100)

/** 単位を選んだときの、目標の初めの値 */
private fun defaultTarget(unit: AmountUnit) = when (unit) {
    AmountUnit.CUP -> 8
    AmountUnit.MINUTE -> 30
    AmountUnit.TIME, AmountUnit.PAGE -> 10
}

@Composable
fun FormScreen(initial: HabitForm, editing: Boolean, onClose: () -> Unit, onSave: (HabitForm) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var color by rememberSaveable { mutableStateOf(initial.color) }
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var target by rememberSaveable { mutableStateOf(initial.target) }
    var unit by rememberSaveable { mutableStateOf(initial.unit) }
    var step by rememberSaveable { mutableStateOf(initial.step) }
    var freq by rememberSaveable { mutableStateOf(initial.freq) }
    var weekdays by rememberSaveable { mutableStateOf(initial.weekdays) }
    var times by rememberSaveable { mutableStateOf(initial.timesPerWeek) }
    var goal by rememberSaveable { mutableStateOf(initial.goalDays ?: 0) }
    var reminders by rememberSaveable { mutableStateOf(ArrayList(initial.reminders)) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var pickingGoal by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val threads = LocalThreadColors.current
    val thread = threads[color]
    val form = HabitForm(name, color, kind, target, unit, step, freq, weekdays, times, goal.takeIf { it > 0 }, reminders)
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { denied = !it }

    Scaffold(
        topBar = {
            TopBar(
                stringResource(if (editing) R.string.edit_habit else R.string.add_habit),
                onBack = onClose,
            ) {
                Button({ onSave(form) }, Modifier.padding(end = 8.dp), enabled = form.valid) {
                    Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                name,
                { name = it.take(40) },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                label = { Text(stringResource(R.string.name)) },
                placeholder = { Text(stringResource(R.string.name_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Label(R.string.color)
            ThreadRow(thread) {
                threads.forEachIndexed { i, c ->
                    val description = stringResource(R.string.color_number, i + 1)
                    Box(
                        Modifier.size(40.dp)
                            .then(if (color == i) Modifier.border(3.dp, c, CircleShape).padding(6.dp) else Modifier)
                            .background(c, CircleShape)
                            .selectable(color == i, role = Role.RadioButton) { color = i }
                            .semantics { contentDescription = description },
                    )
                }
            }

            Label(R.string.how_to_record)
            Segments(
                listOf(Kind.CHECK to stringResource(R.string.kind_check), Kind.AMOUNT to stringResource(R.string.kind_amount)),
                kind,
            ) { kind = it }
            if (kind == Kind.AMOUNT) {
                Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
                    NumberStepper(target, 1..99_999, unit.defaultStep.coerceAtMost(5), stringResource(R.string.done_at, context.unitName(unit))) {
                        target = it
                    }
                }
                Chips {
                    for (u in AmountUnit.entries) {
                        FilterChip(
                            unit == u,
                            {
                                if (unit != u) {
                                    unit = u
                                    target = defaultTarget(u)
                                    step = u.defaultStep
                                }
                            },
                            { Text(context.unitName(u)) },
                        )
                    }
                }
                Label(R.string.step_label)
                Row(Modifier.padding(start = 16.dp)) {
                    NumberStepper(step, 1..99_999, 1, context.unitName(unit)) { step = it }
                }
            }

            Label(R.string.repeat)
            Segments(
                listOf(
                    Freq.DAILY to stringResource(R.string.every_day),
                    Freq.WEEKDAYS to stringResource(R.string.on_weekdays),
                    Freq.WEEKLY to stringResource(R.string.times_a_week),
                ),
                freq,
            ) { freq = it }
            when (freq) {
                Freq.WEEKDAYS -> Box(Modifier.padding(top = 14.dp)) {
                    ThreadRow(thread) {
                        for (day in DayOfWeek.entries) {
                            val bit = 1 shl (day.value - 1)
                            val on = weekdays and bit != 0
                            Box(
                                Modifier.size(40.dp)
                                    .background(if (on) thread else MaterialTheme.colorScheme.background, CircleShape)
                                    .border(2.dp, thread, CircleShape)
                                    .toggleable(on, role = Role.Checkbox) { weekdays = weekdays xor bit },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    day.getDisplayName(TextStyle.SHORT, LocalContext.current.appLocale()),
                                    color = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Freq.WEEKLY -> Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
                    NumberStepper(times, 1..6, 1, stringResource(R.string.per_week)) { times = it }
                }
                Freq.DAILY -> Unit
            }

            if (freq != Freq.WEEKLY) {
                Label(R.string.goal_days)
                Chips {
                    FilterChip(goal == 0, { goal = 0 }, { Text(stringResource(R.string.no_goal)) })
                    for (g in GoalChoices) {
                        FilterChip(goal == g, { goal = g }, { Text(stringResource(R.string.days, g)) })
                    }
                    val custom = goal > 0 && goal !in GoalChoices
                    FilterChip(
                        custom, { pickingGoal = true },
                        { Text(if (custom) stringResource(R.string.days, goal) else stringResource(R.string.other_days)) },
                    )
                }
            }

            Label(R.string.reminders)
            for (minute in reminders) {
                val text = timeText(minute)
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    IconAction(
                        com.aglowhoo.beadline.R.drawable.ic_close,
                        stringResource(R.string.remove_time, text),
                        { reminders = ArrayList(reminders - minute) },
                    )
                }
            }
            OutlinedButton(
                {
                    pickingTime = true
                    if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                Modifier.padding(start = 16.dp),
                enabled = reminders.size < 3,
            ) { Text(stringResource(R.string.add_time)) }
            if (denied && reminders.isNotEmpty()) {
                Text(
                    stringResource(R.string.no_notification_permission),
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = listOf(8, 12, 21)[reminders.size.coerceAtMost(2)], is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton({
                    reminders = ArrayList((reminders + (state.hour * 60 + state.minute)).distinct().sorted())
                    pickingTime = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ pickingTime = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (pickingGoal) {
        var value by remember { mutableStateOf(if (goal > 0) goal else 30) }
        AlertDialog(
            onDismissRequest = { pickingGoal = false },
            title = { Text(stringResource(R.string.goal_days)) },
            text = { NumberStepper(value, 1..999, 1, stringResource(R.string.unit_days_label)) { value = it } },
            confirmButton = { TextButton({ goal = value; pickingGoal = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ pickingGoal = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Label(text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
}

/** 糸に通した粒の列 */
@Composable
private fun ThreadRow(color: Color, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx())
            }
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) { content() }
}

@Composable
private fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                value == selected,
                { onSelect(value) },
                SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label, fontSize = 13.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
}
