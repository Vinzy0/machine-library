package com.machinelibrary.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = shadowOf(context.contentResolver)
    private lateinit var job: Job
    private lateinit var repo: Repository
    private var fetch: (String) -> LinkPreview? = { throw IOException("offline") }

    private val pdf = "%PDF-1.4 pump manual".toByteArray()
    private val jpeg = picture(Bitmap.CompressFormat.JPEG)
    private val png = picture(Bitmap.CompressFormat.PNG)

    @Before fun open() {
        job = SupervisorJob()
        repo = Repository(context, CoroutineScope(job + Dispatchers.Default)) { fetch(it) }
    }

    @After fun close() = runBlocking {
        job.cancelAndJoin()
        repo.close()
    }

    /** What an app restart does: new process state over the same storage. */
    private fun restart() { close(); open() }

    private fun picture(format: Bitmap.CompressFormat) = ByteArrayOutputStream().also {
        Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).compress(format, 90, it)
    }.toByteArray()

    private fun source(name: String, bytes: ByteArray): Uri = Uri.parse("content://other.app/$name").also {
        resolver.registerInputStreamSupplier(it) { ByteArrayInputStream(bytes) }
    }

    private suspend fun lib(until: (Library) -> Boolean = { true }): Library =
        withTimeout(10_000) { repo.library.filterNotNull().first(until) }

    private suspend fun lib(size: Int) = lib { it.entries.size == size }

    private suspend fun import(name: String, bytes: ByteArray, folder: String?) =
        repo.import(listOf(source(name, bytes)), folder).saved.single()

    private fun storedFiles() = File(context.filesDir, "assets").list()!!.toSet()

    @Test fun `everything survives a restart`() = runBlocking {
        val machine = repo.createFolder(" Air Compressor ", null)
        val inner = repo.createFolder("Photos", machine)
        repo.saveLink("https://www.udemy.com/course/air-systems/", machine)
        import("Manual.pdf", pdf, machine)
        import("plate.jpg", jpeg, inner)
        import("diagram.png", png, machine)
        val before = lib(6)
        restart()
        val after = lib(6)
        assertEquals(listOf("Photos", "Air systems", "Manual", "diagram"), after.children(machine).map { it.title })
        assertEquals("Air Compressor", after[machine]!!.title)
        assertEquals(before.entries.map { it.id to it.position }, after.entries.map { it.id to it.position })
        val manual = after.children(machine).single { it.mime == PDF }
        assertArrayEquals(pdf, repo.assetFile(manual.asset!!).readBytes())
    }

    @Test fun `files with the same name stay separate and show different paths`() = runBlocking {
        val a = repo.createFolder("Lathe", null)
        val b = repo.createFolder("Mill", null)
        import("Manual.pdf", pdf, a)
        import("Manual.pdf", "%PDF-1.4 other".toByteArray(), b)
        val found = lib(4).search("manual.PDF")
        assertEquals(setOf("Library › Lathe", "Library › Mill"), found.map { lib().pathLabel(it.parentId) }.toSet())
        assertEquals(2, found.map { it.asset }.toSet().size)
    }

    @Test fun `search looks at titles, filenames and sites`() = runBlocking {
        val f = import("SKF-6204.pdf", pdf, null)
        repo.rename(f, "Bearing sheet")
        repo.saveLink("https://www.grundfos.com/", null, "Pump curves")
        repo.createFolder("100% wash_down", null)
        val l = lib { it[f]?.title == "Bearing sheet" && it.entries.size == 3 }
        for (q in listOf("bearing", "6204", "sheet bearing")) assertEquals(q, listOf(f), l.search(q).map { it.id })
        assertEquals("Pump curves", l.search("GRUNDFOS").single().title)
        assertEquals("100% wash_down", l.search("%").single().title)
        assertTrue(l.search("  ").isEmpty() && l.search("nothing").isEmpty())
    }

    @Test fun `one bad file is reported by name and leaves nothing behind`() = runBlocking {
        val broken = Uri.parse("content://other.app/broken.pdf")
        resolver.registerInputStreamSupplier(broken) {
            object : InputStream() {
                var left = 5000
                override fun read(): Int = if (left-- > 0) 1 else throw IOException("card removed")
            }
        }
        val own = Uri.parse("content://${context.packageName}.files/library/x.pdf")
        val result = repo.import(
            listOf(source("ok.pdf", pdf), broken, source("notes.docx", "PK not an epub".toByteArray()), own, Uri.parse("file:///data/secret.pdf"), source("empty.pdf", ByteArray(0))), null,
        )
        assertEquals(1, result.saved.size)
        assertEquals(listOf("broken.pdf", "notes.docx"), result.failed.take(2).map { it.name })
        assertEquals(5, result.failed.size)
        assertEquals(1, lib(1).entries.size)
        assertEquals(1, storedFiles().size)
    }

    @Test fun `importing into a folder that is gone fails cleanly`() = runBlocking {
        val result = repo.import(listOf(source("a.pdf", pdf)), "00000000-0000-0000-0000-000000000000")
        assertEquals(1, result.failed.size)
        assertTrue(storedFiles().isEmpty())
    }

    @Test fun `type comes from the content, not the name`() = runBlocking {
        val id = import("scan.pdf", jpeg, null)
        assertEquals(JPEG, lib(1)[id]!!.mime)
        val epub = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use {
                val body = EPUB.toByteArray()
                it.putNextEntry(ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED; size = body.size.toLong(); crc = java.util.zip.CRC32().apply { update(body) }.value
                })
                it.write(body)
            }
        }.toByteArray()
        val book = import("book.bin", epub, null)
        assertEquals(EPUB, lib(2)[book]!!.mime)
    }

    @Test fun `a camera file name becomes a date, a real name stays`() = runBlocking {
        for (name in listOf("1000000023.jpg", "IMG_20261224_101500.jpg", "PXL_20260101.jpg")) import(name, jpeg, null)
        import("Pump 3.jpg", jpeg, null)
        import("20261224.pdf", pdf, null)
        val titles = lib(5).children(null).map { it.title }
        assertTrue(titles.take(3).toString(), titles.take(3).all { it.startsWith("Photo ") })
        assertEquals(listOf("Pump 3", "20261224"), titles.drop(3))
        assertEquals(1, lib(5).search("1000000023").size)
    }

    @Test fun `a folder cannot move into itself or below itself`() = runBlocking {
        val a = repo.createFolder("A", null)
        val b = repo.createFolder("B", a)
        val c = repo.createFolder("C", b)
        lib(3)
        assertFalse(repo.move(a, a))
        assertFalse(repo.move(a, c))
        assertNull(lib(3)[a]!!.parentId)
        assertTrue(repo.move(c, a))
        val l = lib { it[c]!!.parentId == a }
        assertEquals(listOf(b, c), l.children(a).map { it.id })
        assertTrue(repo.move(b, null))
        assertEquals(listOf(a, b), lib { it[b]!!.parentId == null }.children(null).map { it.id })
    }

    @Test fun `order, color and cover survive a move and a restart`() = runBlocking {
        val shop = repo.createFolder("Shop", null)
        val a = repo.createFolder("A", null)
        val b = repo.createFolder("B", null)
        val photo = import("p.jpg", jpeg, a)
        repo.setColor(a, "red")
        assertTrue(repo.setCover(a, lib(4)[photo]!!))
        repo.reorder(null, listOf(b, a, shop))
        repo.move(a, shop)
        restart()
        val l = lib(4)
        assertEquals(listOf(b, shop), l.children(null).map { it.id })
        assertEquals("red", l[a]!!.color)
        assertEquals(listOf(photo), l.children(a).map { it.id })
        assertTrue(repo.assetFile(l[a]!!.cover!!).length() > 0)
        repo.delete(photo)
        assertTrue("cover is its own copy", repo.assetFile(l[a]!!.cover!!).exists())
        repo.removeCover(a)
        assertTrue(storedFiles().isEmpty())
    }

    @Test fun `deleting a folder removes its contents and only its files`() = runBlocking {
        val a = repo.createFolder("A", null)
        val inner = repo.createFolder("Inner", a)
        import("gone.pdf", pdf, inner)
        val kept = import("kept.pdf", pdf, null)
        assertEquals(2, lib(4).contents(a).size)
        repo.delete(a)
        assertEquals(kept, lib(1).entries.single().id)
        assertEquals(setOf(lib()[kept]!!.asset), storedFiles())
    }

    @Test fun `a link saved offline gets its preview later and keeps a renamed title`() = runBlocking {
        val plain = repo.saveLink("https://example.com/belt-alignment", null)
        val renamed = repo.saveLink("https://example.com/other", null)
        repo.rename(renamed, "My title")
        assertEquals("Belt alignment", lib { it[renamed]?.title == "My title" }[plain]!!.title)
        restart()
        assertEquals(Preview.PENDING, lib(2)[plain]!!.preview)
        fetch = { LinkPreview("Fetched", jpeg) }
        repo.retryPreviews()
        val l = lib { l -> l.entries.size == 2 && l.entries.all { it.preview == Preview.READY } }
        assertEquals("Fetched", l[plain]!!.title)
        assertEquals("My title", l[renamed]!!.title)
        assertTrue(repo.thumbFile(plain).length() > 0)
    }

    @Test fun `a site that refuses still leaves a usable link`() = runBlocking {
        fetch = { null }
        val id = repo.saveLink("https://www.udemy.com/course/plc-basics/", null)
        val e = lib { it[id]?.preview == Preview.NONE }[id]!!
        assertEquals("Plc basics", e.title)
        assertEquals("https://www.udemy.com/course/plc-basics/", e.url)
    }

    @Test fun `recent destinations come from the latest saves`() = runBlocking {
        assertEquals(listOf(null), lib().recentDestinations())
        val a = repo.createFolder("A", null); Thread.sleep(5)
        val b = repo.createFolder("B", null); Thread.sleep(5)
        repo.saveLink("https://a.com", a)
        assertEquals(listOf(a, b), lib(3).recentDestinations())
        assertNotNull(lib().duplicateOf("https://a.com", a))
        assertNull(lib().duplicateOf("https://a.com", b))
    }

    // Backup and restore

    private suspend fun sample() {
        val a = repo.createFolder("Air Compressor", null)
        val b = repo.createFolder("Fotos ñ 机", a)
        val photo = import("plate.jpg", jpeg, b)
        import("Manual.pdf", pdf, a)
        repo.saveLink("https://a.com/x?y=1&z=%22", a, "Named by app")
        repo.createFolder("Empty", null)
        repo.setColor(a, "teal")
        repo.setCover(a, lib(6)[photo]!!)
        repo.reorder(a, lib(6).children(a).map { it.id }.reversed())
        lib { it[a]!!.cover != null && it[a]!!.color == "teal" && it.children(a).last().id == b }
    }

    private suspend fun exportBytes(): ByteArray {
        val to = Uri.parse("content://other.app/backup.zip")
        val out = ByteArrayOutputStream()
        resolver.registerOutputStreamSupplier(to) { out }
        repo.export(to)
        return out.toByteArray()
    }

    /** All that must come back: tree, order, names, colors and the bytes of each file. */
    private fun describe(l: Library) = l.entries.sortedBy { it.id }.map { e ->
        listOf(
            e.id, e.parentId, e.kind, e.title, e.position, e.createdAt, e.color, e.url, e.domain, e.originalName, e.mime,
            e.asset?.let { repo.assetFile(it).readBytes().toList() }, e.cover?.let { repo.assetFile(it).readBytes().toList() },
        )
    }

    private suspend fun wipe() {
        lib().children(null).forEach { repo.delete(it.id) }
        lib(0)
        assertTrue(storedFiles().isEmpty())
    }

    @Test fun `backup restores an identical library`() = runBlocking {
        sample()
        val before = describe(lib())
        assertEquals(0L, repo.lastExport)
        val zip = exportBytes()
        assertNotEquals(0L, repo.lastExport)
        wipe()
        repo.createFolder("Something else", null)
        val staged = repo.stageRestore(source("b.zip", zip))
        assertEquals("Something else", lib(1).entries.single().title) // checking changes nothing
        assertEquals(6, staged.manifest.entries.size)
        repo.commitRestore(staged)
        assertEquals(before, describe(lib(6)))
        restart()
        assertEquals(before, describe(lib(6)))
        assertEquals(3, storedFiles().size)
    }

    @Test fun `a restored title is not replaced when its preview is fetched again`() = runBlocking {
        fetch = { LinkPreview("First title", jpeg) }
        val id = repo.saveLink("https://a.com/", null)
        lib { it[id]?.preview == Preview.READY }
        val zip = exportBytes()
        fetch = { LinkPreview("Changed on the site", jpeg) }
        repo.commitRestore(repo.stageRestore(source("b.zip", zip)))
        assertEquals("First title", lib { it[id]?.customTitle == true && it[id]?.preview == Preview.READY }[id]!!.title)
    }

    @Test fun `every damaged backup is refused and the library is untouched`() = runBlocking {
        sample()
        val zip = exportBytes()
        val before = describe(lib())
        val filesBefore = storedFiles()
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(zip.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; entries[e.name] = z.readBytes() } }
        fun pack(change: (LinkedHashMap<String, ByteArray>) -> Unit) = ByteArrayOutputStream().also { out ->
            val copy = LinkedHashMap(entries).also(change)
            ZipOutputStream(out).use { z -> copy.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        }.toByteArray()
        fun manifest(change: (String) -> String) = pack { m ->
            val old = String(m["manifest.json"]!!)
            val new = change(old)
            assertNotEquals(old, new)
            m["manifest.json"] = new.toByteArray()
        }
        val asset = entries.keys.last()
        val folderId = lib().children(null).first().id
        val bad = mapOf(
            "not a zip" to "hello".toByteArray(),
            "empty file" to ByteArray(0),
            "another zip" to pack { it.remove("manifest.json") },
            "cut short" to zip.copyOf(zip.size / 2),
            "flipped bits" to zip.copyOf().also { b -> for (i in b.size / 2 until b.size / 2 + 40) b[i] = (b[i].toInt() xor 0x5A).toByte() },
            "missing file" to pack { it.remove(asset) },
            "file of another size" to pack { it[asset] = ByteArray(3) },
            "longer file" to pack { it[asset] = it[asset]!! + 1 },
            "unlisted file" to pack { it["assets/extra.pdf"] = pdf },
            "path outside the library" to pack { it["../../databases/library.db"] = pdf },
            "bad asset name" to manifest { it.replace(asset.removePrefix("assets/"), "../../evil.pdf") },
            "newer version" to manifest { it.replace("\"formatVersion\":1", "\"formatVersion\":2") },
            "another app" to manifest { it.replace("\"app\":\"MachineLibrary\"", "\"app\":\"Other\"") },
            "missing parent" to manifest { it.replace("\"parentId\":\"$folderId\"", "\"parentId\":\"00000000-0000-0000-0000-000000000000\"") },
            "parent is itself" to manifest { it.replace("\"id\":\"$folderId\",\"parentId\":null", "\"id\":\"$folderId\",\"parentId\":\"$folderId\"") },
            "dangerous link" to manifest { it.replace("https://a.com", "javascript://a.com") },
            "not JSON" to manifest { "{" },
        )
        for ((what, bytes) in bad) {
            try {
                repo.stageRestore(source("bad.zip", bytes))
                fail("$what was accepted")
            } catch (e: BackupException) {
                assertTrue(what, e.message!!.length > 20)
            }
            assertFalse(what, File(context.filesDir, "staging").exists())
        }
        assertEquals(before, describe(lib()))
        assertEquals(filesBefore, storedFiles())
    }

    @Test fun `an abandoned restore and half-copied files are cleared at the next start`() = runBlocking {
        sample()
        val before = describe(lib())
        repo.stageRestore(source("b.zip", exportBytes()))
        File(context.filesDir, "assets/11111111-1111-1111-1111-111111111111.pdf").writeBytes(pdf) // moved in, never committed
        restart()
        lib(6)
        withTimeout(5_000) { while (storedFiles().size != 3 || File(context.filesDir, "staging").exists()) kotlinx.coroutines.delay(20) }
        assertEquals(before, describe(lib()))
    }

    @Test fun `a failed export is not recorded as a backup`() = runBlocking {
        sample()
        val to = Uri.parse("content://other.app/full.zip")
        resolver.registerOutputStreamSupplier(to) {
            object : java.io.OutputStream() { override fun write(b: Int) = throw IOException("full") }
        }
        try { repo.export(to); fail() } catch (_: IOException) {}
        assertEquals(0L, repo.lastExport)
    }

    @Test fun `loops anywhere in the tree are found`() {
        fun folder(id: String, parent: String?) = Entry("$id$id$id$id$id$id$id$id-0000-0000-0000-000000000000", parent?.let { "$it$it$it$it$it$it$it$it-0000-0000-0000-000000000000" }, Kind.FOLDER, "x", true, 0, 0, color = "red")
        fun check(vararg e: Entry) = isConsistent(Manifest("MachineLibrary", 1, 0, e.toList(), emptyList()))
        assertTrue(check(folder("c", "b"), folder("a", null), folder("b", "a")))
        assertFalse(check(folder("a", "b"), folder("b", "a")))
        assertFalse(check(folder("c", "b"), folder("a", "b"), folder("b", "a"), folder("d", null)))
        assertFalse(check(folder("a", null), folder("a", null)))
    }
}
