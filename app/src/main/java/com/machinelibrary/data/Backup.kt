package com.machinelibrary.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

const val BACKUP_FORMAT = 1
private const val MANIFEST = "manifest.json"
private const val MAX_MANIFEST_BYTES = 50_000_000

@Serializable
data class AssetInfo(val name: String, val bytes: Long)

@Serializable
data class Manifest(
    val app: String,
    val formatVersion: Int,
    val exportedAt: Long,
    val entries: List<Entry>,
    val assets: List<AssetInfo>,
)

@Serializable
private data class Header(val app: String, val formatVersion: Int)

/** The message is shown to the user as is. */
class BackupException(message: String) : IOException(message)

private val json = Json { ignoreUnknownKeys = true }
private val UUID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
private val ASSET = Regex("${UUID.pattern}\\.(${EXTENSIONS.values.joinToString("|")})")

/** Layout: manifest.json first, then assets/<name> for each file it lists. */
fun writeBackup(out: OutputStream, entries: List<Entry>, assetsDir: File, now: Long, step: () -> Unit) {
    val assets = entries.flatMap { listOfNotNull(it.asset, it.cover) }.distinct()
        .map { AssetInfo(it, File(assetsDir, it).length()) }
    ZipOutputStream(out.buffered()).use { zip ->
        zip.setLevel(Deflater.BEST_SPEED) // photos and PDFs are already compressed
        zip.putNextEntry(ZipEntry(MANIFEST))
        zip.write(json.encodeToString(Manifest(APP, BACKUP_FORMAT, now, entries, assets)).toByteArray())
        zip.closeEntry()
        for (asset in assets) {
            step()
            zip.putNextEntry(ZipEntry("assets/${asset.name}"))
            File(assetsDir, asset.name).inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}

private const val APP = "MachineLibrary"

/** Unpacks into [staging] and returns the manifest only if everything in it checks out. */
fun readBackup(input: InputStream, staging: File, step: () -> Unit): Manifest {
    val damaged = "This backup is damaged or incomplete. Try another copy."
    try {
        ZipInputStream(input.buffered()).use { zip ->
            if (zip.nextEntry?.name != MANIFEST) throw BackupException("This is not a Machine Library backup.")
            val text = zip.readAtMost(MAX_MANIFEST_BYTES) ?: throw BackupException(damaged)
            val header = json.decodeFromString<Header>(text)
            if (header.app != APP) throw BackupException("This is not a Machine Library backup.")
            if (header.formatVersion != BACKUP_FORMAT)
                throw BackupException("This backup was made by a newer version of Machine Library. Update the app, then try again.")
            val manifest = json.decodeFromString<Manifest>(text)
            if (!isConsistent(manifest)) throw BackupException(damaged)
            if (staging.usableSpace < manifest.assets.sumOf { it.bytes } + 20_000_000)
                throw BackupException("There is not enough free space on this phone to restore this backup.")

            val waiting = manifest.assets.associate { "assets/${it.name}" to it.bytes }.toMutableMap()
            while (true) {
                val name = (zip.nextEntry ?: break).name
                step()
                val bytes = waiting.remove(name) ?: throw BackupException(damaged)
                File(staging, name.removePrefix("assets/")).outputStream().use { out ->
                    val buffer = ByteArray(65_536)
                    var left = bytes
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        left -= n
                        if (left < 0) throw BackupException(damaged)
                        out.write(buffer, 0, n)
                    }
                    if (left != 0L) throw BackupException(damaged)
                    out.fd.sync()
                }
            }
            if (waiting.isNotEmpty()) throw BackupException(damaged)
            return manifest
        }
    } catch (e: BackupException) {
        throw e
    } catch (e: IOException) {
        throw BackupException(if (e.isDiskFull()) "This phone ran out of space while reading the backup." else damaged)
    } catch (_: IllegalArgumentException) { // malformed JSON or zip names
        throw BackupException(damaged)
    }
}

private fun InputStream.readAtMost(limit: Int): String? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(65_536)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toString("UTF-8")
        if (out.size() + n > limit) return null
        out.write(buffer, 0, n)
    }
}

internal fun isConsistent(m: Manifest): Boolean {
    val assets = m.assets.associateBy { it.name }
    if (assets.size != m.assets.size || m.assets.any { !ASSET.matches(it.name) || it.bytes < 0 }) return false
    val byId = m.entries.associateBy { it.id }
    if (byId.size != m.entries.size) return false
    val reachesTop = HashSet<String>()
    return m.entries.all { e ->
        val fieldsOk = UUID.matches(e.id) && e.title.isNotBlank() && when (e.kind) {
            Kind.FOLDER -> e.color != null && (e.cover == null || e.cover in assets)
            Kind.LINK -> e.url != null && Links.isValid(e.url) && e.domain != null
            Kind.FILE -> e.asset in assets && e.mime in EXTENSIONS && e.originalName != null
        }
        // Walk up to the top level. A missing parent, a non-folder parent or a loop means a broken tree.
        val trail = LinkedHashSet<String>()
        var at: Entry? = e
        var treeOk = true
        while (at != null && at.id !in reachesTop) {
            if (!trail.add(at.id)) { treeOk = false; break }
            val parentId = at.parentId ?: break
            at = byId[parentId]
            if (at?.kind != Kind.FOLDER) { treeOk = false; break }
        }
        if (treeOk) reachesTop += trail
        fieldsOk && treeOk
    }
}
