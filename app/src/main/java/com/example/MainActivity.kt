package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.audio.CallNotificationHelper
import com.example.ui.AirChatApp
import com.example.ui.theme.AirChatTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val joinCallRequested = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        if (intent?.getBooleanExtra(CallNotificationHelper.EXTRA_JOIN_DASHBOARD_CALL, false) == true) {
            joinCallRequested.value = true
        }
        enableEdgeToEdge()
        setContent {
            val joinRequested = joinCallRequested.collectAsStateWithLifecycle().value
            AirChatTheme {
                AirChatApp(
                    joinCallRequested = joinRequested,
                    onConsumeJoinCallRequest = { joinCallRequested.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(CallNotificationHelper.EXTRA_JOIN_DASHBOARD_CALL, false)) {
            joinCallRequested.value = true
        }
    }
}
