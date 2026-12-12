package com.nsa.notes.data

import com.nsa.notes.auth.AuthRepository
import com.nsa.notes.crypto.Vault
import com.nsa.notes.auth.RealtimeDbRest
import com.nsa.notes.auth.asObjectOrEmpty
import com.nsa.notes.auth.appJson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Auto Sync: keeps `NotesApp/v2/<uid>` in the Realtime Database and the local database in step.
 * Notes are matched by `createdAt`, folders by name; the newer `updatedAt` wins; permanently deleted notes
 * are carried as tombstones so they do not come back from another device. Pictures stay on the device
 * that added them (the note shows a placeholder elsewhere); drawings and text sync fully.
 */
class SyncRepository(
    private val db: NotesDatabase, private val repo: NotesRepository, private val prefs: Prefs,
    private val auth: AuthRepository, private val cloud: RealtimeDbRest,
) {
    private val mutex = Mutex()

    private fun folderKey(name: String) = "f" + name.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "x" }

    /**
     * Returns true when anything changed on either side. Throws on network/permission failure.
     * Everything private (title, body, folder, flags, colour, folder names) is sealed with the account's cloud key; only the
     * note's `createdAt`/`updatedAt` stay readable so devices can order changes. Older plain-text documents are still read,
     * and are replaced by encrypted ones on the next push.
     */
    suspend fun sync(): Boolean = mutex.withLock {
        val (uid, token) = auth.freshIdToken() ?: return false
        val cc = Vault.cloud(uid)
        val path = "NotesApp/v2/$uid"
        val remote = cloud.get(path, token).asObjectOrEmpty()
        val remoteNotes = remote["notes"].asObjectOrEmpty()
        val remoteFolders = remote["folders"].asObjectOrEmpty()
        val remoteTombs = remote["tombstones"].asObjectOrEmpty().keys.mapNotNull { it.removePrefix("t").toLongOrNull() }.toSet()
        val localTombs = prefs.tombstones()
        var changed = false
        val noteDao = db.noteDao(); val folderDao = db.folderDao()

        /** The private fields of a cloud document, whether it is sealed (new) or plain (legacy); null if it can't be read. */
        fun readDoc(o: JsonObject, ctx: String): JsonObject? {
            val e = o["e"]?.jsonPrimitive?.contentOrNull ?: return o
            return cc.open(e, ctx)?.let { runCatching { appJson.parseToJsonElement(it).jsonObject }.getOrNull() }
        }

        // folders: add the ones we don't have (matched by name, compared case-insensitively)
        var localFolders = folderDao.all().map { it.opened() }
        val remoteFolderDocs = remoteFolders.mapNotNull { (key, v) -> readDoc(v.jsonObject, "folder:$key")?.let { key to it } }
        remoteFolderDocs.forEach { (_, o) ->
            val name = o.str("name")
            if (name.isNotBlank() && localFolders.none { it.name.equals(name, ignoreCase = true) }) {
                folderDao.insert(FolderEntity(name = name, style = o.str("style").ifEmpty { "personal" }, createdAt = o.lng("createdAt").takeIf { it > 0 } ?: nowMillis()).sealed())
                changed = true
            }
        }
        localFolders = folderDao.all().map { it.opened() }
        fun folderIdFor(ref: String): Long? = localFolders.firstOrNull { cc.tag(it.name) == ref || folderKey(it.name) == ref }?.id

        // notes deleted for good elsewhere
        noteDao.all().filter { it.createdAt in remoteTombs }.forEach { noteDao.deleteForever(it.id); changed = true }

        // notes from the cloud
        remoteNotes.forEach { (key, v) ->
            val o = v.jsonObject
            val created = o.lng("createdAt")
            if (created == 0L || created in localTombs) return@forEach
            val doc = readDoc(o, "note:$key") ?: return@forEach   // can't be read (other key) -> leave it alone
            val local = noteDao.byCreatedAt(created)
            val updated = o.lng("updatedAt")
            val incoming = NoteEntity(
                id = local?.id ?: 0, title = doc.str("title"), body = doc.str("body"), folderId = folderIdFor(doc.str("folder")),
                pinned = doc.bool("pinned"), locked = doc.bool("locked"), createdAt = created, updatedAt = updated,
                deletedAt = doc.lng("deletedAt").takeIf { it > 0 }, sharedAt = local?.sharedAt, legacyKey = local?.legacyKey,
                color = doc.str("color").ifEmpty { null },
            ).sealed()
            if (local == null) { noteDao.insert(incoming); changed = true }
            else if (updated > local.updatedAt) { noteDao.update(incoming); changed = true }
        }

        // push our state when it differs: unchanged documents keep their existing ciphertext, so an idle sync writes nothing
        val notes = noteDao.all().map { it.opened() }
        val tombs = localTombs + remoteTombs
        var dirty = false
        val notesJson = buildJsonObject {
            notes.forEach { n ->
                val key = "n${n.createdAt}"
                val payload = buildJsonObject {
                    put("title", n.title); put("body", n.body)
                    put("folder", localFolders.firstOrNull { it.id == n.folderId }?.let { cc.tag(it.name) } ?: "")
                    put("pinned", n.pinned); put("locked", n.locked); put("deletedAt", n.deletedAt ?: 0L); put("color", n.color ?: "")
                }
                val existing = remoteNotes[key]?.jsonObject
                val same = existing != null && existing["e"] != null && existing.lng("updatedAt") == n.updatedAt && readDoc(existing, "note:$key") == payload
                if (same) put(key, existing!!) else {
                    dirty = true
                    put(key, buildJsonObject {
                        put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
                        put("e", cc.seal(appJson.encodeToString(JsonElement.serializer(), payload), "note:$key"))
                    })
                }
            }
        }
        val foldersJson = buildJsonObject {
            localFolders.forEach { f ->
                val key = "f" + cc.tag(f.name)
                val payload = buildJsonObject { put("name", f.name); put("style", f.style); put("createdAt", f.createdAt) }
                val existing = remoteFolders[key]?.jsonObject
                if (existing != null && existing["e"] != null && readDoc(existing, "folder:$key") == payload) put(key, existing)
                else { dirty = true; put(key, buildJsonObject { put("e", cc.seal(appJson.encodeToString(JsonElement.serializer(), payload), "folder:$key")) }) }
            }
        }
        val tombJson = buildJsonObject { tombs.forEach { put("t$it", true) } }
        if (remote["notes"].asObjectOrEmpty().keys != notesJson.keys || remoteFolders.keys != foldersJson.keys || remote["tombstones"].asObjectOrEmpty() != tombJson) dirty = true
        if (dirty) {
            val merged = buildJsonObject { put("notes", notesJson); put("folders", foldersJson); put("tombstones", tombJson); put("enc", 1) }
            cloud.put(path, appJson.encodeToString(JsonElement.serializer(), merged), token); changed = true
        }
        changed
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.lng(k: String) = this[k]?.jsonPrimitive?.longOrNull ?: 0L
    private fun JsonObject.bool(k: String) = this[k]?.jsonPrimitive?.booleanOrNull ?: false
}
