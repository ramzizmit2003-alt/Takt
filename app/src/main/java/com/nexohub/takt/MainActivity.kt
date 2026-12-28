package com.nexohub.takt

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.nexohub.takt.data.AppTab
import com.nexohub.takt.data.CloudResult
import com.nexohub.takt.data.HabitCsvWorker
import com.nexohub.takt.data.SupabaseAuthAndSync
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.ui.TaktApp
import com.nexohub.takt.widget.TaktWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var openQuickAdd by mutableStateOf(false)
    private var initialTab by mutableStateOf<AppTab?>(null)
    private var authVersion by mutableIntStateOf(0)
    private lateinit var supabase: SupabaseAuthAndSync

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = TaktRepository(this)
        supabase = SupabaseAuthAndSync(this)
        val initialState = repo.loadState()
        HabitCsvWorker.schedule(this, initialState.settings.autoWeeklyHabitCsv)
        handleIncomingIntent(intent)

        setContent {
            TaktApp(
                repo = repo,
                supabase = supabase,
                authVersion = authVersion,
                openQuickAddInitially = openQuickAdd,
                requestedTab = initialTab,
                onConsumeQuickAdd = { openQuickAdd = false },
                onConsumeRequestedTab = { initialTab = null },
                onStateSaved = { TaktWidgetProvider.refreshAll(this) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val data = intent.data
        if (data != null && data.scheme == "com.nexohub.takt" && data.host == "auth") {
            lifecycleScope.launch {
                when (val res = supabase.handleAuthCallback(data)) {
                    is CloudResult.Ok -> {
                        authVersion++
                        Toast.makeText(
                            this@MainActivity,
                            "Signed in: ${res.value.email}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    is CloudResult.Err -> {
                        Toast.makeText(
                            this@MainActivity,
                            "Sign-in failed: ${res.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            return
        }
        if (intent.getBooleanExtra(TaktWidgetProvider.EXTRA_QUICK_ADD, false) ||
            intent.action == "com.nexohub.takt.ACTION_QUICK_ADD"
        ) {
            openQuickAdd = true
            initialTab = AppTab.TASKS
        }
        when (intent.action) {
            "com.nexohub.takt.ACTION_OPEN_TODAY" -> initialTab = AppTab.TASKS
            "com.nexohub.takt.ACTION_OPEN_CALENDAR" -> initialTab = AppTab.WEEK
        }
        when (intent.getStringExtra(TaktWidgetProvider.EXTRA_OPEN_TAB)) {
            "FOCUS" -> initialTab = AppTab.FOCUS
            "WEEK" -> initialTab = AppTab.WEEK
            "HABITS" -> initialTab = AppTab.HABITS
        }
    }
}
