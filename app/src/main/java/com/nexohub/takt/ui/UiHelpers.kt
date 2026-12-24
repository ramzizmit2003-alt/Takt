package com.nexohub.takt.ui

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.R
import com.nexohub.takt.data.SoundTone
import com.nexohub.takt.data.TaskPriority
import com.nexohub.takt.data.ThemeMode
import com.nexohub.takt.ui.theme.AmberWarn
import com.nexohub.takt.ui.theme.ElectricViolet
import com.nexohub.takt.ui.theme.SkyInfo

fun priorityColor(priority: TaskPriority): Color {
    return when (priority) {
        TaskPriority.HIGH -> Color(0xFFEF4444)
        TaskPriority.MEDIUM -> AmberWarn
        TaskPriority.LOW -> SkyInfo
        TaskPriority.NONE -> Color(0xFF94A3B8)
    }
}

fun playSoundTone(tone: SoundTone) {
    if (tone == SoundTone.SILENT) return
    runCatching {
        val code = when (tone) {
            SoundTone.SOFT_CLICK -> ToneGenerator.TONE_PROP_ACK
            SoundTone.PURPLE_CHIME -> ToneGenerator.TONE_PROP_BEEP2
            SoundTone.CLASSIC_BEEP -> ToneGenerator.TONE_PROP_BEEP
            SoundTone.SILENT -> return
        }
        val duration = when (tone) {
            SoundTone.SOFT_CLICK -> 60
            SoundTone.PURPLE_CHIME -> 140
            SoundTone.CLASSIC_BEEP -> 120
            SoundTone.SILENT -> 0
        }
        val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
        tg.startTone(code, duration)
    }
}

@Composable
fun PriorityCheckbox(
    checked: Boolean,
    priority: TaskPriority,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = priorityColor(priority)
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (checked) borderColor else Color.Transparent)
            .border(BorderStroke(2.dp, borderColor), RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Done",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
fun DynamicCalendarIcon(
    dayNumber: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .border(BorderStroke(1.6.dp, tint), RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(tint)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = dayNumber.toString(),
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 10.sp
                )
            }
        }
    }
}

@Composable
fun TaktTopBar(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    trailingExtra: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ElectricViolet.copy(alpha = 0.14f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.takt_logo),
                contentDescription = "Takt",
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (trailingExtra != null) {
            trailingExtra()
        }
        IconButton(onClick = onCycleTheme, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = if (themeMode == ThemeMode.LIGHT) {
                    Icons.Outlined.DarkMode
                } else {
                    Icons.Outlined.LightMode
                },
                contentDescription = "Theme",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(2.dp))
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
