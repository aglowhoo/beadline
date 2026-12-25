package com.aglowhoo.beadline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.Habit

/** 目標の日数に届いたときの画面。次の目標を選ぶ */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalScreen(habit: Habit, days: Int, onApply: (Int?) -> Unit, onClose: () -> Unit) {
    val color = LocalThreadColorsValue(habit.color)
    val goal = habit.goalDays ?: return
    val options = listOf(50, 66, 100, 150, 200, 365).filter { it > days }.take(3)
    // 0 は「決めない」
    var chosen by rememberSaveable(habit.id) { mutableIntStateOf(options.getOrElse(1) { options.firstOrNull() ?: 0 }) }
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
                BeadRing(goal, goal, color, 280.dp, animate = true)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(days.toString(), fontSize = 72.sp, fontWeight = FontWeight.Light, lineHeight = 76.sp)
                    Text(stringResource(R.string.unit_days_label), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.goal_title), fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(stringResource(R.string.goal_text, habit.name, days), textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            Text(stringResource(R.string.goal_next), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                for (g in options + 0) {
                    FilterChip(
                        chosen == g, { chosen = g },
                        { Text(if (g == 0) stringResource(R.string.no_goal) else stringResource(R.string.days, g)) },
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            Button({ onApply(chosen.takeIf { it > 0 }) }, Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.goal_apply), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
