package com.nsa.notes.data

import kotlinx.coroutines.flow.Flow
import androidx.room.useWriterConnection
import com.nsa.notes.crypto.Vault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

const val TRASH_DAYS = 30

class NotesRepository(private val db: NotesDatabase, private val onRemoved: suspend (List<Long>) -> Unit = {}) {
    internal val database get() = db
    private val notes get() = db.noteDao()
    private val folders get() = db.folderDao()

    val activeNotes: Flow<List<NoteEntity>> get() = notes.observeActive().map { l -> l.map { it.opened() } }
    val deletedNotes: Flow<List<NoteEntity>> get() = notes.observeDeleted().map { l -> l.map { it.opened() } }
    val allFolders: Flow<List<FolderEntity>> get() = folders.observeAll().map { l -> l.map { it.opened() } }

    suspend fun ensureDefaultFolders() {
        if (folders.count() == 0) {
            val t = nowMillis()
            folders.insertAll(DefaultFolders.mapIndexed { i, (name, style) -> FolderEntity(name = name, style = style, createdAt = t + i).sealed() })
        }
    }

    suspend fun get(id: Long): NoteEntity? = notes.get(id)?.opened()

    /** Inserts or updates; returns the note id. */
    suspend fun save(note: NoteEntity): Long = note.sealed().let { n ->
        if (n.id == 0L) notes.insert(n) else { notes.update(n); n.id }
    }

    suspend fun moveToTrash(id: Long) = notes.get(id)?.let { notes.update(it.copy(deletedAt = nowMillis(), pinned = false)) }
    suspend fun restore(id: Long) = notes.get(id)?.let { notes.update(it.copy(deletedAt = null, updatedAt = nowMillis())) }
    suspend fun deleteForever(id: Long) { notes.get(id)?.let { onRemoved(listOf(it.createdAt)) }; notes.deleteForever(id) }
    suspend fun emptyTrash() { onRemoved(notes.all().filter { it.deletedAt != null }.map { it.createdAt }); notes.emptyTrash() }
    /** Recently deleted notes are removed for good once they are [TRASH_DAYS] days old; returns how many went. */
    suspend fun purgeExpiredTrash(): Int {
        val cutoff = nowMillis() - TRASH_DAYS * 86_400_000L
        val old = notes.all().filter { (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
        if (old.isEmpty()) return 0
        onRemoved(old.map { it.createdAt }); notes.purgeBefore(cutoff)
        old.forEach { n -> NoteBody.parse(Vault.open(n.body, "body")).filterIsInstance<Block.Image>().forEach { deleteStoredImage(it.name) } }
        return old.size
    }
    suspend fun setPinned(id: Long, pinned: Boolean) = notes.get(id)?.let { notes.update(it.copy(pinned = pinned)) }
    suspend fun markShared(id: Long) = notes.get(id)?.let { notes.update(it.copy(sharedAt = nowMillis())) }

    suspend fun duplicate(id: Long): Long? = notes.get(id)?.opened()?.let {
        val t = nowMillis()
        notes.insert(it.copy(id = 0, title = it.title.ifBlank { "Untitled" } + " copy", createdAt = t, updatedAt = t, pinned = false, sharedAt = null, legacyKey = null).sealed())
    }

    suspend fun addFolder(name: String, style: String): Long =
        folders.insert(FolderEntity(name = name.trim(), style = style, createdAt = nowMillis()).sealed())

    suspend fun renameFolder(folder: FolderEntity, name: String) = folders.update(folder.copy(name = name.trim()).sealed())

    suspend fun deleteFolder(id: Long) { notes.detachFolder(id); folders.delete(id) }

    /** "Clear Data": removes every note and folder, then restores the default folders. */
    suspend fun clearAll() { onRemoved(notes.all().map { it.createdAt }); notes.deleteAll(); folders.deleteAll(); ensureDefaultFolders() }

    suspend fun firstFolderId(): Long? = folders.observeAll().first().firstOrNull()?.id

    /** One-time, idempotent upgrade: encrypts any plain-text rows and picture files left from before encryption existed. */
    suspend fun encryptExisting() {
        val plain = notes.all().filter { it.needsSealing() }; val plainFolders = folders.all().filter { it.needsSealing() }
        plain.forEach { notes.update(it.sealed()) }
        plainFolders.forEach { folders.update(it.sealed()) }
        // The old plain-text pages are still inside the database file / WAL until it is rewritten, so compact it once.
        if (plain.isNotEmpty() || plainFolders.isNotEmpty()) runCatching {
            db.useWriterConnection { c -> for (q in listOf("PRAGMA wal_checkpoint(TRUNCATE)", "VACUUM", "PRAGMA wal_checkpoint(TRUNCATE)")) c.usePrepared(q) { it.step() } }
        }
        notes.all().flatMap { NoteBody.parse(Vault.open(it.body, "body")).filterIsInstance<Block.Image>().map { b -> b.name } }.toSet().forEach { sealStoredImage(it) }
    }
}
