package com.aglowhoo.beadline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.dayState
import com.aglowhoo.beadline.core.streak
import com.aglowhoo.beadline.core.totalDone
import java.time.LocalDate

@Composable
fun HabitScreen(
    habit: Habit,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onFocus: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onRest: (Boolean) -> Unit,
    onFix: () -> Unit,
    onMemo: () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val color = LocalThreadColorsValue(habit.color)
    val s = streak(habit, today)
    val goal = habit.goalDays.takeIf { !s.weekly }
    Scaffold(
        snackbarHost = snackbarHost,
        topBar = {
            TopBar(habit.name, onBack) {
                Box {
                    IconAction(R.drawable.ic_more, stringResource(R.string.menu), { menu = true })
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { menu = false; onEdit() })
                        if (habit.paused) {
                            DropdownMenuItem({ Text(stringResource(R.string.resume_habit)) }, { menu = false; onResume() })
                        } else {
                            DropdownMenuItem({ Text(stringResource(R.string.pause)) }, { menu = false; onPause() })
                        }
                        DropdownMenuItem(
                            { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                            { menu = false; confirm = true },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                if (goal != null) BeadRing(s.current, goal, color, 260.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.current.toString(), fontSize = 64.sp, fontWeight = FontWeight.Light, lineHeight = 70.sp)
                    Text(
                        if (goal != null && s.current < goal) {
                            stringResource(R.string.until_goal, goal, goal - s.current)
                        } else {
                            stringResource(if (s.weekly) R.string.unit_weeks_label else R.string.unit_days_label)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }
            val streakText = if (s.weekly) R.string.weeks else R.string.days
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Figure(stringResource(streakText, s.current), stringResource(R.string.current))
                Figure(stringResource(streakText, s.longest), stringResource(R.string.longest))
                Figure(
                    stringResource(if (s.weekly) R.string.times else R.string.days, totalDone(habit, today)),
                    stringResource(R.string.total),
                )
            }
            if (!habit.paused) {
                Spacer(Modifier.height(16.dp))
                TodayRecord(habit, today, color, onTap, onLongPress, onRest, onFix, onMemo)
            }
            Spacer(Modifier.height(20.dp))
            Heatmap(today, color) { date ->
                dayValue(dayState(habit, date, today), habit.day(date).amount, habit.ruleAt(date).target)
            }
            Spacer(Modifier.height(20.dp))
            if (!habit.paused) {
                Button(onFocus, Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(56.dp)) {
                    Icon(painterResource(R.drawable.ic_timer), null)
                    Text("  " + stringResource(R.string.start_focus), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(24.dp).navigationBarsPadding())
        }
    }
    if (confirm) {
        DeleteDialog(habit, { confirm = false }, if (habit.paused) null else onPause, onDelete)
    }
}

/** 今日の分。右の面は今日の画面と同じで、長押しの中の操作は文字のボタンにも出す */
@Composable
private fun TodayRecord(
    habit: Habit,
    today: LocalDate,
    color: Color,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onRest: (Boolean) -> Unit,
    onFix: () -> Unit,
    onMemo: () -> Unit,
) {
    val rest = habit.day(today).rest
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.tab_today), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Tile(habit, today, color, onTap, onLongPress)
    }
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        TextButton({ onRest(!rest) }) { Text(stringResource(if (rest) R.string.undo_rest else R.string.rest_today)) }
        if (habit.ruleAt(today).kind == Kind.AMOUNT) {
            TextButton(onFix) { Text(stringResource(R.string.fix_amount)) }
        }
        TextButton(onMemo) { Text(stringResource(R.string.write_memo)) }
    }
}

@Composable
private fun Figure(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Medium)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

/** 削除の確認。休止も選べる */
@Composable
fun DeleteDialog(habit: Habit, onDismiss: () -> Unit, onPause: (() -> Unit)?, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title, habit.name)) },
        text = { Text(stringResource(R.string.delete_text)) },
        confirmButton = {
            Row {
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
                if (onPause != null) TextButton({ onDismiss(); onPause() }) { Text(stringResource(R.string.pause)) }
                TextButton({ onDismiss(); onDelete() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}
