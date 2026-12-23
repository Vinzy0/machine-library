package com.machinelibrary.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.machinelibrary.R
import com.machinelibrary.data.Entry
import com.machinelibrary.data.Kind
import com.machinelibrary.data.Library
import com.machinelibrary.data.Links
import com.machinelibrary.data.Preview

/** The one brass button on a screen: its main action. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: Int? = null, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 52.dp), enabled, MaterialTheme.shapes.medium,
    ButtonDefaults.buttonColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
) {
    if (icon != null) Glyph(icon, null, Modifier.padding(end = 8.dp))
    Text(text, textAlign = TextAlign.Center)
}

@Composable
fun SecondButton(text: String, modifier: Modifier = Modifier, icon: Int? = null, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
        if (icon != null) Glyph(icon, null, Modifier.padding(end = 8.dp))
        Text(text, textAlign = TextAlign.Center)
    }

@Composable
fun MessageDialog(title: String, text: String, onDismiss: () -> Unit, confirm: String = "OK", onConfirm: () -> Unit = onDismiss, cancel: String? = null) =
    AlertDialog(
        onDismiss, title = { Text(title) }, text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onConfirm) { Text(confirm) } },
        dismissButton = cancel?.let { { TextButton(onDismiss) { Text(it) } } },
    )

/** Names a new folder or renames anything. */
@Composable
fun NameDialog(title: String, place: String?, confirm: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = { if (field.text.isNotBlank()) onSave(field.text) }
    AlertDialog(
        onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                field, { field = it }, Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Name") }, supportingText = place?.let { { Text("In $it") } }, maxLines = 3,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { save() },
            )
        },
        confirmButton = { TextButton({ save() }, enabled = field.text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/**
 * Turns pasted or shared text into one web address: explains when there is none, asks when there are several.
 * Both the paste dialog and Save from Share use it.
 */
@Composable
fun LinkEntry(initial: String, confirm: String, autoFocus: Boolean, modifier: Modifier = Modifier, onLink: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var tried by rememberSaveable { mutableStateOf(initial.isNotBlank()) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val found = remember(text) { Links.extract(text) }
    val choice = found.singleOrNull() ?: picked?.takeIf { it in found }
    val bad = tried && found.isEmpty()
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) focus.requestFocus() }
    val submit = { tried = true; choice?.let(onLink) ?: Unit }

    Column(modifier, Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            text, { text = it; tried = false }, Modifier.fillMaxWidth().focusRequester(focus),
            label = { Text("Web address") }, isError = bad, maxLines = 4,
            supportingText = if (bad) {
                { Text("That is not a web address. It should look like https://example.com") }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { submit() },
        )
        if (found.size > 1) {
            Text("Which one do you want to save?", style = MaterialTheme.typography.titleSmall)
            Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                found.forEach { url ->
                    Row(
                        Modifier.fillMaxWidth().selectable(url == choice, role = Role.RadioButton) { picked = url }.heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(url == choice, null, Modifier.padding(end = 12.dp))
                        Text(url, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            SecondButton("Paste", icon = R.drawable.ic_clipboard_text) {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                text = clip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                tried = true
            }
            MainButton(confirm, Modifier.weight(1f), enabled = found.size < 2 || choice != null) { submit() }
        }
    }
}

@Composable
fun PasteLinkDialog(folder: String, onDismiss: () -> Unit, onLink: (String) -> Unit) = Dialog(onDismiss) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Text("Save link to $folder", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            LinkEntry("", "Save link", autoFocus = true, onLink = onLink)
        }
    }
}

@Composable
fun DuplicateDialog(existing: Entry, folder: String, onDismiss: () -> Unit, onOpen: () -> Unit, onSaveAnother: () -> Unit) = AlertDialog(
    onDismiss,
    title = { Text("Already saved") },
    text = { Text("This link is already in $folder as “${existing.title}”.") },
    confirmButton = { TextButton(onOpen) { Text("Open existing") } },
    dismissButton = { TextButton(onSaveAnother) { Text("Save another") } },
)

@Composable
fun DeleteDialog(e: Entry, library: Library, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val inside = library.contents(e.id)
    val hasFiles = (inside + e).any { it.kind == Kind.FILE }
    val text = buildString {
        if (e.kind == Kind.FOLDER) {
            if (inside.isEmpty()) append("This folder is empty.")
            else append("Everything inside goes too: ${contentsLabel(inside)}.")
        } else if (e.kind == Kind.LINK) append("The link is removed from your library. The page or video itself is not affected.")
        if (hasFiles) {
            if (isNotEmpty()) append("\n\n")
            append("This deletes the copies kept in Machine Library. Original files elsewhere on your phone stay where they are.")
        }
        append("\n\nThis can't be undone.")
    }
    AlertDialog(
        onDismiss, title = { Text("Delete “${e.title}”?") }, text = { Text(text) },
        confirmButton = {
            TextButton(onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(if (inside.isEmpty()) "Delete" else "Delete all ${inside.size + 1}")
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** "2 folders, 3 links, 1 file" */
fun contentsLabel(entries: List<Entry>): String = listOf(
    Kind.FOLDER to "folder", Kind.LINK to "link", Kind.FILE to "file",
).mapNotNull { (kind, word) -> entries.count { it.kind == kind }.takeIf { it > 0 }?.let { count(it, word) } }
    .joinToString(", ").ifEmpty { "nothing" }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)), containerColor = MaterialTheme.colorScheme.surface,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, bottom = 16.dp)) {
        Text(
            title, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        content()
    }
}

@Composable
fun SheetRow(icon: Int, title: String, note: String? = null, danger: Boolean = false, onClick: () -> Unit) =
    ActionRow(title, onClick, note = note, danger = danger) { Glyph(icon, null, size = 28.dp) }

@Composable
fun ColorSheet(folder: Entry, onDismiss: () -> Unit, onPick: (String) -> Unit) = Sheet("Folder color", onDismiss) {
    folderPaint.entries.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            row.forEach { (key, paint) ->
                val selected = folder.color == key
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                        .selectable(selected, role = Role.RadioButton) { onPick(key) }.padding(8.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().then(
                            if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, MaterialTheme.shapes.medium) else Modifier
                        ).padding(6.dp),
                        Alignment.Center,
                    ) {
                        FolderArt(folder.copy(color = key, cover = null), false, Modifier.fillMaxWidth().aspectRatio(4 / 3f))
                        if (selected) Glyph(R.drawable.ic_check, null, Modifier.padding(top = 10.dp), 28.dp, Color.White)
                    }
                    Text(paint.first, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun CoverSheet(folder: Entry, library: Library, onDismiss: () -> Unit, onPick: (Entry) -> Unit, onPhone: () -> Unit) =
    Sheet("Cover for ${folder.title}", onDismiss) {
        val pictures = library.contents(folder.id).filter { it.kind != Kind.FOLDER && it.preview == Preview.READY }
        if (pictures.isNotEmpty()) {
            Text(
                "From this folder", Modifier.padding(start = 16.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pictures, key = { it.id }) { e ->
                    Column(Modifier.width(132.dp).clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Use as cover") { onPick(e) }) {
                        EntryArt(e, false, Modifier.size(132.dp, 99.dp))
                        Text(
                            e.title, Modifier.padding(vertical = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
        SheetRow(R.drawable.ic_images, "Choose from phone", onClick = onPhone)
    }
