package com.nexohub.takt

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import com.nexohub.takt.data.UpdateCheckWorker
import com.nexohub.takt.data.SupabaseAuthAndSync
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.ui.TaktApp
import com.nexohub.takt.widget.TaktWidgetProvider
import kotlinx.coroutines.launch
import java.io.PrintWriter
import java.io.StringWriter

class MainActivity : ComponentActivity() {
    private var openQuickAdd by mutableStateOf(false)
    private var initialTab by mutableStateOf<AppTab?>(null)
    private var authVersion by mutableIntStateOf(0)
    private lateinit var supabase: SupabaseAuthAndSync

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashCatcher()
        val repo = TaktRepository(this)
        supabase = SupabaseAuthAndSync(this)
        val initialState = repo.loadState()
        HabitCsvWorker.schedule(this, initialState.settings.autoWeeklyHabitCsv)
        UpdateCheckWorker.schedule(this)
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
        showLastCrashIfAny()
    }

    private fun installCrashCatcher() {
        val prefs = getSharedPreferences("takt_crash_log", Context.MODE_PRIVATE)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = sw.toString().take(4000)
                prefs.edit().putString("last_crash", trace).commit()
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    private fun showLastCrashIfAny() {
        val prefs = getSharedPreferences("takt_crash_log", Context.MODE_PRIVATE)
        val last = prefs.getString("last_crash", null) ?: return
        if (last.isBlank()) return
        AlertDialog.Builder(this)
            .setTitle("Takt Crash Log")
            .setMessage(last)
            .setPositiveButton("Copy") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Takt Crash", last))
                Toast.makeText(this, "Copied crash log", Toast.LENGTH_SHORT).show()
                prefs.edit().remove("last_crash").apply()
            }
            .setNegativeButton("Clear") { _, _ ->
                prefs.edit().remove("last_crash").apply()
            }
            .show()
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
