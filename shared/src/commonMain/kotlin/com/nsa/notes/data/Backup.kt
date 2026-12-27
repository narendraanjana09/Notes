package com.nsa.notes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class BackupFolder(val name: String, val style: String, val createdAt: Long)
@Serializable data class BackupNote(
    val title: String, val body: String, val folder: String? = null, val pinned: Boolean = false, val locked: Boolean = false,
    val createdAt: Long, val updatedAt: Long, val deletedAt: Long? = null, val sharedAt: Long? = null, val color: String? = null,
)
@Serializable data class BackupSettings(
    val theme: String? = null, val viewMode: String? = null, val notifications: Boolean? = null,
    val morningReminder: Boolean? = null, val eveningReminder: Boolean? = null,
    /** Only "Phone": a note password is never written to a backup, which anyone holding the file could read. */
    val lock: String? = null,
)
/** Put back only when the same account is signed in. */
@Serializable data class BackupProfile(val account: String, val name: String = "", val photo: String = "", val autoSync: Boolean = false)
@Serializable data class BackupFile(
    val app: String = "notes", val version: Int = 1, val exportedAt: Long = 0,
    val folders: List<BackupFolder> = emptyList(), val notes: List<BackupNote> = emptyList(), val settings: BackupSettings? = null,
    /** When the folders, listed in their order, were last arranged; 0 if never. */
    val folderOrderAt: Long = 0, val profile: BackupProfile? = null,
)

data class ImportSummary(val notes: Int, val folders: Int, val images: Int, val skipped: Int)

/** Exports notes (text, formatting, drawings, pictures, folders, settings) to a zip and restores them from one. */
class BackupService(private val db: NotesDatabase, private val prefs: Prefs) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private fun imagesIn(body: String) = NoteBody.parse(body).filterIsInstance<Block.Image>().map { it.name }

    /** [ids] limits the export to those notes; null exports everything, including Recently deleted. */
    suspend fun export(ids: Set<Long>? = null): ByteArray = withContext(Dispatchers.Default) {
        val folders = db.folderDao().all(); val byId = folders.associateBy { it.id }
        val notes = db.noteDao().all().filter { ids == null || it.id in ids }
        val used = notes.mapNotNull { it.folderId }.toSet()
        val s = prefs.current()
        val file = BackupFile(
            exportedAt = nowMillis(),
            folders = folders.filter { ids == null || it.id in used }.map { BackupFolder(it.name, it.style, it.createdAt) },
            notes = notes.map { BackupNote(it.title, it.body, it.folderId?.let(byId::get)?.name, it.pinned, it.locked, it.createdAt, it.updatedAt, it.deletedAt, it.sharedAt, it.color) },
            settings = if (ids == null) BackupSettings(s.themeMode.name, s.viewMode.name, s.notifications, s.morningReminder, s.eveningReminder, s.lockMethod.name.takeIf { s.lockMethod == LockMethod.Phone }) else null,
            folderOrderAt = if (ids == null) prefs.folderOrderAt() else 0,
            profile = if (ids == null && s.signedIn) BackupProfile(s.userUid, s.userName, s.userPhoto, s.autoSync) else null,
        )
        val entries = ArrayList<Pair<String, ByteArray>>()
        entries += "notes.json" to json.encodeToString(BackupFile.serializer(), file).encodeToByteArray()
        notes.forEachIndexed { i, n ->
            val safe = n.title.ifBlank { "Untitled" }.map { if (it.isLetterOrDigit() || it == ' ') it else '_' }.joinToString("").trim().take(40)
            val text = (n.title.ifBlank { "Untitled" } + "\n\n" + NoteBody.plain(n.body))
            entries += "text/${i + 1}-$safe.txt" to text.encodeToByteArray()
        }
        (notes.flatMap { imagesIn(it.body) } + listOfNotNull(file.profile?.photo?.ifEmpty { null })).toSet().forEach { name -> readStoredImageBytes(name)?.let { entries += "images/$name" to it } }
        Zip.write(entries)
    }

    /** A human-readable copy of everything (not restorable: it has no `notes.json`), e.g. for a data-access request. */
    suspend fun exportReadable(): ByteArray = withContext(Dispatchers.Default) {
        val folders = db.folderDao().all().associateBy { it.id }
        val notes = db.noteDao().all()
        val s = prefs.current()
        val sb = StringBuilder()
        fun q(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        sb.append("{\n  \"type\": \"personal-data-export\",\n  \"exportedAt\": ${nowMillis()},\n")
        sb.append("  \"account\": { \"name\": ${q(s.userName)}, \"email\": ${q(s.userEmail)}, \"signedIn\": ${s.signedIn} },\n")
        sb.append("  \"settings\": { \"theme\": ${q(s.themeMode.name)}, \"view\": ${q(s.viewMode.name)}, \"autoSync\": ${s.autoSync} },\n")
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
        Zip.write(entries)
    }

    /** Adds everything in the backup to what is here. A note that is here too keeps the version edited last; settings are taken from the backup. */
    suspend fun import(bytes: ByteArray): ImportSummary = withContext(Dispatchers.Default) {
        val entries = Zip.read(bytes)
        val file = json.decodeFromString(BackupFile.serializer(), (entries["notes.json"] ?: error("This isn't a Notes backup (notes.json missing)")).decodeToString())
        require(file.app == "notes") { "This isn't a Notes backup" }
        val folderDao = db.folderDao(); val noteDao = db.noteDao()

        // ---- folders: their colour, icon and order too ----
        var addedFolders = 0
        val byName = folderDao.all().associateBy { it.name.lowercase() }.toMutableMap()
        val wanted = (file.folders + file.notes.mapNotNull { n -> n.folder?.let { BackupFolder(it, "personal", 0) } }).distinctBy { it.name.lowercase() }
        for (f in wanted) {
            val key = f.name.lowercase(); val style = FolderStyle.current(f.name, f.style); val here = byName[key]
            if (here == null) {
                // Made now: one deleted earlier would otherwise be deleted again by the next sync.
                val new = FolderEntity(name = f.name, style = style, createdAt = nowMillis(), position = folderDao.nextPosition())
                byName[key] = new.copy(id = folderDao.insert(new)); addedFolders++
            } else here.withLook(style, f.createdAt)?.let { folderDao.update(it); byName[key] = it }
        }
        val orderHere = prefs.folderOrderAt()
        if (file.settings != null && (orderHere == 0L || file.folderOrderAt > orderHere)) {
            val first = file.folders.mapNotNull { byName[it.name.lowercase()]?.id }
            folderDao.arrange((first + folderDao.all().map { it.id }).distinct())
            if (file.folderOrderAt > 0) prefs.setFolderOrderAt(file.folderOrderAt)
        }

        // ---- pictures first, so a note never shows up without them ----
        val names = file.notes.flatMap { imagesIn(it.body) }.toSet()
        var images = 0
        names.forEach { name -> entries["images/$name"]?.let { writeStoredImageBytes(name, it); images++ } }

        // ---- notes, all in one go ----
        val here = noteDao.all().associateBy { it.createdAt }
        val deleted = prefs.tombstones()
        val new = LinkedHashMap<Long, NoteEntity>(); val changed = ArrayList<NoteEntity>(); var skipped = 0
        for (n in file.notes) {
            // `createdAt` is what sync knows a note by. One that was deleted for good comes back a moment later, or the next sync would delete it again.
            var created = n.createdAt
            while (created in deleted) created++
            val note = NoteEntity(title = n.title, body = n.body, folderId = n.folder?.let { byName[it.lowercase()]?.id }, pinned = n.pinned, locked = n.locked, createdAt = created, updatedAt = n.updatedAt, deletedAt = n.deletedAt, sharedAt = n.sharedAt, color = n.color)
            val existing = here[created]
            when {
                existing == null -> if (created in new) skipped++ else new[created] = note
                existing.updatedAt < n.updatedAt -> changed += note.copy(id = existing.id, legacyKey = existing.legacyKey)
                else -> skipped++
            }
        }
        noteDao.restore(new.values.toList(), changed)

        file.settings?.let { restore(it) }
        file.profile?.let { p ->
            val s = prefs.current()
            // The name and photo belong to an account, so they only go back to that one.
            if (s.signedIn && s.userUid == p.account) {
                if (p.name.isNotBlank()) prefs.setUserName(p.name)
                val photo = entries["images/${p.photo}"]
                if (p.photo.isNotEmpty() && photo != null) {
                    writeStoredImageBytes(p.photo, photo); prefs.setUserPhoto(p.photo)
                    if (s.userPhoto.isNotEmpty() && s.userPhoto != p.photo) deleteStoredImage(s.userPhoto)
                }
                if (p.autoSync) prefs.setAutoSync(true)
            }
        }
        if (images > 0) ImageRevision.bump()
        ImportSummary(new.size + changed.size, addedFolders, images, skipped)
    }

    private suspend fun restore(st: BackupSettings) {
        st.theme?.let { runCatching { prefs.setTheme(ThemeMode.valueOf(it)) } }
        st.viewMode?.let { runCatching { prefs.setViewMode(ViewMode.valueOf(it)) } }
        if (st.morningReminder != null && st.eveningReminder != null) prefs.setReminders(st.morningReminder, st.eveningReminder)
        st.notifications?.let { prefs.setNotifications(it) }
        if (st.lock == LockMethod.Phone.name && prefs.current().lockMethod == LockMethod.None) prefs.usePhoneLock()
    }
}
