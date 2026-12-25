@file:OptIn(ExperimentalMaterial3Api::class)

package com.aglowhoo.beadline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.unit.dp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Period
import com.aglowhoo.beadline.core.goalJustReached
import com.aglowhoo.beadline.core.logicalDate
import com.aglowhoo.beadline.core.streak
import com.aglowhoo.beadline.data.AppData
import com.aglowhoo.beadline.data.HabitForm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

sealed interface Screen : Serializable {
    data class Detail(val id: String) : Screen
    data class Form(val id: String?) : Screen
    data object Paused : Screen
    data object Settings : Screen
    data object Licenses : Screen
}

/** 長押し、メモ、量の窓。どの習慣のどの日か */
private data class Target(val id: String, val date: LocalDate)

/** 画面が出ている間は、日付の切り替わりに追いつく */
@Composable
private fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = LocalDateTime.now()
                delay(15_000)
            }
        }
    }
    return now
}

@Composable
fun BeadlineUi(vm: MainViewModel) {
    val loaded by vm.data.collectAsStateWithLifecycle()
    val now = rememberNow()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val data = loaded ?: return@Surface
        App(vm, data, logicalDate(now, data.settings.cutoffMinutes))
    }
}

@Composable
private fun App(vm: MainViewModel, data: AppData, today: LocalDate) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var stack by rememberSaveable { mutableStateOf(ArrayList<Screen>()) }
    var sheet by remember { mutableStateOf<Target?>(null) }
    var memo by remember { mutableStateOf<Target?>(null) }
    var amount by remember { mutableStateOf<Target?>(null) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var selected by rememberSaveable { mutableStateOf(today) }
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var focusHabit by rememberSaveable { mutableStateOf<String?>(null) }

    fun push(screen: Screen) {
        stack = ArrayList(stack + screen)
    }
    fun pop() {
        stack = ArrayList(stack.dropLast(1))
    }
    BackHandler(stack.isNotEmpty() || tab != 0) { if (stack.isNotEmpty()) pop() else tab = 0 }

    /** 記録したことを知らせる。「取り消す」で押す前の量に戻し、「メモ」から一言を書ける */
    fun recorded(habit: Habit, date: LocalDate, before: Int) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                RecordedVisuals(
                    message = context.getString(R.string.recorded, habit.name),
                    actionLabel = context.getString(R.string.memo),
                    onUndo = { vm.act { setAmount(habit.id, date, before) } },
                ),
            )
            if (result == SnackbarResult.ActionPerformed) memo = Target(habit.id, date)
        }
    }

    /** 右の面と、カレンダーの行を押したとき */
    fun tap(habit: Habit, date: LocalDate) {
        val rule = habit.ruleAt(date)
        when {
            habit.day(date).rest -> vm.act { setRest(habit.id, date, false) }
            habit.isDone(date) ->
                if (rule.kind == Kind.AMOUNT) amount = Target(habit.id, date)
                else vm.act { setAmount(habit.id, date, 0) }
            else -> {
                vm.act { recorded(habit, date, addStep(habit, date)) }
                if (date == today && habit.day(date).amount + habit.step >= rule.target) vm.cancelReminder(habit.id)
            }
        }
    }

    fun rest(habit: Habit, date: LocalDate, rest: Boolean) {
        vm.act { setRest(habit.id, date, rest) }
        if (rest && date == today) vm.cancelReminder(habit.id)
    }

    val snackbarHost: @Composable () -> Unit = { SnackbarHost(snackbar) { RecordedSnackbar(it) } }

    when (val top = stack.lastOrNull()) {
        null -> Scaffold(
            topBar = {
                val title = when (tab) {
                    0 -> context.formatDate(today, R.string.pattern_header)
                    1 -> stringResource(R.string.tab_focus)
                    2 -> stringResource(R.string.tab_calendar)
                    else -> stringResource(R.string.tab_stats)
                }
                TopBar(title) { IconAction(R.drawable.ic_settings, stringResource(R.string.settings), { push(Screen.Settings) }) }
            },
            bottomBar = {
                NavigationBar {
                    val tabs = listOf(
                        R.string.tab_today to R.drawable.ic_today,
                        R.string.tab_focus to R.drawable.ic_timer,
                        R.string.tab_calendar to R.drawable.ic_calendar,
                        R.string.tab_stats to R.drawable.ic_stats,
                    )
                    tabs.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            tab == i,
                            { tab = i },
                            { Icon(painterResource(icon), null) },
                            label = { Text(stringResource(label), maxLines = 1) },
                        )
                    }
                }
            },
            floatingActionButton = {
                if (tab == 0 && data.habits.any { !it.paused }) {
                    FloatingActionButton(
                        { push(Screen.Form(null)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_habit)) }
                }
            },
            snackbarHost = snackbarHost,
        ) { padding ->
            val modifier = Modifier.padding(padding)
            when (tab) {
                0 -> TodayScreen(
                    data.habits, today,
                    onOpen = { push(Screen.Detail(it.id)) },
                    onTap = { tap(it, today) },
                    onLongPress = { sheet = Target(it.id, today) },
                    onPaused = { push(Screen.Paused) },
                    onAdd = { push(Screen.Form(null)) },
                    modifier = modifier,
                )
                1 -> {
                    val running = data.activeSession
                    val finished = data.unseenSession
                    when {
                        running != null -> FocusRunning(
                            running, data.habit(running.habitId),
                            onDue = { vm.focusAct { sync() } },
                            onPause = { vm.focusAct { pause() } },
                            onResume = { vm.focusAct { resume() } },
                            onStop = { vm.focusAct { stop() } },
                            modifier = modifier,
                        )
                        finished != null -> {
                            val habit = data.habit(finished.habitId)
                            FocusResult(
                                finished, habit,
                                onClose = { vm.act { markSessionSeen(finished.id) } },
                                onMemo = habit?.let { h -> { memo = Target(h.id, finished.startedOn) } },
                                modifier = modifier,
                            )
                        }
                        else -> FocusSetup(
                            data.habits, data.settings, focusHabit,
                            onHabit = { focusHabit = it },
                            onStart = { id, sets -> vm.focusAct { start(id, sets) } },
                            modifier = modifier,
                        )
                    }
                }
                2 -> CalendarScreen(
                    data.habits, today, month, selected,
                    onMonth = {
                        month = it
                        selected = if (it == YearMonth.from(today)) today else it.atDay(1)
                    },
                    onSelect = { selected = it },
                    onToggle = ::tap,
                    onLongPress = { habit, date -> sheet = Target(habit.id, date) },
                    modifier = modifier,
                )
                else -> StatsScreen(
                    data.habits, today, period, { period = it },
                    onOpen = { push(Screen.Detail(it.id)) },
                    modifier = modifier,
                )
            }
        }

        is Screen.Detail -> {
            val habit = data.habit(top.id)
            if (habit == null) {
                LaunchedEffect(top) { pop() }
            } else {
                HabitScreen(
                    habit, today,
                    onBack = ::pop,
                    onEdit = { push(Screen.Form(habit.id)) },
                    onPause = { vm.act { pause(habit, today) }; vm.cancelReminder(habit.id); pop() },
                    onResume = { vm.act { resume(habit, today) } },
                    onDelete = { vm.act { delete(habit.id) }; vm.cancelReminder(habit.id); pop() },
                    onFocus = {
                        focusHabit = habit.id
                        tab = 1
                        stack = ArrayList()
                    },
                    onTap = { tap(habit, today) },
                    onLongPress = { sheet = Target(habit.id, today) },
                    onRest = { rest(habit, today, it) },
                    onFix = { amount = Target(habit.id, today) },
                    onMemo = { memo = Target(habit.id, today) },
                    snackbarHost = snackbarHost,
                )
            }
        }

        is Screen.Form -> {
            val habit = data.habit(top.id)
            val used = data.habits.map { it.color }
            val initial = remember(top) {
                habit?.let { HabitForm.of(it, today) }
                    // 新しい習慣は、まだ少ない色にする
                    ?: HabitForm(color = (0..5).minBy { c -> used.count { it == c } })
            }
            FormScreen(initial, habit != null, ::pop) { form ->
                vm.act { save(habit, form, today) }
                pop()
            }
        }

        Screen.Paused -> PausedScreen(
            data.habits, today, ::pop,
            onOpen = { push(Screen.Detail(it.id)) },
            onResume = { vm.act { resume(it, today) } },
            onDelete = { vm.act { delete(it.id) } },
        )

        Screen.Settings -> SettingsScreen(vm, data, ::pop) { push(Screen.Licenses) }
        Screen.Licenses -> LicensesScreen(::pop)
    }

    sheet?.let { target ->
        val habit = data.habit(target.id) ?: return@let
        val isToday = target.date == today
        HabitSheet(
            habit, target.date, isToday,
            onDismiss = { sheet = null },
            onRest = {
                rest(habit, target.date, it)
                sheet = null
            },
            onFix = { sheet = null; amount = target },
            onMemo = { sheet = null; memo = target },
            onEdit = if (!isToday) null else ({ sheet = null; push(Screen.Form(habit.id)) }),
            onPause = if (!isToday) null else ({
                sheet = null
                vm.act { pause(habit, today) }
                vm.cancelReminder(habit.id)
                // 習慣の画面から開いたときは、「⋮」の休止と同じように前の画面へ戻る
                if (stack.lastOrNull() is Screen.Detail) pop()
            }),
        )
    }
    memo?.let { target ->
        val habit = data.habit(target.id) ?: return@let
        MemoSheet(habit, target.date, { memo = null }) { text ->
            vm.act { setMemo(habit.id, target.date, text) }
            memo = null
        }
    }
    amount?.let { target ->
        val habit = data.habit(target.id) ?: return@let
        AmountDialog(habit, target.date, { amount = null }) { value ->
            vm.act { setAmount(habit.id, target.date, value) }
            if (target.date == today && value >= habit.ruleAt(today).target) vm.cancelReminder(habit.id)
            amount = null
        }
    }

    // 目標の日数に届いたら、次の目標を選ぶ画面を出す
    val top = stack.lastOrNull()
    if (top !is Screen.Form && top !is Screen.Settings && amount == null) {
        data.habits.firstOrNull { !it.paused && goalJustReached(it, today) }?.let { habit ->
            GoalScreen(
                habit, streak(habit, today).current,
                onApply = { goal -> vm.act { setGoal(habit, goal, today) } },
                onClose = { vm.act { setGoal(habit, habit.goalDays, today) } },
            )
        }
    }
}

/** 記録したあとの知らせ。ボタンが2つ（取り消す、メモ）要るので、自分で描く */
private class RecordedVisuals(
    override val message: String,
    override val actionLabel: String,
    val onUndo: () -> Unit,
) : SnackbarVisuals {
    override val withDismissAction = false
    override val duration = SnackbarDuration.Short
}

@Composable
private fun RecordedSnackbar(data: SnackbarData) {
    val visuals = data.visuals as? RecordedVisuals ?: return Snackbar(data)
    val colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)
    Snackbar(
        modifier = Modifier.padding(12.dp),
        action = {
            Row {
                TextButton({ visuals.onUndo(); data.dismiss() }, colors = colors) { Text(stringResource(R.string.undo_record)) }
                TextButton({ data.performAction() }, colors = colors) { Text(visuals.actionLabel) }
            }
        },
    ) { Text(visuals.message) }
}
