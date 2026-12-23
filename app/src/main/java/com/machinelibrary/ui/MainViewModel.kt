package com.machinelibrary.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.machinelibrary.data.BackupException
import com.machinelibrary.data.Entry
import com.machinelibrary.data.ImportFailure
import com.machinelibrary.data.StagedRestore
import com.machinelibrary.data.isDiskFull
import com.machinelibrary.repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** [undo] is the entry to take back out if he taps Undo. */
class Message(val text: String, val undo: String? = null)
class Task(val label: String, val done: Int, val total: Int)
class FailedImport(val folderId: String?, val files: List<ImportFailure>)

/** Lives as long as the app window, so a copy or a backup carries on while he browses other folders. */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.repository
    val library = repo.library

    private val messageQueue = Channel<Message>(Channel.UNLIMITED)
    val messages = messageQueue.receiveAsFlow()

    /** A card that was just added: the open folder scrolls to it and outlines it. */
    var justAdded by mutableStateOf<String?>(null)
    var importing by mutableStateOf<Task?>(null)
        private set
    var failedImport by mutableStateOf<FailedImport?>(null)

    /** The practice run: at the first start, and from "How to use" in the menu. */
    var showIntro by mutableStateOf(!repo.introSeen)
        private set

    fun openIntro() { showIntro = true }

    fun closeIntro() {
        repo.introSeen = true
        showIntro = false
    }

    private fun say(text: String, undo: String? = null) = messageQueue.trySend(Message(text, undo))
    private fun name(folderId: String?) = library.value?.name(folderId).orEmpty()

    /** A full phone or a failed write must tell him, not crash. */
    private fun act(block: suspend () -> Unit) = viewModelScope.launch { attempt(block) }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        say("That didn't work. Your library is unchanged. Check the free space on this phone.")
        null
    }

    fun createFolder(name: String, parent: String?) = act { justAdded = repo.createFolder(name, parent) }
    suspend fun newFolderId(name: String, parent: String?) = attempt { repo.createFolder(name, parent) }

    fun saveLink(url: String, folderId: String?) = act {
        val id = repo.saveLink(url, folderId)
        justAdded = id
        say("Saved to ${name(folderId)}", undo = id)
    }

    fun import(uris: List<Uri>, folderId: String?) {
        if (uris.isEmpty()) return
        act {
            try {
                val result = repo.import(uris, folderId) { importing = Task("Adding files", it, uris.size) }
                result.saved.lastOrNull()?.let {
                    justAdded = it
                    say("Added ${count(result.saved.size, "file")} to ${name(folderId)}", undo = it.takeIf { result.saved.size == 1 })
                }
                if (result.failed.isNotEmpty()) failedImport = FailedImport(folderId, result.failed)
            } finally {
                importing = null
            }
        }
    }

    fun rename(id: String, title: String) = act { repo.rename(id, title) }
    fun setColor(id: String, color: String) = act { repo.setColor(id, color) }
    fun removeCover(id: String) = act { repo.removeCover(id) }
    fun setCover(id: String, from: Entry) = act { coverResult(repo.setCover(id, from)) }
    fun setCover(id: String, from: Uri) = act { coverResult(repo.setCover(id, from)) }
    private fun coverResult(ok: Boolean) { if (!ok) say("That picture couldn't be used as a cover.") }

    fun reorder(parent: String?, ids: List<String>) = act { repo.reorder(parent, ids) }

    fun move(id: String, parent: String?) = act {
        say(if (repo.move(id, parent)) "Moved to ${name(parent)}" else "A folder can't be moved into itself.")
    }

    fun delete(e: Entry) = act {
        repo.delete(e.id)
        say("Deleted ${e.title}")
    }

    fun undoSave(id: String) = act { repo.delete(id) }

    // Backup and restore

    var backupTask by mutableStateOf<Task?>(null)
        private set
    var staged by mutableStateOf<StagedRestore?>(null)
        private set
    var backupError by mutableStateOf<String?>(null)
    var lastExport by mutableStateOf(repo.lastExport)
        private set
    var restored by mutableStateOf(false)
    private var backupJob: Job? = null

    private fun backupWork(block: suspend () -> Unit) {
        backupJob = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                backupError = e.message
            } catch (e: Exception) {
                backupError = if (e is IOException && e.isDiskFull()) "There is not enough free space. Nothing in your library was changed."
                else "It didn't finish. Nothing in your library was changed. Try again, or choose another place."
            } finally {
                backupTask = null
            }
        }
    }

    fun export(to: Uri) = backupWork {
        val total = library.value?.entries.orEmpty().flatMap { listOfNotNull(it.asset, it.cover) }.size
        backupTask = Task("Saving backup", 0, total)
        repo.export(to) { backupTask = Task("Saving backup", it, total) }
        lastExport = repo.lastExport
        say("Backup saved")
    }

    fun checkBackup(from: Uri) = backupWork {
        backupTask = Task("Checking backup", 0, 0)
        staged = repo.stageRestore(from) { backupTask = Task("Checking backup", it, 0) }
    }

    fun cancelBackupWork() { backupJob?.cancel() }

    fun discardRestore() {
        staged = null
        repo.discardRestore()
    }

    fun confirmRestore() {
        val restore = staged ?: return
        staged = null
        backupWork {
            backupTask = Task("Replacing library", 0, 0)
            repo.commitRestore(restore)
            restored = true
            say("Library restored: ${contentsLabel(restore.manifest.entries)}")
        }
    }
}
