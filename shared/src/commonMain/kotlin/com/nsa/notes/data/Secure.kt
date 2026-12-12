package com.nsa.notes.data

import com.nsa.notes.crypto.Vault

/** Text fields at rest: title, body, colour, folder name/style. Ids, flags and timestamps stay clear so the database can sort and filter. */
fun NoteEntity.sealed() = copy(title = Vault.seal(title, "title"), body = Vault.seal(body, "body"), color = color?.let { Vault.seal(it, "color") })
fun NoteEntity.opened() = copy(title = Vault.open(title, "title"), body = Vault.open(body, "body"), color = color?.let { Vault.open(it, "color") })
fun FolderEntity.sealed() = copy(name = Vault.seal(name, "fname"), style = Vault.seal(style, "fstyle"))
fun FolderEntity.opened() = copy(name = Vault.open(name, "fname"), style = Vault.open(style, "fstyle"))

/** True when something on this row (or its pictures) is still plain text. */
internal fun NoteEntity.needsSealing() = (title.isNotEmpty() && !Vault.isSealed(title)) || (body.isNotEmpty() && !Vault.isSealed(body)) || (color != null && !Vault.isSealed(color))
internal fun FolderEntity.needsSealing() = !Vault.isSealed(name) || !Vault.isSealed(style)
