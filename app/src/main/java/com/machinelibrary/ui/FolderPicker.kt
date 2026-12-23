package com.machinelibrary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.Library
import com.machinelibrary.data.ROOT_NAME
import kotlinx.coroutines.launch

/** Full-screen "choose a folder", shared by Move and Save from Share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPicker(
    library: Library,
    title: String,
    confirm: String,
    start: String?,
    moving: String? = null,
    onCreate: suspend (name: String, parent: String?) -> String?, // null when it could not be made
    onPick: (String?) -> Unit,
    onClose: () -> Unit,
) {
    var at by rememberSaveable { mutableStateOf(start) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val goUp = { if (at == null) onClose() else at = library[at]?.parentId }
    BackHandler(onBack = goUp)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(library.name(at), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(goUp) { Glyph(R.drawable.ic_arrow_left, if (at == null) "Cancel" else "Up one folder") }
                },
                actions = { IconButton(onClose) { Glyph(R.drawable.ic_x, "Cancel") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    val alreadyHere = moving != null && library[moving]?.parentId == at
                    Text(
                        if (alreadyHere) "It is already in ${library.name(at)}. Open another folder." else library.pathLabel(at),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MainButton(confirm, Modifier.fillMaxWidth(), enabled = !alreadyHere) { onPick(at) }
                }
            }
        },
    ) { padding ->
        val folders = library.folders(at)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(folders, key = { it.id }) { folder ->
                val blocked = folder.id == moving
                val inside = library.children(folder.id).size
                ActionRow(
                    folder.title, { at = folder.id }, enabled = !blocked,
                    note = if (blocked) "This is the folder you are moving" else itemCount(inside),
                    trailing = { if (!blocked) Glyph(R.drawable.ic_caret_right, null) },
                ) { FolderArt(folder, inside > 0, Modifier.size(56.dp, 42.dp)) }
            }
            item {
                if (folders.isEmpty()) Text(
                    "No folders inside ${library.name(at)}.",
                    Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ActionRow("New folder here", { naming = true }) {
                    Glyph(R.drawable.ic_folder_plus, null, Modifier.padding(horizontal = 14.dp), 28.dp)
                }
            }
        }
    }
    if (naming) NameDialog(
        "New folder", if (at == null) ROOT_NAME else library.name(at), "Create folder", "",
        onDismiss = { naming = false },
    ) { name -> naming = false; scope.launch { onCreate(name, at)?.let { at = it } } }
}
