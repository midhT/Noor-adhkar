package com.neo.browser

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.neo.browser.ui.NeoBrowserScreen
import com.neo.browser.ui.theme.NeoBrowserTheme
import com.neo.browser.viewmodel.NeoViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: NeoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            NeoBrowserTheme(themeMode = themeMode) {
                NeoBrowserScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataString = intent?.dataString ?: return
        if (dataString.startsWith("http://") || dataString.startsWith("https://")) {
            viewModel.openNewTab(dataString, isIncognito = false)
        }
    }
}
