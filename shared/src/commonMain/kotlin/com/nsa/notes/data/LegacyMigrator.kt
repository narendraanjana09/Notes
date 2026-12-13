package com.nsa.notes.data

import com.nsa.notes.auth.FirebaseConfig
import com.nsa.notes.auth.RealtimeDbRest
import com.nsa.notes.auth.asObjectOrEmpty
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface MigrationResult {
    data object NothingToMigrate : MigrationResult
    data class Migrated(val notes: Int) : MigrationResult
    data class Failed(val reason: String) : MigrationResult
}

/**
 * Moves everything the old (v1) app stored into the new database.
 *
 * Safety rules, in order: (1) import, (2) verify every old note is present in the new database,
 * (3) only then remember that migration happened and (4) delete the old copy. If any step fails the
 * old data is left untouched so the next launch can retry; imports are idempotent via `legacyKey`.
 */
class LegacyMigrator(
    private val db: NotesDatabase,
    private val repo: NotesRepository,
    private val prefs: Prefs,
    private val local: LegacyLocalSource,
    private val cloud: RealtimeDbRest,
) {
    /** Step 1 of 2: v1's on-device Room database and SharedPreferences. */
    suspend fun migrateLocal(onFound: () -> Unit = {}): MigrationResult {
        if (prefs.current().legacyLocalMigrated) return MigrationResult.NothingToMigrate
        repo.ensureDefaultFolders()
        if (!local.hasLegacyData()) {
            prefs.setLegacyLocalMigrated(true)
            return MigrationResult.NothingToMigrate
        }
        onFound()
        return try {
            val old = local.readNotes()
            val folderId = repo.firstFolderId()
            val entities = old.map { it.toEntity(folderId) }
            db.noteDao().insertAllIgnoringDuplicates(entities)
            if (!verify(entities)) return MigrationResult.Failed("Imported notes could not be verified; old data kept.")
            prefs.setLegacyLocalMigrated(true)   // the "data migrated" key
            local.deleteAll()                    // old database + old SharedPreferences
            MigrationResult.Migrated(old.size)
        } catch (t: Throwable) {
            MigrationResult.Failed(t.message ?: "Migration failed; old data kept.")
        }
    }

    /**
     * Step 2 of 2: v1's Firebase Realtime Database copy, available once the user signs in.
     * Imports `NotesApp/data/<uid>`, verifies, then deletes `NotesApp/data/<uid>` and `NotesApp/users/<uid>`.
     */
    suspend fun migrateCloud(uid: String, idToken: String, onFound: () -> Unit = {}): MigrationResult {
        if (prefs.current().legacyCloudMigrated) return MigrationResult.NothingToMigrate
        return try {
            repo.ensureDefaultFolders()
            val root = FirebaseConfig.LEGACY_ROOT
            val remote = cloud.get("$root/data/$uid", idToken).asObjectOrEmpty()
            val folderId = repo.firstFolderId()
            val entities = remote.values.mapNotNull { (it as? JsonObject)?.toLegacyNote() }.map { it.toEntity(folderId) }
            if (entities.isNotEmpty()) {
                onFound()
                db.noteDao().insertAllIgnoringDuplicates(entities)
                if (!verify(entities)) return MigrationResult.Failed("Cloud notes could not be verified; cloud data kept.")
            }
            prefs.setLegacyCloudMigrated(true)
            cloud.delete("$root/data/$uid", idToken)
            cloud.delete("$root/users/$uid", idToken)
            if (entities.isEmpty()) MigrationResult.NothingToMigrate else MigrationResult.Migrated(entities.size)
        } catch (t: Throwable) {
            MigrationResult.Failed(t.message ?: "Cloud migration failed; cloud data kept.")
        }
    }

    private suspend fun verify(expected: List<NoteEntity>): Boolean {
        val have = (repo.activeNotes.first() + repo.deletedNotes.first()).mapNotNull { it.legacyKey }.toSet()
        return expected.all { it.legacyKey in have }
    }

    private fun LegacyNote.toEntity(folderId: Long?): NoteEntity {
        val ts = timeStamp?.toLongOrNull() ?: nowMillis()
        return NoteEntity(
            title = title, body = description, folderId = folderId,
            createdAt = ts, updatedAt = ts,
            legacyKey = timeStamp ?: "legacy-id-$id",
        )
    }

    private fun JsonObject.toLegacyNote(): LegacyNote? {
        val ts = this["timeStamp"]?.jsonPrimitive?.contentOrNull ?: return null
        return LegacyNote(
            id = this["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            title = this["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            description = this["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            timeStamp = ts,
        )
    }
}
