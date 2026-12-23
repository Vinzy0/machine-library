package com.machinelibrary.data

const val ROOT_NAME = "Library"

/** Read-only view of the whole tree. One person's library fits in memory, so every screen derives from this. */
class Library(val entries: List<Entry>) {
    private val byId = entries.associateBy { it.id }
    private val byParent = entries.groupBy { it.parentId }

    operator fun get(id: String?): Entry? = byId[id]

    fun children(parentId: String?): List<Entry> = byParent[parentId].orEmpty()

    fun folders(parentId: String?): List<Entry> = children(parentId).filter { it.kind == Kind.FOLDER }

    fun name(folderId: String?): String = byId[folderId]?.title ?: ROOT_NAME

    /** Folders from the top level down to [id], inclusive. */
    fun path(id: String?): List<Entry> = generateSequence(byId[id]) { byId[it.parentId] }.toList().asReversed()

    fun pathLabel(folderId: String?): String =
        (listOf(ROOT_NAME) + path(folderId).map { it.title }).joinToString(" › ")

    /** Everything inside [id], at any depth, without [id] itself. */
    fun contents(id: String): List<Entry> = children(id).flatMap { listOf(it) + contents(it.id) }

    /** Where he saved last. Folders without saves count from when they were made, so a new folder is offered too. */
    fun recentDestinations(limit: Int = 4): List<String?> {
        val lastSave = entries.filter { it.kind != Kind.FOLDER }.groupBy { it.parentId }
            .mapValues { (_, saved) -> saved.maxOf { it.createdAt } }
        val made = entries.filter { it.kind == Kind.FOLDER }.associate { it.id as String? to it.createdAt }
        return (made + lastSave).entries.sortedByDescending { it.value }.take(limit).map { it.key }
            .ifEmpty { listOf(null) }
    }

    fun search(query: String): List<Entry> {
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return entries.filter { e ->
            val text = listOfNotNull(e.title, e.originalName, e.domain).joinToString("\n")
            words.all { text.contains(it, ignoreCase = true) }
        }.sortedWith(compareBy({ it.kind != Kind.FOLDER }, { it.title.lowercase() }))
    }

    /** An already saved link to the same address in the same folder. */
    fun duplicateOf(url: String, folderId: String?): Entry? =
        children(folderId).find { it.url != null && Links.sameTarget(it.url, url) }
}
