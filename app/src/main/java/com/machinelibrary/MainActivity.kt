package com.machinelibrary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.machinelibrary.data.Kind
import com.machinelibrary.data.Library
import com.machinelibrary.ui.ArrangeScreen
import com.machinelibrary.ui.BackupScreen
import com.machinelibrary.ui.FolderPicker
import com.machinelibrary.ui.FolderScreen
import com.machinelibrary.ui.IntroScreen
import com.machinelibrary.ui.MachineTheme
import com.machinelibrary.ui.MainViewModel
import com.machinelibrary.ui.MessageDialog
import com.machinelibrary.ui.Navigate
import com.machinelibrary.ui.OpenProblem
import com.machinelibrary.ui.PhotoScreen
import com.machinelibrary.ui.SearchScreen
import com.machinelibrary.ui.openElsewhere
import com.machinelibrary.ui.searchStore
import kotlinx.serialization.Serializable

@Serializable data class FolderRoute(val id: String? = null, val focus: String? = null)
@Serializable data class PhotoRoute(val id: String)
@Serializable data class MoveRoute(val id: String)
@Serializable data class ArrangeRoute(val parent: String? = null, val near: String? = null)
@Serializable object SearchRoute
@Serializable object BackupRoute

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MachineTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val library by vm.library.collectAsStateWithLifecycle()
                    library?.let {
                        if (vm.showIntro) IntroScreen(it.entries.isEmpty(), vm::closeIntro) { name -> vm.createFolder(name, null); vm.closeIntro() }
                        else MainScreens(vm, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun MainScreens(vm: MainViewModel, library: Library) {
    val nav = rememberNavController()
    val context = LocalContext.current
    var problem by remember { mutableStateOf<OpenProblem?>(null) }
    val back: () -> Unit = { nav.popBackStack() }

    val go = remember(nav) {
        Navigate(
            open = { e ->
                when {
                    e.kind == Kind.FOLDER -> nav.navigate(FolderRoute(e.id))
                    e.mime?.startsWith("image/") == true -> nav.navigate(PhotoRoute(e.id))
                    else -> problem = openElsewhere(context, e)
                }
            },
            // Going up returns to the screen already open there, with its scroll position.
            folder = { id -> if (!nav.popBackStack(FolderRoute(id), false)) nav.navigate(FolderRoute(id)) },
            search = { nav.navigate(SearchRoute) { launchSingleTop = true } },
            backup = { nav.navigate(BackupRoute) },
            arrange = { parent, near -> nav.navigate(ArrangeRoute(parent, near)) },
            move = { nav.navigate(MoveRoute(it)) },
            howTo = vm::openIntro,
            back = { nav.popBackStack() },
        )
    }

    LaunchedEffect(vm.restored) {
        if (vm.restored) {
            vm.restored = false
            nav.popBackStack(FolderRoute(), false)
        }
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collect {
            val duration = if (it.undo != null) SnackbarDuration.Long else SnackbarDuration.Short
            val result = snackbar.showSnackbar(it.text, it.undo?.let { "Undo" }, duration = duration)
            if (result == SnackbarResult.ActionPerformed) vm.undoSave(it.undo!!)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NavHost(nav, FolderRoute(), enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(120)) }) {
            composable<FolderRoute> { at ->
                val route: FolderRoute = at.toRoute()
                if (route.id != null && library[route.id] == null) Gone(at, back)
                else FolderScreen(vm, library, route.id, route.focus, go)
            }
            composable<SearchRoute> {
                SearchScreen(library, go.open, { nav.navigate(FolderRoute(it.parentId, it.id)) }, back)
            }
            composable<PhotoRoute> { at ->
                val photo = library[at.toRoute<PhotoRoute>().id]
                if (photo == null) Gone(at, back) else PhotoScreen(photo, back)
            }
            composable<ArrangeRoute> { at ->
                val route: ArrangeRoute = at.toRoute()
                ArrangeScreen(library, route.parent, route.near, { vm.reorder(route.parent, it) }, back)
            }
            composable<MoveRoute> { at ->
                val e = library[at.toRoute<MoveRoute>().id]
                if (e == null) Gone(at, back)
                else FolderPicker(library, "Move ${e.title}", "Move here", e.parentId, e.id, vm::newFolderId, { vm.move(e.id, it); back() }, back)
            }
            composable<BackupRoute> { BackupScreen(vm, library, back) }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            SnackbarHost(snackbar, Modifier.padding(bottom = 72.dp))
            vm.importing?.let {
                Surface(color = MaterialTheme.colorScheme.inverseSurface) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
                        Text("${it.label}: ${it.done + 1} of ${it.total}")
                        LinearProgressIndicator({ it.done.toFloat() / it.total }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    problem?.let { p ->
        if (p.storeSearch == null) MessageDialog(p.title, p.text, { problem = null })
        else MessageDialog(p.title, p.text, { problem = null }, "Find a reader", { problem = null; searchStore(context, p.storeSearch) }, "Close")
    }
    vm.failedImport?.let { failed ->
        MessageDialog(
            if (failed.files.size == 1) "One file wasn't added" else "${failed.files.size} files weren't added",
            failed.files.joinToString("\n\n") { "${it.name}\n${it.reason}" },
            { vm.failedImport = null }, "Try again",
            { vm.failedImport = null; vm.import(failed.files.map { it.uri }, failed.folderId) }, "Close",
        )
    }
}

/** The item behind this screen was deleted or replaced, so leave it. */
@Composable
private fun Gone(at: NavBackStackEntry, back: () -> Unit) = LaunchedEffect(at) { back() }
