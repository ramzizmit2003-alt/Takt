package com.nexohub.takt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.ui.TaktApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = TaktRepository(applicationContext)
        setContent {
            TaktApp(repository = repository)
        }
    }
}
