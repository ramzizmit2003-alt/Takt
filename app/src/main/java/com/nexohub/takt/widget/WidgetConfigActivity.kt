package com.nexohub.takt.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.data.TaktRepository
import com.nexohub.takt.data.ThemeMode
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktTheme

class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        val widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val repo = TaktRepository(this)
        val state = repo.loadState()

        setContent {
            var selectedTheme by remember { mutableStateOf(repo.getWidgetTheme(widgetId)) }
            var opacity by remember { mutableFloatStateOf(repo.getWidgetOpacity(widgetId).toFloat()) }
            var selectedHabitId by remember {
                mutableStateOf(repo.getWidgetHabitId(widgetId).ifBlank { state.habits.firstOrNull()?.id ?: "" })
            }

            TaktTheme(ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Text("Widget Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold)

                        // Live preview box
                        val previewBg = if (selectedTheme == "Light") {
                            Color(0xFFFAF8FF).copy(alpha = opacity / 100f)
                        } else {
                            Color(0xFF110D1D).copy(alpha = opacity / 100f)
                        }
                        val previewText = if (selectedTheme == "Light") Color(0xFF110D1D) else Color(0xFFFAF8FF)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF2E1065))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(previewBg)
                                    .border(1.dp, TaktPurple.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                            ) {
                                Column {
                                    Text("Takt Preview", color = previewText, fontWeight = FontWeight.Bold)
                                    Text("Opacity: ${opacity.toInt()}% • $selectedTheme", color = previewText.copy(alpha = 0.75f), fontSize = 12.sp)
                                }
                            }
                        }

                        // Theme selector
                        Text("Theme", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Dark", "Light").forEach { mode ->
                                FilterChip(
                                    selected = selectedTheme == mode,
                                    onClick = { selectedTheme = mode },
                                    label = { Text(mode) }
                                )
                            }
                        }

                        // Opacity slider
                        Text("Opacity (${opacity.toInt()}%)", fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = opacity,
                            onValueChange = { opacity = it },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(thumbColor = TaktPurple, activeTrackColor = TaktPurple)
                        )

                        // Optional Habit picker (used by Habit Week Tracking widget)
                        if (state.habits.isNotEmpty()) {
                            Text("Choose Habit (for Habit Widget)", fontWeight = FontWeight.SemiBold)
                            state.habits.take(5).forEach { h ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selectedHabitId == h.id) TaktPurple.copy(alpha = 0.2f) else Color.Transparent)
                                        .clickable { selectedHabitId = h.id }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selectedHabitId == h.id, onClick = { selectedHabitId = h.id })
                                    Spacer(Modifier.width(8.dp))
                                    Text("${h.monogramLetter.ifBlank { h.icon }}  ${h.name}")
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = {
                                repo.saveWidgetConfig(widgetId, selectedTheme, opacity.toInt(), selectedHabitId)
                                TaktWidgetProvider.refreshAll(this@WidgetConfigActivity)
                                val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                setResult(Activity.RESULT_OK, result)
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TaktPurple)
                        ) {
                            Text("Save Widget", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
