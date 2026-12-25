package com.nsa.notes.data

import com.nsa.notes.auth.AuthRepository
import com.nsa.notes.auth.RealtimeDbRest
import com.nsa.notes.auth.asObjectOrEmpty
import com.nsa.notes.auth.appJson
import com.nsa.notes.CrashReporter
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.flow.MutableStateFlow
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
 * are carried as tombstones so they do not come back from another device. Pictures are uploaded as base64 to
 * `NotesApp/images/<uid>` and downloaded on devices that lack them; drawings and text sync fully.
 */
@OptIn(ExperimentalEncodingApi::class)
class SyncRepository(
    private val db: NotesDatabase, private val repo: NotesRepository, private val prefs: Prefs,
    private val auth: AuthRepository, private val cloud: RealtimeDbRest,
) {
    private val mutex = Mutex()

    /** Runs [block] with no sync under way and none starting, so a sync can't bring back what is being deleted. */
    suspend fun <T> paused(block: suspend () -> T): T = mutex.withLock { block() }

    private fun folderKey(name: String) = "f" + name.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "x" }

    /** Returns true when anything changed on either side. Throws on network/permission failure. */
    suspend fun sync(): Boolean = mutex.withLock {
        val (uid, token) = auth.freshIdToken() ?: return false
        val path = "NotesApp/v2/$uid"
        val remote = cloud.get(path, token).asObjectOrEmpty()
        val remoteNotes = remote["notes"].asObjectOrEmpty()
        val remoteFolders = remote["folders"].asObjectOrEmpty()
        val remoteTombs = remote["tombstones"].asObjectOrEmpty().keys.mapNotNull { it.removePrefix("t").toLongOrNull() }.toSet()
        val localTombs = prefs.tombstones()
        var changed = false
        val noteDao = db.noteDao(); val folderDao = db.folderDao()

        // folders: add the ones we don't have, and take the look (colour and icon) of the ones we both have
        var localFolders = folderDao.all()
        remoteFolders.forEach { (key, v) ->
            val o = v.jsonObject
            val mine = localFolders.filter { folderKey(it.name) == key }
            if (mine.isEmpty()) {
                folderDao.insert(FolderEntity(name = o.str("name"), style = o.str("style").ifEmpty { "personal" }, createdAt = o.lng("createdAt").takeIf { it > 0 } ?: nowMillis()))
                changed = true
            } else mine.singleOrNull()?.withLook(o.str("style"), o.lng("createdAt"))?.let { folderDao.update(it); changed = true }
        }
        localFolders = folderDao.all()

        // notes deleted for good elsewhere
        noteDao.all().filter { it.createdAt in remoteTombs }.forEach { noteDao.deleteForever(it.id); changed = true }

        // notes from the cloud
        remoteNotes.forEach { (_, v) ->
            val o = v.jsonObject
            val created = o.lng("createdAt")
            if (created == 0L || created in localTombs) return@forEach
            val local = noteDao.byCreatedAt(created)
            val updated = o.lng("updatedAt")
            val folderId = localFolders.firstOrNull { folderKey(it.name) == o.str("folder") }?.id
            val incoming = NoteEntity(
                id = local?.id ?: 0, title = o.str("title"), body = o.str("body"), folderId = folderId,
                pinned = o.bool("pinned"), locked = o.bool("locked"), createdAt = created, updatedAt = updated,
                deletedAt = o.lng("deletedAt").takeIf { it > 0 }, sharedAt = local?.sharedAt, legacyKey = local?.legacyKey,
                color = o.str("color").ifEmpty { null },
            )
            if (local == null) { noteDao.insert(incoming); changed = true }
            else if (updated > local.updatedAt) { noteDao.update(incoming); changed = true }
        }

        // push our state when it differs
        val notes = noteDao.all()
        val tombs = localTombs + remoteTombs
        val notesJson = buildJsonObject {
            notes.forEach { n ->
                put("n${n.createdAt}", buildJsonObject {
                    put("title", n.title); put("body", n.body)
                    put("folder", localFolders.firstOrNull { it.id == n.folderId }?.let { folderKey(it.name) } ?: "")
                    put("pinned", n.pinned); put("locked", n.locked); put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
                    put("deletedAt", n.deletedAt ?: 0L); put("color", n.color ?: "")
                })
            }
        }
        val foldersJson = buildJsonObject {
            localFolders.forEach { f -> put(folderKey(f.name), buildJsonObject { put("name", f.name); put("style", f.style); put("createdAt", f.createdAt) }) }
        }
        val tombJson = buildJsonObject { tombs.forEach { put("t$it", true) } }
        val merged = buildJsonObject { put("notes", notesJson); put("folders", foldersJson); put("tombstones", tombJson) }
        val remoteSame = remote["notes"] == notesJson && remote["folders"] == foldersJson && remote["tombstones"].asObjectOrEmpty() == tombJson
        if (!remoteSame) { cloud.put(path, appJson.encodeToString(JsonElement.serializer(), merged), token); changed = true }
        if (syncImages(uid, token, notes)) changed = true
        changed
    }

    /** Pictures live apart from the notes (`NotesApp/images/<uid>/<name>`, base64) so the notes sync stays small. */
    private suspend fun syncImages(uid: String, token: String, notes: List<NoteEntity>): Boolean {
        val wanted = notes
            .flatMap { n -> NoteBody.parse(n.body).filterIsInstance<Block.Image>().map { it.name } }.toSet()
        if (wanted.isEmpty()) return false
        val base = "NotesApp/images/$uid"
        val remoteKeys = cloud.keys(base, token)
        var downloaded = false
        for (name in wanted) {
            val key = imageKey(name)
            val local = readStoredImageBytes(name)
            if (local != null && key !in remoteKeys) {
                runCatching { cloud.put("$base/$key", appJson.encodeToString(JsonElement.serializer(), JsonPrimitive(Base64.encode(local))), token) }
                    .onFailure { CrashReporter.record("image upload", it) }
            } else if (local == null && key in remoteKeys) {
                runCatching {
                    val b64 = cloud.get("$base/$key", token)?.jsonPrimitive?.contentOrNull
                    if (b64 != null) { writeStoredImageBytes(name, Base64.decode(b64)); downloaded = true }
                }.onFailure { CrashReporter.record("image download", it) }
            }
        }
        if (downloaded) ImageRevision.bump()
        return downloaded
    }

    private fun imageKey(name: String) = name.replace('.', '_')

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.lng(k: String) = this[k]?.jsonPrimitive?.longOrNull ?: 0L
    private fun JsonObject.bool(k: String) = this[k]?.jsonPrimitive?.booleanOrNull ?: false
}

/**
 * This folder with the look of its namesake in the cloud, or null when its own look stays. Every device starts with the
 * [DefaultFolders], so a look someone chose beats a default one; between two chosen ones, the folder made last wins.
 * All devices settle on the same answer, so they never keep overwriting each other.
 */
internal fun FolderEntity.withLook(style: String, createdAt: Long): FolderEntity? {
    if (style.isEmpty() || createdAt <= 0 || (style == this.style && createdAt == this.createdAt)) return null
    fun chosen(s: String) = DefaultFolders.none { it.first.equals(name, ignoreCase = true) && it.second == s }
    val theirs = chosen(style); val ours = chosen(this.style)
    val takeTheirs = if (theirs != ours) theirs else compareValuesBy(createdAt to style, this.createdAt to this.style, { it.first }, { it.second }) > 0
    return if (takeTheirs) copy(style = style, createdAt = createdAt) else null
}

/** Bumped when a synced picture lands on disk so screens showing a placeholder reload it. */
object ImageRevision {
    val value = MutableStateFlow(0)
    fun bump() { value.value++ }
}
