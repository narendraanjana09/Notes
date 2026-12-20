package com.nsa.notes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nsa.notes.data.AndroidContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidContext.setActivity(this)
        setContent { App() }
        // Frame-time profiling: janky frames go to Crashlytics logs and the system trace.
        androidx.metrics.performance.JankStats.createAndTrack(window) { f ->
            if (f.isJank) {
                val ms = f.frameDurationUiNanos / 1_000_000
                if (ms > 100) com.nsa.notes.CrashReporter.log("jank: frame took ${ms}ms in ${f.states.joinToString { it.value }}")
            }
        }.isTrackingEnabled = true
    }

    override fun onDestroy() {
        if (isFinishing) AndroidContext.setActivity(null)
        super.onDestroy()
    }
}
