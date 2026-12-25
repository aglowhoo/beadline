package com.aglowhoo.beadline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.streak
import com.aglowhoo.beadline.core.totalDone
import java.time.LocalDate

@Composable
fun PausedScreen(
    habits: List<Habit>,
    today: LocalDate,
    onBack: () -> Unit,
    onOpen: (Habit) -> Unit,
    onResume: (Habit) -> Unit,
    onDelete: (Habit) -> Unit,
) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<Habit?>(null) }
    val paused = habits.filter { it.paused }
    Scaffold(topBar = { TopBar(stringResource(R.string.paused_habits), onBack) }) { padding ->
        if (paused.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Text(
                    stringResource(R.string.no_paused),
                    Modifier.padding(top = 120.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(paused, key = { it.id }) { habit ->
                val from = habit.pauses.first { it.until == null }.from
                val s = streak(habit, today)
                val unit = if (s.weekly) R.string.weeks else R.string.days
                Column(Modifier.fillMaxWidth().clickable { onOpen(habit) }.padding(bottom = 16.dp)) {
                    Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(habit.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(
                                    R.string.paused_detail,
                                    context.formatDate(from, R.string.pattern_day),
                                    stringResource(unit, s.longest),
                                    stringResource(if (s.weekly) R.string.times else R.string.days, totalDone(habit, today)),
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconAction(R.drawable.ic_more, stringResource(R.string.menu), { menu = true })
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(
                                    { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                                    { menu = false; confirm = habit },
                                )
                            }
                        }
                    }
                    // 止まっている糸
                    val gray = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    val line = MaterialTheme.colorScheme.outlineVariant
                    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                        val y = size.height / 2
                        val end = 230.dp.toPx()
                        thread(0f, end, y, gray)
                        thread(end, size.width - 20.dp.toPx(), y, line, solid = false)
                        for (i in 0..5) drawCircle(gray, 7.dp.toPx(), Offset((24 + i * 38).dp.toPx(), y))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton({ onResume(habit) }, Modifier.padding(start = 16.dp)) {
                        Text(stringResource(R.string.resume_habit))
                    }
                }
            }
        }
    }
    confirm?.let { habit -> DeleteDialog(habit, { confirm = null }, null) { onDelete(habit) } }
}
