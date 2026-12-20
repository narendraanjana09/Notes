package com.nsa.notes

/**
 * Lightweight profiling hook. On Android each section shows up in Perfetto / Android Studio's system trace
 * (and `adb shell am start -W` timings); on iOS it logs its duration so slow paths are visible in Instruments
 * and Crashlytics logs. Sections cost nothing measurable when no trace is being recorded.
 */
object Perf {
    inline fun <T> trace(name: String, block: () -> T): T {
        val t0 = perfNowNanos()
        perfBegin(name)
        try { return block() } finally {
            perfEnd(name)
            val ms = (perfNowNanos() - t0) / 1_000_000
            if (ms >= SLOW_MS) CrashReporter.log("slow: $name took ${ms}ms")
        }
    }
    const val SLOW_MS = 120L
}

expect fun perfNowNanos(): Long
expect fun perfBegin(name: String)
expect fun perfEnd(name: String)

/** Called once the first real screen is ready; Android reports "fully drawn" so Play vitals measure true cold start. */
expect fun perfAppReady()
