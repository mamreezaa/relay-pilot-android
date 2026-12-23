package com.relaypilot.todo

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

class MainActivity : ComponentActivity() {
    private val model: TodoViewModel by viewModels {
        viewModelFactory {
            initializer {
                val extra = intent.getStringExtra(SERVER_URL_EXTRA)
                val client = TodoClient(serverAddress(BuildConfig.SERVER_URL, extra, BuildConfig.DEBUG))
                TodoViewModel(client::todos, client::add)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is light in the phone's dark mode too, so the bars' icons are always dark.
        val darkIcons = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkIcons, navigationBarStyle = darkIcons)
        setContent { TodoScreen(model.list) }
    }
}
