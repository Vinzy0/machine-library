package com.machinelibrary.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.machinelibrary.R
import com.machinelibrary.data.EPUB
import com.machinelibrary.data.Entry
import com.machinelibrary.data.Kind
import com.machinelibrary.data.Library
import com.machinelibrary.data.PDF
import com.machinelibrary.data.ROOT_NAME
import kotlinx.coroutines.delay

/** Where the cards on a screen can lead. */
class Navigate(
    val open: (Entry) -> Unit,
    val folder: (String?) -> Unit,
    val search: () -> Unit,
    val backup: () -> Unit,
    val arrange: (parent: String?, near: String?) -> Unit,
    val move: (String) -> Unit,
    val howTo: () -> Unit,
    val back: () -> Unit,
)

private enum class Adding { MENU, LINK, FOLDER }

@Composable
fun FolderScreen(vm: MainViewModel, library: Library, folderId: String?, focus: String?, go: Navigate) {
    val folder = library[folderId]
    val children = library.children(folderId)
    val grid = rememberLazyGridState()
    var adding by rememberSaveable { mutableStateOf<Adding?>(null) }
    var menuFor by rememberSaveable { mutableStateOf<String?>(null) }
    var duplicate by remember { mutableStateOf<Pair<Entry, String>?>(null) }

    // Scroll to a card that was just added or found through search, and outline it for a moment.
    var highlighted by remember { mutableStateOf<String?>(null) }
    var focusPending by rememberSaveable { mutableStateOf(focus) }
    val target = vm.justAdded?.takeIf { library[it]?.parentId == folderId } ?: focusPending
    LaunchedEffect(target, children.size) {
        val index = children.indexOfFirst { it.id == target }
        if (index >= 0) {
            highlighted = target
            grid.animateScrollToItem(index)
        }
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(2500)
            if (vm.justAdded == highlighted) vm.justAdded = null
            focusPending = null
            highlighted = null
        }
    }

    val pickFiles = rememberLauncherForActivityResult(OpenMultipleDocuments()) { vm.import(it, folderId) }
    val pickPhotos = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { vm.import(it, folderId) }

    // The gears by the title turn as the shelf rolls.
    var turn by remember { mutableFloatStateOf(0f) }
    val gearTurner = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                turn = (turn + consumed.y / 12f) % 360f
                return Offset.Zero
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(bottom = 8.dp)) {
                if (folder == null) RootHeader({ turn }, go) else FolderHeader(folder, library, go) { menuFor = folder.id }
            }
        },
        floatingActionButton = {
            if (children.isNotEmpty() || folder != null) ExtendedFloatingActionButton(
                { adding = Adding.MENU }, shape = MaterialTheme.shapes.large,
            ) {
                Glyph(R.drawable.ic_plus, null, Modifier.padding(end = 8.dp))
                Text("Add", style = MaterialTheme.typography.labelLarge)
            }
        },
    ) { padding ->
        val dir = LocalLayoutDirection.current
        if (children.isEmpty()) {
            EmptyFolder(folder, Modifier.padding(padding), { adding = Adding.FOLDER }, { adding = Adding.LINK })
        } else LazyVerticalGrid(
            gridCells(), Modifier.fillMaxSize().nestedScroll(gearTurner), grid,
            contentPadding = PaddingValues(
                12.dp + padding.calculateStartPadding(dir), padding.calculateTopPadding(),
                12.dp + padding.calculateEndPadding(dir), padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(children, key = { it.id }, contentType = { it.kind }) { e ->
                EntryCard(
                    e, library.children(e.id).size, { go.open(e) }, { menuFor = e.id }, e.id == highlighted, Modifier.animateItem(),
                )
            }
        }
    }

    val here = library.name(folderId)
    when (adding) {
        Adding.MENU -> Sheet("Add to $here", { adding = null }) {
            SheetRow(R.drawable.ic_link_simple, "Paste link", "A video, course or website") { adding = Adding.LINK }
            SheetRow(R.drawable.ic_file_plus, "Import files", "PDF manuals, EPUB books, pictures") {
                adding = null
                // Some file managers don't know EPUB; the import itself checks what each file really is.
                pickFiles.launch(arrayOf(PDF, EPUB, "image/*", "application/octet-stream"))
            }
            SheetRow(R.drawable.ic_image, "Add photos", "From your gallery") {
                adding = null
                pickPhotos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }
            SheetRow(R.drawable.ic_folder_plus, "New folder", "For a machine, or a group of machines") { adding = Adding.FOLDER }
        }
        Adding.LINK -> PasteLinkDialog(here, { adding = null }) { url ->
            adding = null
            val existing = library.duplicateOf(url, folderId)
            if (existing != null) duplicate = existing to url else vm.saveLink(url, folderId)
        }
        Adding.FOLDER -> NameDialog("New folder", here, "Create folder", "", { adding = null }) {
            adding = null
            vm.createFolder(it, folderId)
        }
        null -> {}
    }
    duplicate?.let { (existing, url) ->
        DuplicateDialog(existing, here, { duplicate = null }, { duplicate = null; go.open(existing) }) {
            duplicate = null
            vm.saveLink(url, folderId)
        }
    }
    library[menuFor]?.let { EntryMenu(vm, library, it, openFolder = it.id == folderId, go) { menuFor = null } }
}

@Composable
private fun RootHeader(turn: () -> Float, go: Navigate) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        GearMark(44.dp, turn = turn)
        Text(
            "Machine Library", Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium, maxLines = 2,
        )
        Box {
            IconButton({ menu = true }) { Glyph(R.drawable.ic_dots_three_vertical, "More options") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    { Text("Backup & restore", style = MaterialTheme.typography.bodyLarge) }, { menu = false; go.backup() },
                    leadingIcon = { Glyph(R.drawable.ic_archive, null) },
                )
                DropdownMenuItem(
                    { Text("Reorder", style = MaterialTheme.typography.bodyLarge) }, { menu = false; go.arrange(null, null) },
                    leadingIcon = { Glyph(R.drawable.ic_arrows_out_cardinal, null) },
                )
                DropdownMenuItem(
                    { Text("How to use", style = MaterialTheme.typography.bodyLarge) }, { menu = false; go.howTo() },
                    leadingIcon = { Glyph(R.drawable.ic_question, null) },
                )
            }
        }
    }
    Surface(
        go.search, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Glyph(R.drawable.ic_magnifying_glass, null)
            Text("Search machines and manuals", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FolderHeader(folder: Entry, library: Library, go: Navigate, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(go.back) { Glyph(R.drawable.ic_arrow_left, "Back") }
        Text(
            folder.title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        IconButton(go.search) { Glyph(R.drawable.ic_magnifying_glass, "Search") }
        IconButton(onMenu) { Glyph(R.drawable.ic_dots_three_vertical, "Options for this folder") }
    }
    // Where this folder sits, like the address bar in File Explorer. One level down, Back already says it.
    val above = library.path(folder.parentId)
    if (above.isNotEmpty()) {
        val scroll = rememberScrollState()
        LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            (listOf(null to ROOT_NAME) + above.map { it.id to it.title }).forEach { (id, name) ->
                Text(
                    name,
                    Modifier.clickable(onClickLabel = "Go to $name") { go.folder(id) }.heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp, vertical = 14.dp).widthIn(max = 200.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Glyph(R.drawable.ic_caret_right, null, size = 14.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyFolder(folder: Entry?, modifier: Modifier, onFolder: () -> Unit, onLink: () -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        if (folder == null) GearMark(120.dp) else FolderArt(folder, false, Modifier.widthIn(max = 160.dp).fillMaxWidth().heightIn(min = 120.dp))
        Text(
            if (folder == null) "Start with a machine" else "${folder.title} is empty",
            Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        Text(
            if (folder == null) "Make a folder for it, then keep its manuals, photos and videos together there."
            else "Tap Add to put in a manual, a photo, a link or another folder.",
            Modifier.widthIn(max = 340.dp).padding(bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        if (folder == null) {
            MainButton("Create folder", Modifier.widthIn(max = 340.dp).fillMaxWidth(), R.drawable.ic_folder_plus, onClick = onFolder)
            SecondButton("Save link", Modifier.widthIn(max = 340.dp).fillMaxWidth(), R.drawable.ic_link_simple, onLink)
        }
    }
}

private enum class MenuStep { MENU, RENAME, COLOR, COVER, DELETE }

/** Everything that can be done to one card. [openFolder] means the menu was opened from inside that folder. */
@Composable
fun EntryMenu(vm: MainViewModel, library: Library, e: Entry, openFolder: Boolean, go: Navigate, onDismiss: () -> Unit) {
    var step by rememberSaveable(e.id) { mutableStateOf(MenuStep.MENU) }
    val context = LocalContext.current
    val pickCover = rememberLauncherForActivityResult(PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.setCover(e.id, uri)
        onDismiss()
    }
    when (step) {
        MenuStep.MENU -> Sheet(e.title, onDismiss) {
            SheetRow(R.drawable.ic_pencil_simple, "Rename") { step = MenuStep.RENAME }
            SheetRow(R.drawable.ic_folder_open, "Move to another folder") { onDismiss(); go.move(e.id) }
            if (openFolder) {
                if (library.children(e.id).size > 1)
                    SheetRow(R.drawable.ic_arrows_out_cardinal, "Reorder items in this folder") { onDismiss(); go.arrange(e.id, null) }
            } else if (library.children(e.parentId).size > 1)
                SheetRow(R.drawable.ic_arrows_out_cardinal, "Reorder") { onDismiss(); go.arrange(e.parentId, e.id) }
            if (e.kind == Kind.FOLDER) {
                SheetRow(R.drawable.ic_palette, "Change color") { step = MenuStep.COLOR }
                SheetRow(R.drawable.ic_image, if (e.cover == null) "Choose cover picture" else "Change cover picture") { step = MenuStep.COVER }
                if (e.cover != null) SheetRow(R.drawable.ic_prohibit, "Remove cover picture") { vm.removeCover(e.id); onDismiss() }
            }
            if (e.url != null) SheetRow(R.drawable.ic_copy, "Copy link") {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText(e.title, e.url))
                // Android 13 and later show their own confirmation.
                if (android.os.Build.VERSION.SDK_INT < 33)
                    android.widget.Toast.makeText(context, "Link copied", android.widget.Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            SheetRow(R.drawable.ic_trash, "Delete", danger = true) { step = MenuStep.DELETE }
        }
        MenuStep.RENAME -> NameDialog("Rename", null, "Rename", e.title, onDismiss) { vm.rename(e.id, it); onDismiss() }
        MenuStep.COLOR -> ColorSheet(e, onDismiss) { vm.setColor(e.id, it); onDismiss() }
        MenuStep.COVER -> CoverSheet(e, library, onDismiss, { vm.setCover(e.id, it); onDismiss() }) {
            pickCover.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
        MenuStep.DELETE -> DeleteDialog(e, library, onDismiss) { onDismiss(); vm.delete(e) }
    }
}
