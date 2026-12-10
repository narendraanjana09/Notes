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
    }

    override fun onDestroy() {
        if (isFinishing) AndroidContext.setActivity(null)
        super.onDestroy()
    }
}
