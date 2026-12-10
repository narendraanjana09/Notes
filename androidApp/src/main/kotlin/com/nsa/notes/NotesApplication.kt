package com.nsa.notes

import android.app.Application
import com.nsa.notes.data.AndroidContext

class NotesApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidContext.init(this)
    }
}
