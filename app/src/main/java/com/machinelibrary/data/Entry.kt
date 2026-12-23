package com.machinelibrary.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

enum class Kind { FOLDER, LINK, FILE }

/** PENDING: still to be made. READY: thumbs/<id>.jpg exists. NONE: show the type icon. */
enum class Preview { PENDING, READY, NONE }

/** One card in the library. A null [parentId] is the top level. Also the record format inside a backup. */
@Serializable
@Entity(
    foreignKeys = [ForeignKey(
        entity = Entry::class, parentColumns = ["id"], childColumns = ["parentId"],
        onDelete = ForeignKey.CASCADE, deferred = true,
    )],
    indices = [Index("parentId")],
)
data class Entry(
    @PrimaryKey val id: String,
    val parentId: String?,
    val kind: Kind,
    val title: String,
    /** True once the title is settled, so a fetched page title must not replace it. */
    val customTitle: Boolean,
    val position: Int,
    val createdAt: Long,
    val preview: Preview = Preview.NONE,
    // Folder
    val color: String? = null,
    val cover: String? = null,
    // Link
    val url: String? = null,
    val domain: String? = null,
    // File
    val asset: String? = null,
    val originalName: String? = null,
    val mime: String? = null,
)

@Dao
interface EntryDao {
    @Query("SELECT * FROM Entry ORDER BY position, createdAt")
    fun observe(): Flow<List<Entry>>

    @Query("SELECT * FROM Entry ORDER BY position, createdAt")
    suspend fun all(): List<Entry>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM Entry WHERE parentId IS :parentId")
    suspend fun nextPosition(parentId: String?): Int

    @Insert
    suspend fun insert(entries: List<Entry>)

    @Transaction
    suspend fun append(entry: Entry) = insert(listOf(entry.copy(position = nextPosition(entry.parentId))))

    @Query("UPDATE Entry SET title = :title, customTitle = 1 WHERE id = :id")
    suspend fun rename(id: String, title: String)

    @Query("UPDATE Entry SET title = :title WHERE id = :id AND customTitle = 0")
    suspend fun setFetchedTitle(id: String, title: String)

    @Query("UPDATE Entry SET preview = :preview WHERE id = :id")
    suspend fun setPreview(id: String, preview: Preview)

    @Query("UPDATE Entry SET color = :color WHERE id = :id")
    suspend fun setColor(id: String, color: String)

    @Query("UPDATE Entry SET cover = :cover WHERE id = :id")
    suspend fun setCover(id: String, cover: String?): Int

    @Query("UPDATE Entry SET position = :position WHERE id = :id AND parentId IS :parentId")
    suspend fun setPosition(id: String, parentId: String?, position: Int)

    @Transaction
    suspend fun reorder(parentId: String?, ids: List<String>) =
        ids.forEachIndexed { i, id -> setPosition(id, parentId, i) }

    @Query("UPDATE Entry SET parentId = :parentId, position = :position WHERE id = :id")
    suspend fun setParent(id: String, parentId: String?, position: Int)

    @Query("SELECT parentId FROM Entry WHERE id = :id")
    suspend fun parentOf(id: String): String?

    /** Returns false when the target is the entry itself or sits inside it. */
    @Transaction
    suspend fun move(id: String, parentId: String?): Boolean {
        var ancestor = parentId
        while (ancestor != null) {
            if (ancestor == id) return false
            ancestor = parentOf(ancestor)
        }
        setParent(id, parentId, nextPosition(parentId))
        return true
    }

    /** Folder contents go with it through the foreign key. */
    @Query("DELETE FROM Entry WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM Entry")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(entries: List<Entry>) {
        deleteAll()
        insert(entries)
    }
}

@Database(entities = [Entry::class], version = 1)
abstract class LibraryDb : RoomDatabase() {
    abstract fun entries(): EntryDao
}
