package com.nsa.notes.data

import android.app.Activity
import android.content.Context
import java.lang.ref.WeakReference

/** Holds the application context and the foreground activity (needed for Credential Manager). */
object AndroidContext {
    lateinit var app: Context
        private set
    private var activityRef: WeakReference<Activity>? = null
    val activity: Activity? get() = activityRef?.get()

    fun init(context: Context) { app = context.applicationContext }
    fun setActivity(activity: Activity?) { activityRef = activity?.let { WeakReference(it) } }
}
