package com.nsa.notes

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.app.backup.FullRestoreDataInput
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import java.io.File

/**
 * Hands the notes over when the user moves to a new phone: by cable or Wi-Fi, to or from an iPhone, or through the Google backup.
 * The files are the ones named in res/xml/data_extraction_rules.xml. Runs without the app itself, so it may only touch files.
 */
class NotesBackupAgent : BackupAgent() {
    private fun data(): List<File> = listOf("notes_v2.db", "notes_v2.db-wal").map(::getDatabasePath) + File(filesDir, "notes.preferences_pb")
    /** Notes of v1, there only until the new version has been opened once. The iPhone app can't read them. */
    private fun oldData(): List<File> = listOf("notes_db", "notes_db-wal", "notes_db-journal").map(::getDatabasePath) + File(dataDir(), "shared_prefs/Notes.xml")
    private fun dataDir() = filesDir.parentFile!!
    private fun images() = File(filesDir, "images")
    private fun pictures(): List<File> = images().listFiles().orEmpty().filter { it.isFile }.sortedByDescending { it.lastModified() }

    override fun onFullBackup(out: FullBackupDataOutput) {
        if (Build.VERSION.SDK_INT < 28) return   // can't tell there whether the backup would be encrypted
        val flags = out.transportFlags
        val toIphone = flags and FLAG_CROSS_PLATFORM_DATA_TRANSFER_IOS != 0
        val toPhone = toIphone || flags and FLAG_DEVICE_TO_DEVICE_TRANSFER != 0
        // Notes go to Google only when nobody but the user can open them.
        if (!toPhone && flags and FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED == 0) return

        val must = (if (toIphone) data() else data() + oldData()).filter { it.isFile }
        must.forEach { fullBackupFile(it, out) }
        if (images().isDirectory) fullBackupFile(images(), out)   // the folder first: files are only restored into one that is there
        // A Google backup over its limit (25 MB) is dropped as a whole, so there the newest pictures go as far as they fit.
        var room = if (toPhone) Long.MAX_VALUE else out.quota - must.sumOf(::packed) - SPARE
        for (p in pictures()) {
            if (packed(p) > room) continue
            room -= packed(p)
            fullBackupFile(p, out)
        }
    }

    /** A file's size inside the backup, which adds headers and fills up to whole blocks. */
    private fun packed(f: File) = f.length() + 2048

    @RequiresApi(Build.VERSION_CODES_FULL.BAKLAVA_1)
    override fun onEstimateFullBackupBytes(quotaBytes: Long, transportFlags: Int): Long = (data() + oldData() + pictures()).filter { it.isFile }.sumOf(::packed)

    @RequiresApi(Build.VERSION_CODES_FULL.BAKLAVA_1)
    override fun onRestoreFile(input: FullRestoreDataInput) {
        // Notes from an iPhone with a newer version of the app than this one couldn't be opened here.
        val fromIphone = input.transportFlags and FLAG_CROSS_PLATFORM_DATA_TRANSFER_IOS != 0
        if (fromIphone && (input.contentVersion.toIntOrNull() ?: 0) > CONTENT_VERSION) return
        super.onRestoreFile(input)
    }

    // The older way of backing up, by key and value; not used.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) {}
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) {}

    private companion object {
        /** Version of NotesDatabase; the same number is in data_extraction_rules.xml. */
        const val CONTENT_VERSION = 3
        const val SPARE = 512 * 1024L
    }
}
