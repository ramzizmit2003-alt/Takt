package com.nexohub.takt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.ui.TaktApp
import com.nexohub.takt.ui.theme.TaktTheme
import com.nexohub.takt.widget.TaktWidgetProvider

class MainActivity : ComponentActivity() {
    private var openQuickAddTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openQuickAddTrigger = intent?.getBooleanExtra(TaktWidgetProvider.EXTRA_QUICK_ADD, false) == true

        val repo = TaktRepository(applicationContext)
        val initialState = repo.loadState()

        setContent {
            var currentTheme by androidx.compose.runtime.remember {
                mutableStateOf(initialState.settings.themeMode)
            }
            TaktTheme(themeMode = currentTheme) {
                TaktApp(
                    repository = repo,
                    openQuickAddOnLaunch = openQuickAddTrigger,
                    onQuickAddConsumed = { openQuickAddTrigger = false },
                    onThemeModeChanged = { mode -> currentTheme = mode }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(TaktWidgetProvider.EXTRA_QUICK_ADD, false)) {
            openQuickAddTrigger = true
        }
    }
}
