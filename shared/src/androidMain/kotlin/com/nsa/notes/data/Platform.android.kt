package com.nsa.notes.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path.Companion.toPath

actual fun platformDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase> {
    val ctx = AndroidContext.app
    return Room.databaseBuilder<NotesDatabase>(ctx, ctx.getDatabasePath("notes_v2.db").absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
}

private var dataStore: DataStore<Preferences>? = null

actual fun platformDataStore(): DataStore<Preferences> = dataStore ?: synchronized(AndroidContext) {
    dataStore ?: PreferenceDataStoreFactory.createWithPath(
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        produceFile = { AndroidContext.app.filesDir.resolve("notes.preferences_pb").absolutePath.toPath() },
    ).also { dataStore = it }
}

actual fun platformShareText(text: String) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    val chooser = Intent.createChooser(send, null)
    if (ctx !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(chooser)
}

actual fun platformOpenUrl(url: String) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    val i = Intent(Intent.ACTION_VIEW, url.toUri())
    if (ctx !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }
}

actual fun platformEmail(address: String, onProblem: () -> Unit) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    val i = Intent(Intent.ACTION_SENDTO, "mailto:$address".toUri())   // SENDTO opens mail apps only
    if (ctx !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }.onFailure { onProblem() }
}

actual fun platformRateApp(onProblem: (String) -> Unit) {
    val ctx = AndroidContext.activity ?: AndroidContext.app
    val id = AndroidContext.app.packageName
    fun open(url: String, store: String?) = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(store).apply { if (ctx !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }.isSuccess
    // The Play Store app itself; phones without it get the web page.
    if (!open("market://details?id=$id", "com.android.vending") && !open("https://play.google.com/store/apps/details?id=$id", null)) onProblem("Couldn't open Google Play")
}

actual fun platformRelaunch(): Boolean {
    val ctx = AndroidContext.app
    val home = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.component ?: return false
    (AndroidContext.activity ?: ctx).startActivity(Intent.makeRestartActivityTask(home))
    Runtime.getRuntime().exit(0)   // a new process, so nothing from before stays in memory
    return true
}

actual val platformIsAndroid: Boolean = true

actual val platformAppVersion: String by lazy {
    runCatching { AndroidContext.app.packageManager.getPackageInfo(AndroidContext.app.packageName, 0).versionName }.getOrNull().orEmpty()
}

actual fun platformSetSystemBarsDark(dark: Boolean) {
    val w = AndroidContext.activity?.window ?: return
    val ctl = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView)
    ctl.isAppearanceLightStatusBars = !dark
    ctl.isAppearanceLightNavigationBars = !dark
}
actual val platformUsesSideBar: Boolean = false

/** v1 stored notes in Room database `notes_db`, table `notes_table`, and flags in SharedPreferences "Notes". */
actual class LegacyLocalSource actual constructor() {
    private val ctx: Context get() = AndroidContext.app
    private val dbName = "notes_db"
    private val prefsName = "Notes"

    actual fun hasLegacyData(): Boolean = ctx.getDatabasePath(dbName).exists()

    actual fun readNotes(): List<LegacyNote> {
        val file = ctx.getDatabasePath(dbName)
        if (!file.exists()) return emptyList()
        // READWRITE so SQLite can recover the write-ahead log of a database the old app left open.
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        return db.use {
            val hasTable = it.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='notes_table'", null,
            ).use { c -> c.moveToFirst() }
            if (!hasTable) return emptyList()
            it.rawQuery("SELECT id, title, description, timeStamp FROM notes_table ORDER BY id ASC", null).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            LegacyNote(
                                id = c.getInt(0),
                                title = c.getString(1).orEmpty(),
                                description = c.getString(2).orEmpty(),
                                timeStamp = if (c.isNull(3)) null else c.getString(3),
                            ),
                        )
                    }
                }
            }
        }
    }

    actual fun readPrefs(): LegacyPrefs {
        val p = ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        return LegacyPrefs(
            firstTime = p.getString("first_time", "").orEmpty(),
            sync = p.getString("sync", "").orEmpty(),
            joinDate = p.getString("joinDate", "").orEmpty(),
        )
    }

    actual fun deleteAll() {
        ctx.deleteDatabase(dbName) // also removes -journal / -wal / -shm
        ctx.deleteSharedPreferences(prefsName)
    }
}
