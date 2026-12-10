package com.nsa.notes

import com.nsa.notes.auth.AuthRepository
import com.nsa.notes.auth.FirebaseAuthRest
import com.nsa.notes.auth.RealtimeDbRest
import com.nsa.notes.auth.createHttpClient
import com.nsa.notes.data.LegacyLocalSource
import com.nsa.notes.data.LegacyMigrator
import com.nsa.notes.data.NotesDatabase
import com.nsa.notes.data.NotesRepository
import com.nsa.notes.data.Prefs
import com.nsa.notes.data.platformDataStore
import com.nsa.notes.data.platformDatabaseBuilder

/** Hand-wired dependency graph; created once per process. */
class AppContainer {
    val database: NotesDatabase = platformDatabaseBuilder().build()
    val prefs = Prefs(platformDataStore())
    val repo = NotesRepository(database) { prefs.addTombstones(it) }
    private val http = createHttpClient()
    val auth = AuthRepository(FirebaseAuthRest(http), prefs)
    val cloud = RealtimeDbRest(http)
    val sync = com.nsa.notes.data.SyncRepository(database, repo, prefs, auth, cloud)
    val backup = com.nsa.notes.data.BackupService(database, prefs)
    val migrator = LegacyMigrator(database, repo, prefs, LegacyLocalSource(), cloud)

    companion object {
        val instance: AppContainer by lazy { AppContainer() }
    }
}
