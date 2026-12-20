package com.nsa.notes

actual fun perfNowNanos(): Long = System.nanoTime()
actual fun perfBegin(name: String) = android.os.Trace.beginSection(name.take(120))
actual fun perfEnd(name: String) = android.os.Trace.endSection()
actual fun perfAppReady() { com.nsa.notes.data.AndroidContext.activity?.reportFullyDrawn() }
