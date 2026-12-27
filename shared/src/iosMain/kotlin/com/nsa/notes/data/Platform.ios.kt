package com.nsa.notes.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.currentLocale
import platform.Foundation.dataTaskWithURL
import platform.UIKit.UIApplication

@OptIn(ExperimentalForeignApi::class)
private fun documentsPath(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory, inDomain = NSUserDomainMask,
        appropriateForURL = null, create = true, error = null,
    )
    return requireNotNull(url?.path)
}

actual fun platformDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = documentsPath() + "/notes_v2.db")
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.Default)

private var dataStore: DataStore<Preferences>? = null

actual fun platformDataStore(): DataStore<Preferences> = dataStore
    ?: PreferenceDataStoreFactory.createWithPath(
        scope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
        produceFile = { (documentsPath() + "/notes.preferences_pb").toPath() },
    ).also { dataStore = it }

actual fun platformShareText(text: String) {
    openShareSheet(listOf(text))
}

actual fun platformOpenUrl(url: String) {
    NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any?>(), null) }
}

actual fun platformEmail(address: String, onProblem: () -> Unit) {
    val url = NSURL.URLWithString("mailto:$address") ?: return onProblem()
    UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>()) { opened -> if (!opened) onProblem() }
}

/** The App Store page needs Apple's number for the app, which exists only once it is published, so it is looked up by bundle id. */
actual fun platformRateApp(onProblem: (String) -> Unit) {
    val bundle = platform.Foundation.NSBundle.mainBundle.bundleIdentifier.orEmpty()
    val region = (NSLocale.currentLocale.objectForKey(platform.Foundation.NSLocaleCountryCode) as? String).orEmpty()
    fun onMain(block: () -> Unit) = platform.darwin.dispatch_async(platform.darwin.dispatch_get_main_queue(), block)
    fun look(countries: List<String>) {
        val url = NSURL.URLWithString("https://itunes.apple.com/lookup?bundleId=$bundle&country=${countries.first()}")!!
        platform.Foundation.NSURLSession.sharedSession.dataTaskWithURL(url) { data, _, _ ->
            val json = data?.let { platform.Foundation.NSString.create(it, platform.Foundation.NSUTF8StringEncoding) as String? }
            val id = json?.let { Regex("\"trackId\"\\s*:\\s*(\\d+)").find(it)?.groupValues?.get(1) }
            when {
                id != null -> onMain { platformOpenUrl("https://apps.apple.com/app/id$id?action=write-review") }
                countries.size > 1 -> look(countries.drop(1))
                json == null -> onMain { onProblem("Couldn't reach the App Store. Check your connection.") }
                else -> onMain { onProblem("Notes isn't on the App Store yet.") }
            }
        }.resume()
    }
    look(listOf(region, "US").filter { it.length == 2 }.distinct())
}

actual fun platformRelaunch(): Boolean = false

actual val platformIsAndroid: Boolean = false

actual val platformAppVersion: String = platform.Foundation.NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""

actual fun platformSetSystemBarsDark(dark: Boolean) { /* iOS picks the status bar style from the interface style automatically. */ }
actual val platformUsesSideBar: Boolean = platform.UIKit.UIDevice.currentDevice.userInterfaceIdiom == platform.UIKit.UIUserInterfaceIdiomPhone

/** iOS never shipped v1, so there is never anything to migrate. */
actual class LegacyLocalSource actual constructor() {
    actual fun hasLegacyData(): Boolean = false
    actual fun readNotes(): List<LegacyNote> = emptyList()
    actual fun readPrefs(): LegacyPrefs = LegacyPrefs("", "", "")
    actual fun deleteAll() {}
}

/** Root view controller of the foreground scene's key window (correct with several windows / resizable scenes). */
internal fun activeRootViewController(): platform.UIKit.UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<platform.UIKit.UIWindowScene>()
    val scene = scenes.firstOrNull { it.activationState == platform.UIKit.UISceneActivationStateForegroundActive } ?: scenes.firstOrNull()
    val window = scene?.windows?.filterIsInstance<platform.UIKit.UIWindow>()?.let { w -> w.firstOrNull { it.isKeyWindow() } ?: w.firstOrNull() }
    return window?.rootViewController
}
