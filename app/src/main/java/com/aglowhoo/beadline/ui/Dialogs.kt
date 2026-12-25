package com.aglowhoo.beadline.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import java.time.LocalDate

/** 量を直す窓。今日の画面とカレンダーで同じものを使う */
@Composable
fun AmountDialog(habit: Habit, date: LocalDate, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val context = LocalContext.current
    val unit = habit.ruleAt(date).unit ?: AmountUnit.TIME
    var value by remember { mutableIntStateOf(habit.day(date).amount) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.amount_of_habit, habit.name)) },
        text = {
            NumberStepper(value, 0..99_999, habit.step, context.unitName(unit)) { value = it }
        },
        confirmButton = { TextButton({ onSave(value) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun MemoSheet(habit: Habit, date: LocalDate, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable(habit.id, date.toString()) { mutableStateOf(habit.day(date).memo) }
    Sheet(stringResource(R.string.memo_title, habit.name), onDismiss) {
        OutlinedTextField(
            text,
            { text = it.take(500) },
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            label = { Text(context.formatDate(date, R.string.pattern_day)) },
        )
        Button({ onSave(text) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).imePadding()) {
            Text(stringResource(R.string.save))
        }
    }
}

/** 行の長押し */
@Composable
fun HabitSheet(
    habit: Habit,
    date: LocalDate,
    isToday: Boolean,
    onDismiss: () -> Unit,
    onRest: (Boolean) -> Unit,
    onFix: () -> Unit,
    onMemo: () -> Unit,
    onEdit: (() -> Unit)?,
    onPause: (() -> Unit)?,
) {
    val rest = habit.day(date).rest
    Sheet(habit.name, onDismiss) {
        val restLabel = when {
            rest -> R.string.undo_rest
            isToday -> R.string.rest_today
            else -> R.string.rest_day
        }
        SheetItem(stringResource(restLabel)) { onRest(!rest) }
        if (habit.ruleAt(date).kind == Kind.AMOUNT) SheetItem(stringResource(R.string.fix_amount), onFix)
        SheetItem(stringResource(R.string.write_memo), onMemo)
        if (onEdit != null) SheetItem(stringResource(R.string.edit), onEdit)
        if (onPause != null) SheetItem(stringResource(R.string.pause), onPause)
    }
}
