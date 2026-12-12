package com.nsa.notes.data

import com.nsa.notes.crypto.BackupCrypto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class BackupFolder(val name: String, val style: String, val createdAt: Long)
@Serializable data class BackupNote(
    val title: String, val body: String, val folder: String? = null, val pinned: Boolean = false, val locked: Boolean = false,
    val createdAt: Long, val updatedAt: Long, val deletedAt: Long? = null, val sharedAt: Long? = null, val color: String? = null,
)
@Serializable data class BackupSettings(
    val theme: String? = null, val viewMode: String? = null, val sortMode: String? = null, val showPreviews: Boolean? = null, val notifications: Boolean? = null,
)
@Serializable data class BackupFile(
    val app: String = "notes", val version: Int = 1, val exportedAt: Long = 0,
    val folders: List<BackupFolder> = emptyList(), val notes: List<BackupNote> = emptyList(), val settings: BackupSettings? = null,
)

/** The backup is password protected and no password was given. */
class BackupPasswordRequired : Exception("This backup is password protected")
/** Wrong password, or the file is damaged. */
class BackupWrongPassword : Exception("Wrong password, or the backup is damaged")

data class ImportSummary(val notes: Int, val folders: Int, val images: Int, val skipped: Int)

/**
 * Exports notes (text, formatting, drawings, pictures, folders, settings) and restores them.
 * A restorable backup is always encrypted with a password the user chooses (it must be readable on a new phone, so it can't use a
 * device key). [exportReadable] is the opposite: a plain, human-readable copy that can't be imported back.
 */
class BackupService(private val db: NotesDatabase, private val prefs: Prefs) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private fun imagesIn(body: String) = NoteBody.parse(body).filterIsInstance<Block.Image>().map { it.name }

    /** [ids] limits the export to those notes; null exports everything, including Recently deleted. */
    suspend fun export(password: String, ids: Set<Long>? = null): ByteArray {
        require(password.isNotEmpty()) { "A password is required for a restorable backup" }
        val folders = db.folderDao().all().map { it.opened() }; val byId = folders.associateBy { it.id }
        val notes = db.noteDao().all().map { it.opened() }.filter { ids == null || it.id in ids }
        val used = notes.mapNotNull { it.folderId }.toSet()
        val s = prefs.current()
        val file = BackupFile(
            exportedAt = nowMillis(),
            folders = folders.filter { ids == null || it.id in used }.map { BackupFolder(it.name, it.style, it.createdAt) },
            notes = notes.map { BackupNote(it.title, it.body, it.folderId?.let(byId::get)?.name, it.pinned, it.locked, it.createdAt, it.updatedAt, it.deletedAt, it.sharedAt, it.color) },
            settings = if (ids == null) BackupSettings(s.themeMode.name, s.viewMode.name, s.sortMode.name, s.showPreviews, s.notifications) else null,
        )
        val entries = ArrayList<Pair<String, ByteArray>>()
        entries += "notes.json" to json.encodeToString(BackupFile.serializer(), file).encodeToByteArray()
        notes.forEachIndexed { i, n ->
            val safe = n.title.ifBlank { "Untitled" }.map { if (it.isLetterOrDigit() || it == ' ') it else '_' }.joinToString("").trim().take(40)
            val text = (n.title.ifBlank { "Untitled" } + "\n\n" + NoteBody.plain(n.body))
            entries += "text/${i + 1}-$safe.txt" to text.encodeToByteArray()
        }
        notes.flatMap { imagesIn(it.body) }.toSet().forEach { name -> readStoredImageBytes(name)?.let { entries += "images/$name" to it } }
        return BackupCrypto.encrypt(Zip.write(entries), password)
    }

    /** A human-readable copy of everything (not restorable: it has no `notes.json`), e.g. for a data-access request. */
    suspend fun exportReadable(): ByteArray {
        val folders = db.folderDao().all().map { it.opened() }.associateBy { it.id }
        val notes = db.noteDao().all().map { it.opened() }
        val s = prefs.current()
        val sb = StringBuilder()
        fun q(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        sb.append("{\n  \"type\": \"personal-data-export\",\n  \"exportedAt\": ${nowMillis()},\n")
        sb.append("  \"account\": { \"name\": ${q(s.userName)}, \"email\": ${q(s.userEmail)}, \"signedIn\": ${s.signedIn} },\n")
        sb.append("  \"settings\": { \"theme\": ${q(s.themeMode.name)}, \"view\": ${q(s.viewMode.name)}, \"sort\": ${q(s.sortMode.name)}, \"autoSync\": ${s.autoSync} },\n")
        sb.append("  \"folders\": [${folders.values.joinToString(", ") { q(it.name) }}],\n  \"notes\": [\n")
        sb.append(notes.joinToString(",\n") { n ->
            "    { \"title\": ${q(n.title)}, \"text\": ${q(NoteBody.plain(n.body))}, \"folder\": ${q(n.folderId?.let(folders::get)?.name.orEmpty())}, \"pinned\": ${n.pinned}, \"locked\": ${n.locked}, \"created\": ${n.createdAt}, \"updated\": ${n.updatedAt}, \"deleted\": ${n.deletedAt ?: "null"} }"
        })
        sb.append("\n  ]\n}\n")
        val entries = ArrayList<Pair<String, ByteArray>>()
        entries += "README.txt" to "This is a read-only copy of your data from Notes. It cannot be imported back; use Export backup for that.\n".encodeToByteArray()
        entries += "data.json" to sb.toString().encodeToByteArray()
        notes.forEachIndexed { i, n ->
            val safe = n.title.ifBlank { "Untitled" }.map { if (it.isLetterOrDigit() || it == ' ') it else '_' }.joinToString("").trim().take(40)
            entries += "notes/${i + 1}-$safe.txt" to (n.title.ifBlank { "Untitled" } + "\n\n" + NoteBody.plain(n.body)).encodeToByteArray()
        }
        notes.flatMap { imagesIn(it.body) }.toSet().forEach { name -> readStoredImageBytes(name)?.let { entries += "images/$name" to it } }
        return Zip.write(entries)
    }

    suspend fun import(bytes: ByteArray, password: String? = null): ImportSummary {
        val plain = if (BackupCrypto.isEncrypted(bytes)) {
            if (password.isNullOrEmpty()) throw BackupPasswordRequired()
            BackupCrypto.decrypt(bytes, password) ?: throw BackupWrongPassword()
        } else bytes
        val entries = Zip.read(plain)
        val file = json.decodeFromString(BackupFile.serializer(), (entries["notes.json"] ?: error("This isn't a Notes backup (notes.json missing)")).decodeToString())
        require(file.app == "notes") { "This isn't a Notes backup" }
        val folderDao = db.folderDao(); val noteDao = db.noteDao()
        var addedFolders = 0
        val folderIds = HashMap<String, Long>()
        folderDao.all().map { it.opened() }.forEach { folderIds[it.name.lowercase()] = it.id }
        val wanted = (file.folders.map { it.name to it.style } + file.notes.mapNotNull { n -> n.folder?.let { it to "personal" } }).distinctBy { it.first.lowercase() }
        for ((name, style) in wanted) if (name.lowercase() !in folderIds) {
            val st = file.folders.firstOrNull { it.name == name }
            folderIds[name.lowercase()] = folderDao.insert(FolderEntity(name = name, style = style, createdAt = st?.createdAt ?: nowMillis()).sealed()); addedFolders++
        }
        var added = 0; var skipped = 0; var images = 0
        for (n in file.notes) {
            val fid = n.folder?.lowercase()?.let(folderIds::get)
            val existing = noteDao.byCreatedAt(n.createdAt)
            val entity = NoteEntity(title = n.title, body = n.body, folderId = fid, pinned = n.pinned, locked = n.locked, createdAt = n.createdAt, updatedAt = n.updatedAt, deletedAt = n.deletedAt, sharedAt = n.sharedAt, color = n.color)
            if (existing == null) { noteDao.insert(entity.sealed()); added++ }
            else if (existing.updatedAt < n.updatedAt) { noteDao.update(entity.copy(id = existing.id, legacyKey = existing.legacyKey).sealed()); added++ }
            else skipped++
            imagesIn(n.body).forEach { name -> entries["images/$name"]?.let { writeStoredImageBytes(name, it); images++ } }
        }
        file.settings?.let { st ->
            st.theme?.let { runCatching { prefs.setTheme(ThemeMode.valueOf(it)) } }
            st.viewMode?.let { runCatching { prefs.setViewMode(ViewMode.valueOf(it)) } }
            st.sortMode?.let { runCatching { prefs.setSortMode(SortMode.valueOf(it)) } }
            st.showPreviews?.let { prefs.setShowPreviews(it) }
            st.notifications?.let { prefs.setNotifications(it) }
        }
        return ImportSummary(added, addedFolders, images, skipped)
    }
}
