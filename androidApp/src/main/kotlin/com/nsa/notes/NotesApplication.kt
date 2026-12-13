package com.nsa.notes

import android.app.Application
import com.nsa.notes.data.AndroidContext

class NotesApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidContext.init(this)
        val crashlytics = com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
        com.nsa.notes.CrashReporter.onError = { crashlytics.recordException(RuntimeException(it)) }
        com.nsa.notes.CrashReporter.onLog = { crashlytics.log(it) }
    }
}
