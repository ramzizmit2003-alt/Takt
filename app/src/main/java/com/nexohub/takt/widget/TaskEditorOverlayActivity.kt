package com.nexohub.takt.widget

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nexohub.takt.MainActivity
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.TaskItem
import com.nexohub.takt.ui.TaskEditorSheet
import com.nexohub.takt.ui.theme.TaktTheme
import java.util.UUID

class TaskEditorOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val taskId = intent.getStringExtra(TaktWidgetProvider.EXTRA_TASK_ID)
        val repo = TaktRepository(this)
        val initialState = repo.loadState()
        val initialTask = initialState.tasks.firstOrNull { it.id == taskId }
        if (initialTask == null) {
            finish()
            return
        }

        setContent {
            var state by remember { mutableStateOf(initialState) }

            fun persist(updatedState: com.nexohub.takt.data.TaktState, touchedTask: TaskItem? = null) {
                state = updatedState
                repo.saveState(updatedState)
                if (touchedTask != null) {
                    TaskReminderScheduler.scheduleForTask(this@TaskEditorOverlayActivity, touchedTask)
                }
                TaktWidgetProvider.refreshAll(this@TaskEditorOverlayActivity)
            }

            TaktTheme(state.settings.themeMode) {
                TaskEditorSheet(
                    initial = initialTask,
                    allLists = state.lists,
                    allTags = state.tags,
                    settings = state.settings,
                    isNew = false,
                    onAddList = { newList ->
                        if (newList.isNotBlank() && newList !in state.lists) {
                            persist(state.copy(lists = state.lists + newList))
                        }
                    },
                    onAddTag = { newTag ->
                        if (newTag.isNotBlank() && newTag !in state.tags) {
                            persist(state.copy(tags = state.tags + newTag))
                        }
                    },
                    onSave = { updated ->
                        val nextTasks = state.tasks.map { if (it.id == updated.id) updated else it }
                        persist(state.copy(tasks = nextTasks), touchedTask = updated)
                    },
                    onDelete = { del ->
                        TaskReminderScheduler.cancelForTask(this@TaskEditorOverlayActivity, del.id)
                        persist(state.copy(tasks = state.tasks.filterNot { it.id == del.id }))
                        finish()
                    },
                    onDuplicate = { src ->
                        val copy = src.copy(
                            id = UUID.randomUUID().toString(),
                            title = "${src.title} Copy",
                            completed = false
                        )
                        persist(state.copy(tasks = listOf(copy) + state.tasks), touchedTask = copy)
                        finish()
                    },
                    onStartFocus = {
                        startActivity(
                            Intent(this@TaskEditorOverlayActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(TaktWidgetProvider.EXTRA_OPEN_TAB, "FOCUS")
                            }
                        )
                        finish()
                    },
                    onMoveTo = { },
                    onDismiss = { finish() }
                )
            }
        }
    }
}
