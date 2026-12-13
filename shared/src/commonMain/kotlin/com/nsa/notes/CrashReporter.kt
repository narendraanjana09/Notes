package com.nsa.notes

/** Platform crash reporting (Firebase Crashlytics) behind a tiny hook; each app registers its handlers at launch. */
object CrashReporter {
    var onError: ((String) -> Unit)? = null
    var onLog: ((String) -> Unit)? = null

    /** Records a handled (non-fatal) problem so it shows up in Crashlytics. */
    fun record(where: String, t: Throwable? = null) {
        val msg = where + (t?.let { ": " + (it::class.simpleName ?: "Error") + " " + (it.message ?: "") } ?: "")
        runCatching { onError?.invoke(msg) }
    }
    fun log(message: String) { runCatching { onLog?.invoke(message) } }
}
