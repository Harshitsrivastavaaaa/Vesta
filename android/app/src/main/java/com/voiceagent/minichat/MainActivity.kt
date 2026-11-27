package com.voiceagent.minichat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.voiceagent.minichat.ui.ChatScreen
import com.voiceagent.minichat.ui.MiniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiniTheme {
                ChatScreen()
            }
        }
    }
}
