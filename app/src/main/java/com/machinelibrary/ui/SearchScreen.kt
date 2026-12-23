package com.machinelibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.Entry
import com.machinelibrary.data.Kind
import com.machinelibrary.data.Library

@Composable
fun SearchScreen(library: Library, onOpen: (Entry) -> Unit, onShow: (Entry) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, library) { library.search(query) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!opened) { focus.requestFocus(); opened = true } }

    Scaffold(topBar = {
        Row(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Glyph(R.drawable.ic_arrow_left, "Back") }
            OutlinedTextField(
                query, { query = it }, Modifier.weight(1f).focusRequester(focus), singleLine = true,
                placeholder = { Text("Search machines and manuals") },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton({ query = ""; focus.requestFocus() }) { Glyph(R.drawable.ic_x, "Clear search") }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions { keyboard.clearFocus() },
            )
        }
    }) { padding ->
        if (results.isEmpty()) Text(
            if (query.isBlank()) "Type part of a machine name, manual title or website."
            else "Nothing matches “${query.trim()}”. Try a shorter word.",
            Modifier.padding(padding).padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(results, key = { it.id }) { e ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    val inside = library.children(e.id).size
                    val kind = if (e.kind == Kind.FOLDER) itemCount(inside) else typeCue(e).second
                    Column(Modifier.fillMaxWidth()) {
                        ActionRow(
                            e.title, { onOpen(e) }, note = kind + "\nIn " + library.pathLabel(e.parentId),
                            trailing = {
                                IconButton({ onShow(e) }) { Glyph(R.drawable.ic_folder_open, "Show ${e.title} in its folder") }
                            },
                        ) { EntryArt(e, inside > 0, Modifier.size(80.dp, 60.dp), 28.dp) }
                    }
                }
            }
        }
    }
}
