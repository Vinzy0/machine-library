package com.machinelibrary

import android.app.Application
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.machinelibrary.data.Entry
import com.machinelibrary.data.ImportResult
import com.machinelibrary.data.Library
import com.machinelibrary.data.Links
import com.machinelibrary.ui.ActionRow
import com.machinelibrary.ui.DuplicateDialog
import com.machinelibrary.ui.FolderArt
import com.machinelibrary.ui.FolderPicker
import com.machinelibrary.ui.GearMark
import com.machinelibrary.ui.Glyph
import com.machinelibrary.ui.LinkEntry
import com.machinelibrary.ui.MachineTheme
import com.machinelibrary.ui.MainButton
import com.machinelibrary.ui.MessageDialog
import com.machinelibrary.ui.NameDialog
import com.machinelibrary.ui.SecondButton
import com.machinelibrary.ui.count
import com.machinelibrary.ui.openElsewhere
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What another app sent, and how far saving it has come. */
class ShareViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.repository
    val library = repo.library

    private var loaded = false
    var text = ""
        private set
    private var subject: String? = null
    var files by mutableStateOf<List<Uri>>(emptyList())
        private set
    var fileNames by mutableStateOf<List<String>>(emptyList())
        private set

    /** Set once there is exactly one address to save. */
    var link by mutableStateOf<String?>(null)
    var progress by mutableStateOf<Int?>(null)
        private set
    var savedTo by mutableStateOf<String?>(null)
        private set
    var result by mutableStateOf<ImportResult?>(null)
        private set
    var failed by mutableStateOf(false)
    private var savedIds: List<String> = emptyList()
    private var destination: String? = null

    fun load(intent: Intent) {
        if (loaded) return
        loaded = true
        files = when (intent.action) {
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        subject = intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: intent.getStringExtra(Intent.EXTRA_TITLE)
        if (files.isEmpty()) link = Links.extract(text).singleOrNull()
        else viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { fileNames = files.map { repo.displayName(it) ?: "File" } }
    }

    val title get() = Links.titleFromSubject(subject)

    suspend fun createFolder(name: String, parent: String?): String? = try {
        repo.createFolder(name, parent)
    } catch (_: SQLiteException) {
        failed = true
        null
    }

    fun save(folderId: String?) {
        if (progress != null || savedTo != null) return
        destination = folderId
        progress = 0
        viewModelScope.launch {
            try {
                if (files.isEmpty()) savedIds = listOf(repo.saveLink(link!!, folderId, subject))
                else {
                    val outcome = repo.import(files, folderId) { progress = it }
                    savedIds = savedIds + outcome.saved
                    result = outcome
                }
                if (savedIds.isNotEmpty()) savedTo = library.value?.name(folderId).orEmpty()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                progress = null
            }
        }
    }

    fun retryFailed() {
        files = result?.failed.orEmpty().map { it.uri }
        result = null
        savedTo = null
        save(destination)
    }

    fun dismissFailures() { result = null }

    fun undo(then: () -> Unit) {
        viewModelScope.launch {
            try {
                savedIds.forEach { repo.delete(it) }
                then()
            } catch (_: SQLiteException) {
                failed = true
            }
        }
    }
}

class ShareActivity : ComponentActivity() {
    private var shares by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MachineTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    key(shares) {
                        val vm = viewModel<ShareViewModel>().apply { load(intent) } // only the first call does anything
                        val library by vm.library.collectAsStateWithLifecycle()
                        library?.let { ShareScreen(vm, it, ::finish) }
                    }
                }
            }
        }
    }

    /** A second share while this screen is still open replaces the first. */
    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModelStore.clear()
        shares++
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareScreen(vm: ShareViewModel, library: Library, close: () -> Unit) {
    var browsing by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var duplicate by remember { mutableStateOf<Pair<Entry, String?>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val saveTo = { folderId: String? ->
        val existing = vm.link?.let { library.duplicateOf(it, folderId) }
        if (existing != null) duplicate = existing to folderId else vm.save(folderId)
    }

    val savedTo = vm.savedTo
    val failures = vm.result?.failed.orEmpty()
    when {
        savedTo != null -> Saved(savedTo, holdOpen = failures.isNotEmpty(), onUndo = { vm.undo(close) }, onDone = close)
        browsing -> FolderPicker(
            library, "Choose where to save", "Save here", null, null, vm::createFolder, { browsing = false; saveTo(it) }, { browsing = false },
        )
        else -> Scaffold(topBar = {
            TopAppBar(
                title = { Text("Save to Machine Library", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(close) { Glyph(R.drawable.ic_x, "Cancel") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        }) { padding ->
            val link = vm.link
            if (vm.files.isEmpty() && link == null) Column(
                Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp),
            ) {
                if (Links.extract(vm.text).isEmpty())
                    Text("What was shared has no web address in it. Type or paste one here.")
                LinkEntry(vm.text, "Continue", autoFocus = false) { vm.link = it }
            } else LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    if (link != null) Incoming(R.drawable.ic_link_simple, vm.title ?: Links.fallbackTitle(link), link)
                    else Incoming(
                        R.drawable.ic_file, vm.fileNames.firstOrNull() ?: count(vm.files.size, "file"),
                        if (vm.files.size > 1) "and ${vm.files.size - 1} more" else null,
                    )
                }
                vm.progress?.let { done ->
                    item {
                        Column(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
                            Text(if (vm.files.isEmpty()) "Saving" else "Copying ${done + 1} of ${vm.files.size}")
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                    return@LazyColumn
                }
                items(library.recentDestinations(), key = { it.orEmpty() }) { id ->
                    val folder = library[id]
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                        ActionRow(
                            "Save to ${library.name(id)}", { saveTo(id) },
                            note = if (folder == null) "Main screen" else "In " + library.pathLabel(folder.parentId),
                        ) {
                            if (folder == null) GearMark(56.dp)
                            else FolderArt(folder, library.children(id).isNotEmpty(), Modifier.size(56.dp, 42.dp))
                        }
                    }
                }
                item {
                    Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                        SecondButton("Browse folders", Modifier.fillMaxWidth(), R.drawable.ic_folder_open) { browsing = true }
                        SecondButton("Save to a new folder", Modifier.fillMaxWidth(), R.drawable.ic_folder_plus) { naming = true }
                    }
                }
            }
        }
    }

    if (naming) NameDialog("New folder", library.name(null), "Create and save", "", { naming = false }) { name ->
        naming = false
        scope.launch { vm.createFolder(name, null)?.let(vm::save) }
    }
    duplicate?.let { (existing, folderId) ->
        DuplicateDialog(
            existing, library.name(folderId), { duplicate = null },
            { duplicate = null; openElsewhere(context, existing); close() }, { duplicate = null; vm.save(folderId) },
        )
    }
    if (failures.isNotEmpty()) MessageDialog(
        if (failures.size == 1) "One file wasn't saved" else "${failures.size} files weren't saved",
        failures.joinToString("\n\n") { "${it.name}\n${it.reason}" },
        // Whatever did save still gets its confirmation.
        { if (savedTo == null) close() else vm.dismissFailures() }, "Try again", vm::retryFailed, "Close",
    )
    if (vm.failed) MessageDialog("Not saved", "Machine Library couldn't write to its storage. Check the free space on this phone, then try again.", { vm.failed = false })
}

@Composable
private fun Incoming(icon: Int, title: String, note: String?) {
    Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(icon, null, size = 28.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(
                note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Confirms, offers Undo, then hands him back to the app he came from. */
@Composable
private fun Saved(folder: String, holdOpen: Boolean, onUndo: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { turn.animateTo(120f, tween(700)) }
    if (!holdOpen) LaunchedEffect(Unit) {
        val wait = 3500
        delay(
            if (Build.VERSION.SDK_INT >= 29) context.getSystemService(AccessibilityManager::class.java)
                .getRecommendedTimeoutMillis(wait, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS).toLong()
            else wait.toLong()
        )
        onDone()
    }
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        GearMark(120.dp) { turn.value }
        Text(
            "Saved to $folder", Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
        )
        MainButton("Done", Modifier.widthIn(max = 340.dp).fillMaxWidth(), R.drawable.ic_check, onClick = onDone)
        SecondButton("Undo", Modifier.widthIn(max = 340.dp).fillMaxWidth(), onClick = onUndo)
    }
}
