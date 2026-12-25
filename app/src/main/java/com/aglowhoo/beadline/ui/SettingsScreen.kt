@file:OptIn(ExperimentalMaterial3Api::class)

package com.aglowhoo.beadline.ui

import android.app.UiModeManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.data.AppData
import com.aglowhoo.beadline.data.Backup
import com.aglowhoo.beadline.data.BackupException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate

private const val THEME_PREFS = "theme"
private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024

private enum class Editing { CUTOFF, WORK, BREAK, SETS }

/** テーマは端末の好みなので、バックアップには入れない。起動画面の色もこれで合う */
private fun Context.themeMode(): Int =
    getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE).getInt("mode", UiModeManager.MODE_NIGHT_AUTO)

private fun Context.setThemeMode(mode: Int) {
    getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE).edit().putInt("mode", mode).apply()
    getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
}

private fun Context.writeText(uri: Uri, text: String) {
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
    // 書いたものを読み直して確かめる
    check(readText(uri) == text)
}

private fun Context.readText(uri: Uri): String = contentResolver.openInputStream(uri)!!.use { input ->
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
        check(out.size() <= MAX_BACKUP_BYTES)
    }
    out.toByteArray().decodeToString(throwOnInvalidSequence = true)
}

@Composable
fun SettingsScreen(vm: MainViewModel, data: AppData, onBack: () -> Unit, onLicenses: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var theme by remember { mutableIntStateOf(context.themeMode()) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var incoming by remember { mutableStateOf<AppData?>(null) }
    var undoing by remember { mutableStateOf(false) }
    var canUndo by remember { mutableStateOf(vm.repository.canUndoImport) }
    fun say(text: Int) = scope.launch { snackbar.showSnackbar(context.getString(text)) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                val text = Backup.write(vm.repository.read())
                withContext(Dispatchers.IO) { context.writeText(uri, text) }
            }.isSuccess
            say(if (ok) R.string.exported else R.string.export_failed)
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                incoming = withContext(Dispatchers.IO) { Backup.read(context.readText(uri)) }
            } catch (e: BackupException) {
                say(if (e.newer) R.string.import_newer else R.string.import_failed)
            } catch (e: Exception) {
                say(R.string.import_failed)
            }
        }
    }

    Scaffold(
        topBar = { TopBar(stringResource(R.string.settings), onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Group(R.string.group_display, first = true)
            Text(stringResource(R.string.theme), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val modes = listOf(
                    UiModeManager.MODE_NIGHT_AUTO to R.string.theme_system,
                    UiModeManager.MODE_NIGHT_NO to R.string.theme_light,
                    UiModeManager.MODE_NIGHT_YES to R.string.theme_dark,
                )
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        theme == mode,
                        { theme = mode; context.setThemeMode(mode) },
                        SegmentedButtonDefaults.itemShape(i, modes.size),
                        icon = {},
                    ) { Text(stringResource(label), fontSize = 13.sp, maxLines = 1) }
                }
            }
            val settings = data.settings
            Group(R.string.group_record)
            Item(
                stringResource(R.string.cutoff),
                stringResource(R.string.cutoff_hour, settings.cutoffMinutes / 60),
                stringResource(R.string.cutoff_text),
            ) { editing = Editing.CUTOFF }
            Group(R.string.group_focus)
            Item(stringResource(R.string.work_time), stringResource(R.string.minutes, settings.focusWork)) { editing = Editing.WORK }
            Item(stringResource(R.string.break_time), stringResource(R.string.minutes, settings.focusBreak)) { editing = Editing.BREAK }
            Item(stringResource(R.string.set_count), settings.focusSets.toString()) { editing = Editing.SETS }
            Group(R.string.group_data)
            Item(stringResource(R.string.export)) { export.launch("beadline-${LocalDate.now()}.json") }
            Item(stringResource(R.string.import_backup)) { import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
            if (canUndo) Item(stringResource(R.string.undo_import)) { undoing = true }
            Group(R.string.group_app)
            Item(stringResource(R.string.licenses), onClick = onLicenses)
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
            Item(stringResource(R.string.version), version)
            Spacer(Modifier.height(24.dp).navigationBarsPadding())
        }
    }

    editing?.let { what ->
        val settings = data.settings
        val (title, key, value) = when (what) {
            Editing.CUTOFF -> Triple(R.string.cutoff, "cutoffMinutes", settings.cutoffMinutes / 60)
            Editing.WORK -> Triple(R.string.work_time, "focusWork", settings.focusWork)
            Editing.BREAK -> Triple(R.string.break_time, "focusBreak", settings.focusBreak)
            Editing.SETS -> Triple(R.string.set_count, "focusSets", settings.focusSets)
        }
        val range = when (what) {
            Editing.CUTOFF -> 0..6
            Editing.WORK -> 1..120
            Editing.BREAK -> 1..60
            Editing.SETS -> 1..8
        }
        var next by remember(what) { mutableIntStateOf(value) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(title)) },
            text = {
                val unit = when (what) {
                    Editing.CUTOFF -> ""
                    Editing.SETS -> ""
                    else -> stringResource(R.string.unit_minute)
                }
                Column {
                    NumberStepper(next, range, 1, unit) { next = it }
                    if (what == Editing.CUTOFF) {
                        Text(stringResource(R.string.cutoff_hour, next), Modifier.padding(top = 8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton({
                    val stored = if (what == Editing.CUTOFF) next * 60 else next
                    vm.act { setSetting(key, stored) }
                    editing = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    incoming?.let { next ->
        Confirm(R.string.import_title, R.string.import_text, R.string.import_do, { incoming = null }) {
            incoming = null
            scope.launch {
                val ok = runCatching { vm.repository.import(next); vm.afterImport() }.isSuccess
                canUndo = vm.repository.canUndoImport
                say(if (ok) R.string.imported else R.string.import_failed)
            }
        }
    }
    if (undoing) {
        Confirm(R.string.undo_import_title, R.string.undo_import_text, R.string.undo_import_do, { undoing = false }) {
            undoing = false
            scope.launch {
                val ok = runCatching { vm.repository.undoImport(); vm.afterImport() }.isSuccess
                canUndo = vm.repository.canUndoImport
                say(if (ok) R.string.restored else R.string.import_failed)
            }
        }
    }
}

@Composable
private fun Confirm(title: Int, text: Int, action: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onConfirm) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Group(title: Int, first: Boolean = false) {
    if (!first) HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        stringResource(title),
        Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Item(title: String, value: String = "", note: String = "", onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
    }
}
