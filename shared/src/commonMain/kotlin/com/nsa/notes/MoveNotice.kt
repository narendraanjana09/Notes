package com.nsa.notes

import kotlinx.coroutines.flow.MutableStateFlow

/** Set by the iPhone app at launch when iOS has just brought the notes over from an Android phone, or failed to; shown once. */
object MoveNotice {
    val moved = MutableStateFlow<Boolean?>(null)
    fun set(success: Boolean) { moved.value = success }
}
