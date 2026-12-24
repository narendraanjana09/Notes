package com.nsa.notes.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

const val TRASH_DAYS = 30

class NotesRepository(private val db: NotesDatabase, private val onRemoved: suspend (List<Long>) -> Unit = {}) {
    internal val database get() = db
    private val notes get() = db.noteDao()
    private val folders get() = db.folderDao()

    val activeNotes: Flow<List<NoteEntity>> get() = notes.observeActive()
    val deletedNotes: Flow<List<NoteEntity>> get() = notes.observeDeleted()
    val allFolders: Flow<List<FolderEntity>> get() = folders.observeAll()

    suspend fun ensureDefaultFolders() {
        if (folders.count() == 0) {
            val t = nowMillis()
            folders.insertAll(DefaultFolders.mapIndexed { i, (name, style) -> FolderEntity(name = name, style = style, createdAt = t + i) })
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
        notes.insert(it.copy(id = 0, title = it.title.ifBlank { "Untitled" } + " copy", createdAt = t, updatedAt = t, pinned = false, sharedAt = null, legacyKey = null))
    }

    suspend fun addFolder(name: String, style: String): Long =
        folders.insert(FolderEntity(name = name.trim(), style = style, createdAt = nowMillis()))

    suspend fun renameFolder(folder: FolderEntity, name: String) = folders.update(folder.copy(name = name.trim()))

    suspend fun deleteFolder(id: Long) { notes.detachFolder(id); folders.delete(id) }

    /** "Clear Data": removes every note and folder, then restores the default folders. */
    suspend fun clearAll() { onRemoved(notes.all().map { it.createdAt }); notes.deleteAll(); folders.deleteAll(); ensureDefaultFolders() }

    suspend fun firstFolderId(): Long? = folders.observeAll().first().firstOrNull()?.id
}
