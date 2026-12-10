package com.nsa.notes.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY pinned DESC, updatedAt DESC")
    fun observeActive(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: Long): NoteEntity?

    @Insert suspend fun insert(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnoringDuplicates(notes: List<NoteEntity>): List<Long>

    @Update suspend fun update(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id") suspend fun deleteForever(id: Long)
    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL") suspend fun emptyTrash()
    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff") suspend fun purgeBefore(cutoff: Long)
    @Query("DELETE FROM notes") suspend fun deleteAll()
    @Query("UPDATE notes SET folderId = NULL WHERE folderId = :folderId")
    suspend fun detachFolder(folderId: Long)
    @Query("SELECT COUNT(*) FROM notes") suspend fun count(): Int
    @Query("SELECT * FROM notes") suspend fun all(): List<NoteEntity>
    @Query("SELECT * FROM notes WHERE createdAt = :createdAt LIMIT 1") suspend fun byCreatedAt(createdAt: Long): NoteEntity?
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY id ASC") fun observeAll(): Flow<List<FolderEntity>>
    @Query("SELECT COUNT(*) FROM folders") suspend fun count(): Int
    @Query("SELECT * FROM folders ORDER BY id ASC") suspend fun all(): List<FolderEntity>
    @Insert suspend fun insert(folder: FolderEntity): Long
    @Insert suspend fun insertAll(folders: List<FolderEntity>)
    @Update suspend fun update(folder: FolderEntity)
    @Query("DELETE FROM folders WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM folders") suspend fun deleteAll()
}
