package com.nsa.notes.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

const val TRASH_DAYS = 30

class NotesRepository(private val db: NotesDatabase, private val prefs: Prefs) {
    private suspend fun onRemoved(ids: List<Long>) { prefs.addTombstones(ids) }
    internal val database get() = db
    private val notes get() = db.noteDao()
    private val folders get() = db.folderDao()

    val activeNotes: Flow<List<NoteEntity>> get() = notes.observeActive()
    val deletedNotes: Flow<List<NoteEntity>> get() = notes.observeDeleted()
    val allFolders: Flow<List<FolderEntity>> get() = folders.observeAll()

    suspend fun ensureDefaultFolders() {
        if (!prefs.foldersMade()) {
            val t = nowMillis()
            if (folders.count() == 0) folders.insertAll(DefaultFolders.mapIndexed { i, (name, style) -> FolderEntity(name = name, style = style, createdAt = t + i) })
            prefs.setFoldersMade()
        }
        if (!prefs.personalRecoloured()) {
            // Personal used to be peach, which is now the colour of "All".
            folders.all().filter { it.name.equals("Personal", ignoreCase = true) && it.style.substringBefore(':') == FolderStyle.Personal.key }.forEach {
                val icon = it.style.substringAfter(':', "")
                folders.update(if (icon.isEmpty()) it.copy(style = FolderStyle.Own.key) else it.copy(style = FolderStyle.withIcon(FolderStyle.Blue.key, icon), createdAt = nowMillis()))
            }
            prefs.setPersonalRecoloured()
        }
    }

    suspend fun get(id: Long): NoteEntity? = notes.get(id)

    /** Inserts or updates; returns the note id. */
    suspend fun save(note: NoteEntity): Long =
        if (note.id == 0L) notes.insert(note) else { notes.update(note); note.id }

    suspend fun moveToTrash(id: Long) = notes.get(id)?.let { notes.update(it.copy(deletedAt = nowMillis(), pinned = false)) }
    suspend fun restore(id: Long) = notes.get(id)?.let { notes.update(it.copy(deletedAt = null, updatedAt = nowMillis())) }
    suspend fun deleteForever(ids: List<Long>) { onRemoved(ids.mapNotNull { notes.get(it)?.createdAt }); ids.forEach { notes.deleteForever(it) } }
    suspend fun emptyTrash() { onRemoved(notes.all().filter { it.deletedAt != null }.map { it.createdAt }); notes.emptyTrash() }
    /** Recently deleted notes are removed for good once they are [TRASH_DAYS] days old; returns how many went. */
    suspend fun purgeExpiredTrash(): Int {
        val cutoff = nowMillis() - TRASH_DAYS * 86_400_000L
        val old = notes.all().filter { (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
        if (old.isEmpty()) return 0
        onRemoved(old.map { it.createdAt }); notes.purgeBefore(cutoff)
        old.forEach { n -> NoteBody.parse(n.body).filterIsInstance<Block.Image>().forEach { deleteStoredImage(it.name) } }
        return old.size
    }
    suspend fun setPinned(id: Long, pinned: Boolean) = notes.get(id)?.let { notes.update(it.copy(pinned = pinned)) }
    suspend fun setLocked(id: Long, locked: Boolean) = notes.get(id)?.let { notes.update(it.copy(locked = locked)) }
    suspend fun markShared(id: Long) = notes.get(id)?.let { notes.update(it.copy(sharedAt = nowMillis())) }

    suspend fun duplicate(id: Long): Long? = notes.get(id)?.let {
        val t = nowMillis()
        notes.insert(it.copy(id = 0, title = if (it.title.isBlank()) "" else it.title + " copy", createdAt = t, updatedAt = t, pinned = false, sharedAt = null, legacyKey = null))
    }

    suspend fun addFolder(name: String, style: String): Long =
        folders.insert(FolderEntity(name = name.trim(), style = style, createdAt = nowMillis(), position = folders.nextPosition()))

    /** Puts the folders in the order of [ids]. */
    suspend fun arrangeFolders(ids: List<Long>) { prefs.setFolderOrderAt(nowMillis()); folders.arrange(ids) }

    /** Sync tells versions of a folder apart by `createdAt`, so a change counts as made now. A new name also leaves a note of the old one. */
    suspend fun editFolder(id: Long, name: String, style: String) {
        val all = folders.all(); val old = all.firstOrNull { it.id == id } ?: return
        val new = old.copy(name = name.trim(), style = style)
        if (new == old) return
        val t = nowMillis(); val from = folderKey(old.name); val to = folderKey(new.name)
        folders.update(new.copy(createdAt = t))
        if (from != to && all.none { it.id != id && folderKey(it.name) == from }) prefs.addFolderTomb(from, FolderTomb(t - 1, to))
    }

    /**
     * Deletes a folder and its notes for good, with their pictures. Notes of it that are locked or already in the trash are
     * not shown in the folder, so they stay where they are, without a folder.
     */
    suspend fun deleteFolder(id: Long) {
        val all = folders.all(); val folder = all.firstOrNull { it.id == id } ?: return
        val doomed = notes.all().filter { it.folderId == id && it.deletedAt == null && !it.locked }
        val key = folderKey(folder.name)
        if (all.none { it.id != id && folderKey(it.name) == key }) prefs.addFolderTomb(key, FolderTomb(nowMillis()))
        deleteForever(doomed.map { it.id })
        notes.detachFolder(id); folders.delete(id)
        fun pictures(l: List<NoteEntity>) = l.flatMap { n -> NoteBody.parse(n.body).filterIsInstance<Block.Image>().map { it.name } }.toSet()
        val gone = pictures(doomed) - pictures(notes.all())   // a copy of a note shares its pictures
        prefs.addGoneImages(gone)
        gone.forEach { deleteStoredImage(it) }
    }

    /** "Clear Data": removes every note and folder. The default folders come back when the app starts again. */
    suspend fun clearAll() { notes.deleteAll(); folders.deleteAll() }

    suspend fun firstFolderId(): Long? = folders.all().minOfOrNull { it.id }
}
