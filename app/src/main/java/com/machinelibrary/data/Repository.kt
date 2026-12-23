package com.machinelibrary.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.content.edit
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

data class ImportFailure(val uri: Uri, val name: String, val reason: String)
data class ImportResult(val saved: List<String>, val failed: List<ImportFailure>)

/** A backup that passed every check and waits, unpacked, for the user's go-ahead. */
class StagedRestore(val manifest: Manifest)

fun IOException.isDiskFull() = generateSequence<Throwable>(this) { it.cause }
    .any { it is ErrnoException && it.errno == OsConstants.ENOSPC }

/** The folder colors, in the order new folders take them. The palette itself lives in the theme. */
val FOLDER_COLORS = listOf("brass", "blue", "green", "orange", "steel", "teal", "red", "graphite")

class Repository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val fetchPreview: (String) -> LinkPreview? = ::fetchLinkPreview,
) {
    private val db = Room.databaseBuilder(context, LibraryDb::class.java, "library.db").build()
    private val dao = db.entries()
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val assets = File(context.filesDir, "assets").apply { mkdirs() }
    private val thumbs = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val staging = File(context.filesDir, "staging")

    /** Held by anything that adds, removes or reads stored files, so clean-up never races a copy. */
    private val files = Mutex()
    private val filePreviews = Channel<Unit>(Channel.CONFLATED)
    private val linkPreviews = Channel<Unit>(Channel.CONFLATED)

    /** Null until the first read finishes. */
    val library: StateFlow<Library?> = dao.observe().map(::Library).stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch(Dispatchers.IO) {
            // None of this is worth a crash. On a full phone these writes fail, and a crash here would repeat at every start.
            runCatching { files.withLock { staging.deleteRecursively(); removeOrphans() } }
            launch { for (tick in filePreviews) runCatching { makeFilePreviews() } }
            launch { for (tick in linkPreviews) runCatching { fetchLinkPreviews() } }
            retryPreviews()
        }
    }

    fun close() = db.close()

    fun assetFile(name: String) = File(assets, name)
    fun thumbFile(id: String) = File(thumbs, "$id.jpg")

    // Saving

    suspend fun createFolder(name: String, parentId: String?): String {
        val color = FOLDER_COLORS[dao.nextPosition(parentId) % FOLDER_COLORS.size]
        return add(newEntry(parentId, Kind.FOLDER, name.trim().take(MAX_TITLE), true).copy(color = color))
    }

    suspend fun saveLink(url: String, parentId: String?, subject: String? = null): String {
        require(Links.isValid(url))
        val title = Links.titleFromSubject(subject)
        val id = add(
            newEntry(parentId, Kind.LINK, title ?: Links.fallbackTitle(url), title != null)
                .copy(url = url, domain = Links.domain(url), preview = Preview.PENDING)
        )
        linkPreviews.trySend(Unit)
        return id
    }

    private fun newEntry(parentId: String?, kind: Kind, title: String, custom: Boolean) =
        Entry(UUID.randomUUID().toString(), parentId, kind, title, custom, 0, System.currentTimeMillis())

    private suspend fun add(entry: Entry): String {
        dao.append(entry)
        return entry.id
    }

    /** Copies each file in, publishing it only once its copy is complete. One bad file never stops the rest. */
    suspend fun import(uris: List<Uri>, parentId: String?, onProgress: (Int) -> Unit = {}): ImportResult =
        withContext(Dispatchers.IO) {
            val saved = mutableListOf<String>()
            val failed = mutableListOf<ImportFailure>()
            uris.forEachIndexed { i, uri ->
                currentCoroutineContext().ensureActive()
                onProgress(i)
                var name = "File ${i + 1}"
                try {
                    // Another app must not be able to hand us paths into our own storage.
                    if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority == "${context.packageName}.files")
                        throw FileNotFoundException()
                    name = displayName(uri) ?: name
                    saved += files.withLock { importOne(uri, name, parentId) }
                } catch (e: UnsupportedFile) {
                    failed += ImportFailure(uri, name, "This type of file can't be added. Use PDF, EPUB, PNG or JPEG.")
                } catch (e: IOException) {
                    failed += ImportFailure(uri, name, if (e.isDiskFull()) "This phone is out of space." else "The file couldn't be read.")
                } catch (e: SecurityException) {
                    failed += ImportFailure(uri, name, "The file couldn't be read.")
                } catch (e: android.database.sqlite.SQLiteException) {
                    failed += ImportFailure(uri, name, "The folder or the library couldn't be updated.")
                } catch (e: RuntimeException) { // file providers in other apps can throw anything
                    currentCoroutineContext().ensureActive()
                    failed += ImportFailure(uri, name, "The app that holds this file didn't share it.")
                }
            }
            if (saved.isNotEmpty()) filePreviews.trySend(Unit)
            ImportResult(saved, failed)
        }

    private class UnsupportedFile : Exception()

    private suspend fun importOne(uri: Uri, name: String, parentId: String?): String {
        val tmp = File(assets, "${UUID.randomUUID()}.tmp")
        var asset: File? = null
        try {
            (context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()).use { input ->
                tmp.outputStream().use { out -> input.copyTo(out, 65_536); out.fd.sync() }
            }
            val mime = sniffMime(tmp) ?: throw UnsupportedFile()
            asset = File(assets, tmp.nameWithoutExtension + "." + EXTENSIONS[mime])
            if (!tmp.renameTo(asset)) throw IOException("rename")
            val title = photoTitle(asset, name, mime) ?: name.substringBeforeLast('.').ifBlank { name }.take(MAX_TITLE)
            return add(
                newEntry(parentId, Kind.FILE, title, true)
                    .copy(asset = asset.name, originalName = name, mime = mime, preview = Preview.PENDING)
            )
        } catch (e: Throwable) {
            asset?.delete()
            throw e
        } finally {
            tmp.delete()
        }
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()?.ifBlank { null } ?: uri.lastPathSegment?.substringAfterLast('/')

    // Organizing

    suspend fun rename(id: String, title: String) = dao.rename(id, title.trim().take(MAX_TITLE))
    suspend fun setColor(id: String, color: String) = dao.setColor(id, color)
    suspend fun move(id: String, parentId: String?): Boolean = dao.move(id, parentId)
    suspend fun reorder(parentId: String?, ids: List<String>) = dao.reorder(parentId, ids)

    suspend fun delete(id: String) = withContext(Dispatchers.IO + NonCancellable) {
        files.withLock {
            dao.delete(id)
            removeOrphans()
        }
    }

    /** The cover is its own copy, so deleting the photo it came from leaves the folder intact. */
    suspend fun setCover(folderId: String, from: Entry) = withContext(Dispatchers.IO) {
        val photo = from.asset?.takeIf { from.mime?.startsWith("image/") == true }
        storeCover(folderId, photo?.let(::assetFile) ?: thumbFile(from.id))
    }

    suspend fun setCover(folderId: String, from: Uri) = withContext(Dispatchers.IO) {
        val tmp = File.createTempFile("cover", null, context.cacheDir)
        try {
            context.contentResolver.openInputStream(from)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            storeCover(folderId, tmp)
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } finally {
            tmp.delete()
        }
    }

    private suspend fun storeCover(folderId: String, source: File): Boolean {
        val bitmap = runCatching { decodeScaled(source, 1024) }.getOrNull() ?: return false
        return files.withLock {
            val asset = assetFile("${UUID.randomUUID()}.jpg")
            try {
                bitmap.saveJpeg(asset)
                dao.setCover(folderId, asset.name)
                true
            } catch (_: IOException) {
                false
            } finally {
                removeOrphans() // the previous cover, or this one if it was not recorded
            }
        }
    }

    suspend fun removeCover(folderId: String) = withContext(Dispatchers.IO) {
        files.withLock {
            dao.setCover(folderId, null)
            removeOrphans()
        }
    }

    /** Deletes stored files no entry points at. Call with [files] held. */
    private suspend fun removeOrphans() {
        val entries = dao.all()
        val usedAssets = entries.flatMapTo(HashSet()) { listOfNotNull(it.asset, it.cover) }
        assets.listFiles()?.forEach { if (it.name !in usedAssets) it.delete() }
        val usedThumbs = entries.mapTo(HashSet()) { "${it.id}.jpg" }
        thumbs.listFiles()?.forEach { if (it.name.removeSuffix(".tmp") !in usedThumbs) it.delete() }
    }

    // Previews

    /** Picks up whatever is still waiting, for example links saved while offline. */
    fun retryPreviews() {
        filePreviews.trySend(Unit)
        linkPreviews.trySend(Unit)
    }

    private suspend fun makeFilePreviews() {
        for (e in dao.all().filter { it.kind == Kind.FILE && it.preview == Preview.PENDING }) {
            storePreview(e.id, filePreview(assetFile(e.asset!!), e.mime))
        }
    }

    private suspend fun fetchLinkPreviews() = coroutineScope {
        val limit = Semaphore(4)
        dao.all().filter { it.kind == Kind.LINK && it.preview == Preview.PENDING }.forEach { e ->
            launch {
                limit.withPermit {
                    val found = try {
                        fetchPreview(e.url!!)
                    } catch (_: IOException) {
                        return@withPermit // offline or unreachable: stays pending for the next try
                    } catch (_: RuntimeException) {
                        null
                    }
                    found?.title?.let { dao.setFetchedTitle(e.id, it) }
                    storePreview(e.id, found?.image?.let(::decodeImage))
                }
            }
        }
    }

    private fun decodeImage(bytes: ByteArray): Bitmap? {
        val tmp = File.createTempFile("preview", null, context.cacheDir)
        return try {
            tmp.writeBytes(bytes)
            decodeScaled(tmp, 800)
        } catch (_: Throwable) { // same rule as filePreview
            null
        } finally {
            tmp.delete()
        }
    }

    private suspend fun storePreview(id: String, bitmap: Bitmap?) {
        thumbFile(id).delete()
        val stored = bitmap != null && runCatching { bitmap.saveJpeg(thumbFile(id)) }.isSuccess
        dao.setPreview(id, if (stored) Preview.READY else Preview.NONE)
    }

    // Backup and restore

    var introSeen: Boolean
        get() = prefs.getBoolean("introSeen", false)
        set(value) = prefs.edit { putBoolean("introSeen", value) }

    var lastExport: Long
        get() = prefs.getLong("lastExport", 0)
        private set(value) = prefs.edit { putLong("lastExport", value) }

    /** Throws [IOException] and removes the partial file if the export does not finish. */
    suspend fun export(to: Uri, onProgress: (Int) -> Unit = {}) = withContext(Dispatchers.IO) {
        var done = false
        try {
            files.withLock {
                val now = System.currentTimeMillis()
                var step = 0
                val job = currentCoroutineContext()
                val out = context.contentResolver.openOutputStream(to, "wt") ?: throw FileNotFoundException()
                writeBackup(out, dao.all(), assets, now) { job.ensureActive(); onProgress(++step) }
                lastExport = now
                done = true
            }
        } finally {
            if (!done) runCatching { DocumentsContract.deleteDocument(context.contentResolver, to) }
        }
    }

    /** Unpacks and checks a backup beside the current library, which stays untouched. */
    suspend fun stageRestore(from: Uri, onProgress: (Int) -> Unit = {}): StagedRestore = withContext(Dispatchers.IO) {
        discardRestore()
        staging.mkdirs()
        var ok = false
        try {
            val job = currentCoroutineContext()
            var step = 0
            val input = try {
                context.contentResolver.openInputStream(from)
            } catch (_: SecurityException) {
                null
            } catch (_: IOException) {
                null
            } ?: throw BackupException("The backup file couldn't be opened.")
            StagedRestore(readBackup(input, staging) { job.ensureActive(); onProgress(++step) }).also { ok = true }
        } finally {
            if (!ok) discardRestore()
        }
    }

    fun discardRestore() {
        staging.deleteRecursively()
    }

    /**
     * Replaces the library. The database transaction is the switch: files move in under fresh names first,
     * so stopping at any point leaves either the old library or the new one, plus orphans the next start removes.
     */
    suspend fun commitRestore(restore: StagedRestore) = withContext(Dispatchers.IO + NonCancellable) {
        files.withLock {
            try {
                val names = restore.manifest.assets.associate {
                    it.name to "${UUID.randomUUID()}.${it.name.substringAfterLast('.')}"
                }
                for ((old, new) in names) if (!File(staging, old).renameTo(assetFile(new))) throw IOException("rename")
                dao.replaceAll(restore.manifest.entries.map {
                    it.copy(
                        asset = names[it.asset],
                        cover = names[it.cover],
                        // Thumbnails are remade. A title that was already fetched must not change under him.
                        customTitle = it.customTitle || it.preview != Preview.PENDING,
                        preview = if (it.kind == Kind.FOLDER) Preview.NONE else Preview.PENDING,
                    )
                })
            } finally {
                removeOrphans()
                discardRestore()
            }
        }
        retryPreviews()
    }
}
