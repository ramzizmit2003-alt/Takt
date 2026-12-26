package com.nexohub.takt.ui

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import com.nexohub.takt.data.Quadrant
import com.nexohub.takt.data.SoundTone
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.TimeFormatMode
import java.io.File

fun is24HourEffective(context: Context, mode: TimeFormatMode): Boolean {
    return when (mode) {
        TimeFormatMode.H24 -> true
        TimeFormatMode.H12 -> false
        TimeFormatMode.SYSTEM -> DateFormat.is24HourFormat(context)
    }
}

fun playSoundTone(tone: SoundTone, gentle: Boolean = false) {
    if (tone == SoundTone.SILENT) return
    runCatching {
        val vol = if (gentle) 40 else 65
        val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, vol)
        val type = when (tone) {
            SoundTone.SOFT_CLICK -> ToneGenerator.TONE_PROP_BEEP
            SoundTone.PURPLE_CHIME -> ToneGenerator.TONE_PROP_ACK
            SoundTone.CLASSIC_BEEP -> ToneGenerator.TONE_PROP_BEEP2
            SoundTone.SILENT -> return
        }
        tg.startTone(type, if (gentle) 140 else 180)
    }
}

fun sharePlainText(context: Context, subject: String, body: String) {
    runCatching {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(i, subject))
    }
}

fun shareTextFile(context: Context, file: File, mimeType: String, title: String) {
    runCatching {
        val text = file.readText()
        sharePlainText(context, title, text)
    }
}

fun priorityColor(priority: TaskPriority): Color = when (priority) {
    TaskPriority.HIGH -> Color(0xFFEF4444)
    TaskPriority.MEDIUM -> Color(0xFFF59E0B)
    TaskPriority.LOW -> Color(0xFF3B82F6)
    TaskPriority.NONE -> Color(0xFF8B80A8)
}

fun quadrantColor(quadrant: Quadrant): Color = when (quadrant) {
    Quadrant.DO_FIRST -> Color(0xFFEF4444)
    Quadrant.SCHEDULE -> Color(0xFFF59E0B)
    Quadrant.DELEGATE -> Color(0xFF3B82F6)
    Quadrant.ELIMINATE -> Color(0xFF10B981)
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF7C3AED)): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

fun Modifier.noRippleClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    clickable(
        enabled = enabled,
        indication = null,
        interactionSource = remember { MutableInteractionSource() },
        onClick = onClick
    )
}
