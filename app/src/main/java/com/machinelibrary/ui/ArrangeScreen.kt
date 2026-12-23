package com.machinelibrary.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.Library
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/** The same grid with every card movable, by dragging or by arrows. Each change is saved as it happens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrangeScreen(library: Library, parent: String?, near: String?, onOrder: (List<String>) -> Unit, onBack: () -> Unit) {
    var items by remember(parent) { mutableStateOf(library.children(parent)) }
    val grid = rememberLazyGridState(items.indexOfFirst { it.id == near }.coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    fun shift(from: Int, to: Int) { items = items.toMutableList().apply { add(to, removeAt(from)) } }
    val save = { onOrder(items.map { it.id }) }
    val drag = rememberReorderableLazyGridState(grid) { from, to -> shift(from.index, to.index) }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text("Reorder ${library.name(parent)}", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Hold and drag a card, or tap its arrows", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            actions = { TextButton(onBack) { Text("Done") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
    }) { padding ->
        LazyVerticalGrid(
            gridCells(), Modifier.fillMaxSize().padding(padding), grid, contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items, key = { _, e -> e.id }) { i, e ->
                ReorderableItem(drag, e.id) { dragging ->
                    Surface(
                        Modifier.longPressDraggableHandle(onDragStopped = { save() }).then(
                            if (dragging || e.id == near) Modifier.border(3.dp, Brass, MaterialTheme.shapes.medium) else Modifier
                        ),
                        MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surface, shadowElevation = if (dragging) 8.dp else 0.dp,
                    ) {
                        val inside = library.children(e.id).size
                        Column(Modifier.padding(8.dp)) {
                            EntryArt(e, inside > 0, Modifier.fillMaxWidth().aspectRatio(4 / 3f))
                            CardLabel(e, inside, Modifier.padding(top = 8.dp))
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                val step = { to: Int ->
                                    shift(i, to)
                                    save()
                                    // The first card is the grid's scroll anchor, so moving it would drag the view along.
                                    if (minOf(i, to) == grid.firstVisibleItemIndex)
                                        scope.launch { grid.scrollToItem(grid.firstVisibleItemIndex.coerceAtMost(minOf(i, to)), grid.firstVisibleItemScrollOffset) }
                                }
                                IconButton({ step(i - 1) }, enabled = i > 0) { Glyph(R.drawable.ic_arrow_left, "Move ${e.title} earlier") }
                                IconButton({ step(i + 1) }, enabled = i < items.lastIndex) { Glyph(R.drawable.ic_arrow_right, "Move ${e.title} later") }
                            }
                        }
                    }
                }
            }
        }
    }
}
