package com.machinelibrary.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.Library
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(time: Long) = DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(time))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: MainViewModel, library: Library, onBack: () -> Unit) {
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { if (it != null) vm.export(it) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) vm.checkBackup(it) }
    val startExport = { export.launch("Machine Library ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.zip") }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Backup & restore", style = MaterialTheme.typography.headlineSmall) },
            navigationIcon = { IconButton(onBack) { Glyph(R.drawable.ic_arrow_left, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
    }) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(12.dp).widthIn(max = 640.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Panel(if (vm.lastExport == 0L) "No backup yet" else "Last backup: ${day(vm.lastExport)}") {
                Text("A backup is one file with everything in your library: folders, colors, covers, order, links, and your imported manuals and photos. It holds ${contentsLabel(library.entries)} right now.")
                Text("Keep a copy somewhere other than this phone, such as Google Drive or a computer. If the phone is lost, a backup stored only on it is lost too. Make one before you uninstall the app or change phones.")
                Text("Anyone who has the file can open what's inside, so treat it as private.")
                MainButton("Export backup", Modifier.fillMaxWidth(), R.drawable.ic_upload_simple, onClick = startExport)
            }
            Panel("Restore from a backup") {
                Text("Replaces everything in this library with what's in the backup. The backup is checked first, and you confirm before anything changes.")
                SecondButton("Restore backup", Modifier.fillMaxWidth(), R.drawable.ic_download_simple) {
                    open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                }
            }
        }
    }

    val task = vm.backupTask
    val staged = vm.staged
    if (task != null) {
        val view = LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        AlertDialog(
            {}, title = { Text(task.label) },
            text = {
                if (task.total > 0) LinearProgressIndicator({ task.done.toFloat() / task.total }, Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            },
            confirmButton = { if (task.label != "Replacing library") TextButton(vm::cancelBackupWork) { Text("Cancel") } },
        )
    } else if (staged != null) AlertDialog(
        {},
        title = { Text("Replace your library?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text("Backup from ${day(staged.manifest.exportedAt)}\n${contentsLabel(staged.manifest.entries)}")
                if (library.entries.isEmpty()) Text("Your library on this phone is empty, so nothing will be lost.")
                else {
                    Text("Library on this phone now\n${contentsLabel(library.entries)}")
                    Text("Your current library will be removed and replaced by the backup.")
                    SecondButton("Export current library first", Modifier.fillMaxWidth(), R.drawable.ic_upload_simple, startExport)
                }
            }
        },
        confirmButton = { TextButton(vm::confirmRestore) { Text("Replace library") } },
        dismissButton = { TextButton(vm::discardRestore) { Text("Cancel") } },
    )
    vm.backupError?.let { MessageDialog("Backup problem", it, { vm.backupError = null }) }
}

@Composable
private fun Panel(title: String, content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surface,
) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}
