package com.machinelibrary.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.Entry
import com.machinelibrary.data.Kind

/** Two columns on a typical phone, more on a tablet, one when large text would no longer fit two. */
@Composable
fun gridCells(): GridCells = GridCells.Adaptive(150.dp * (LocalConfiguration.current.fontScale / 1.4f).coerceAtLeast(1f))

fun count(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"

fun itemCount(n: Int) = if (n == 0) "Empty" else count(n, "item")

@Composable
fun EntryCard(e: Entry, itemCount: Int, onOpen: () -> Unit, onMenu: () -> Unit, highlighted: Boolean, modifier: Modifier = Modifier, menuModifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth()
            .then(if (highlighted) Modifier.border(3.dp, Brass, MaterialTheme.shapes.medium) else Modifier),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.clickable(onClickLabel = "Open", onClick = onOpen).padding(8.dp)) {
            EntryArt(e, itemCount > 0, Modifier.fillMaxWidth().aspectRatio(4 / 3f))
            Row(Modifier.padding(top = 8.dp)) {
                CardLabel(e, itemCount, Modifier.weight(1f))
                IconButton(onMenu, menuModifier.size(48.dp)) { Glyph(R.drawable.ic_dots_three_vertical, "Options for ${e.title}") }
            }
        }
    }
}

/** Title over type, for example "Air Compressor" over "5 items". */
@Composable
fun CardLabel(e: Entry, itemCount: Int, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val (icon, label) = typeCue(e)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Glyph(icon, if (e.kind == Kind.FOLDER) "Folder" else null, size = 18.dp, tint = muted)
            Text(
                if (e.kind == Kind.FOLDER) itemCount(itemCount) else label,
                style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A full-width row used by every menu, picker and result list. */
@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    leading: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else .5f).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides
                if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        ) {
            leading()
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(
                    note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            trailing?.invoke(this)
        }
    }
}
