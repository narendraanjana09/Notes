package com.nsa.notes.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A note. [body] is a tiny line-based markup, see [NoteBody]. */
@Entity(
    tableName = "notes",
    indices = [Index("folderId"), Index(value = ["legacyKey"], unique = true)],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val body: String = "",
    val folderId: Long? = null,
    val pinned: Boolean = false,
    val locked: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    /** Non-null when the note is in "Recently deleted". */
    val deletedAt: Long? = null,
    /** Non-null once the user has shared the note (powers "Shared notes"). */
    val sharedAt: Long? = null,
    /** The old app's `timeStamp` column, used to make migration idempotent. */
    @ColumnInfo(name = "legacyKey") val legacyKey: String? = null,
    /** A [FolderStyle] key chosen for this note; `null` follows the folder's colour. */
    @ColumnInfo(defaultValue = "NULL") val color: String? = null,
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** One of [FolderStyle] keys. */
    val style: String,
    val createdAt: Long,
    /** Place on the Folders page. Folders with the same one are listed oldest first. */
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
)
