package com.nexohub.takt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow

data class TaktEmojiCategory(
    val id: String,
    val tabIcon: String,
    val labelEn: String,
    val labelAr: String,
    val emojis: List<Pair<String, String>>
)

object TaktEmojiCatalog {
    val categories = listOf(
        TaktEmojiCategory(
            id = "smileys",
            tabIcon = "😀",
            labelEn = "Smileys",
            labelAr = "الوجوه",
            emojis = listOf(
                "😀" to "smile happy", "😃" to "grin happy", "😄" to "joy smile", "😁" to "beam smile",
                "😅" to "sweat smile", "😂" to "laugh tears", "🤣" to "rofl laugh", "😊" to "blush warm",
                "😍" to "love heart eyes", "🥰" to "hearts love", "😎" to "cool sunglasses", "🤩" to "star wow",
                "🥳" to "party celebrate", "🤔" to "think", "🧐" to "inspect monocle", "😌" to "calm relief",
                "😴" to "sleep tired", "🤯" to "mind blown", "😤" to "focus determined", "💪" to "strong muscle",
                "🔥" to "fire hot streak", "⚡" to "energy bolt fast", "✨" to "sparkle magic", "🌟" to "star shine"
            )
        ),
        TaktEmojiCategory(
            id = "productivity",
            tabIcon = "📋",
            labelEn = "Work & Tasks",
            labelAr = "العمل والمهام",
            emojis = listOf(
                "📥" to "inbox mail", "📋" to "clipboard list tasks", "💼" to "work briefcase job",
                "📌" to "pin important", "📍" to "location pin", "🎯" to "target goal focus",
                "🗂️" to "folder archive", "📁" to "folder files", "📂" to "folder open",
                "📝" to "note write memo", "✏️" to "pencil edit", "🖊️" to "pen write",
                "💻" to "laptop code tech", "🖥️" to "desktop computer", "📱" to "phone mobile",
                "⌨️" to "keyboard type", "📊" to "chart stats graph", "📈" to "growth chart up",
                "💡" to "idea light bulb", "🧠" to "brain learn smart", "⏱️" to "timer focus clock",
                "⏰" to "alarm reminder", "📅" to "calendar date", "🚀" to "launch rocket project"
            )
        ),
        TaktEmojiCategory(
            id = "learning",
            tabIcon = "📚",
            labelEn = "Study",
            labelAr = "الدراسة",
            emojis = listOf(
                "📚" to "books study library", "📖" to "book read", "📕" to "red book",
                "📗" to "green book", "📘" to "blue book", "📙" to "orange book",
                "🎓" to "graduation school", "🔬" to "science lab", "🔭" to "telescope space",
                "🧮" to "math abacus", "🎨" to "art paint design", "🎬" to "video film movie",
                "🎧" to "audio headphones music", "🎙️" to "mic podcast voice", "🎸" to "guitar music",
                "🎹" to "piano music", "🧩" to "puzzle solve", "♟️" to "chess strategy"
            )
        ),
        TaktEmojiCategory(
            id = "health",
            tabIcon = "🏃",
            labelEn = "Health",
            labelAr = "الصحة والرياضة",
            emojis = listOf(
                "💪" to "muscle workout gym", "🏋️" to "lift gym fitness", "🏃" to "run cardio",
                "🚶" to "walk steps", "🧘" to "meditate yoga calm", "🚴" to "bike cycling",
                "🏊" to "swim pool", "⚽" to "football soccer", "🏀" to "basketball",
                "💧" to "water hydrate drink", "🥗" to "salad healthy food", "🍎" to "apple fruit",
                "🥑" to "avocado diet", "☕" to "coffee morning", "🍵" to "tea calm",
                "🌙" to "night sleep moon", "🛌" to "bed rest sleep", "🩺" to "health doctor medical",
                "💊" to "medicine pill vitamin", "🦷" to "teeth brush", "🚿" to "shower clean",
                "🧼" to "soap wash", "🪥" to "toothbrush", "❤️" to "heart health love"
            )
        ),
        TaktEmojiCategory(
            id = "life",
            tabIcon = "🏠",
            labelEn = "Home & Life",
            labelAr = "المنزل والحياة",
            emojis = listOf(
                "🏠" to "home house personal", "🛒" to "shopping cart groceries", "🛍️" to "bags shop buy",
                "💰" to "money finance budget", "💳" to "card pay bills", "🏦" to "bank finance",
                "🚗" to "car drive travel", "✈️" to "flight travel trip", "🌍" to "world earth",
                "🏖️" to "beach vacation", "⛰️" to "mountain nature hike", "🌳" to "tree nature",
                "🌱" to "plant grow habit", "🌸" to "flower bloom", "🐱" to "cat pet",
                "🐶" to "dog pet", "🎁" to "gift birthday", "🎉" to "celebrate party",
                "🍳" to "cook breakfast food", "🍽️" to "meal dinner eat", "🧹" to "clean chores",
                "🧺" to "laundry clothes", "🔧" to "fix repair tools", "🔑" to "key home"
            )
        ),
        TaktEmojiCategory(
            id = "symbols",
            tabIcon = "🔮",
            labelEn = "Symbols",
            labelAr = "الرموز",
            emojis = listOf(
                "💜" to "purple heart", "💙" to "blue heart", "💚" to "green heart",
                "💛" to "yellow heart", "🧡" to "orange heart", "🖤" to "black heart",
                "⭐" to "star favorite", "🌈" to "rainbow", "☀️" to "sun day",
                "🔔" to "bell notify", "🔒" to "lock private", "💎" to "gem diamond",
                "🏆" to "trophy win", "🥇" to "medal first", "🎖️" to "badge honor",
                "🟣" to "purple circle", "🔵" to "blue circle", "🟢" to "green circle",
                "🟡" to "yellow circle", "🟠" to "orange circle", "🔴" to "red circle",
                "⚫" to "black circle", "✅" to "check done", "♻️" to "routine repeat cycle"
            )
        )
    )

    val allEmojis: List<String> by lazy { categories.flatMap { c -> c.emojis.map { it.first } }.distinct() }
}

@Composable
fun TaktEmojiPickerDialog(
    isAr: Boolean,
    defaultEmoji: String = "📋",
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var activeCatId by remember { mutableStateOf(TaktEmojiCatalog.categories.first().id) }

    val displayed = remember(query, activeCatId) {
        val q = query.trim().lowercase()
        if (q.isNotBlank()) {
            TaktEmojiCatalog.categories
                .flatMap { it.emojis }
                .filter { (_, kw) -> kw.contains(q) }
                .map { it.first }
                .distinct()
        } else {
            TaktEmojiCatalog.categories
                .find { it.id == activeCatId }
                ?.emojis
                ?.map { it.first }
                ?: TaktEmojiCatalog.allEmojis
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isAr) "اختر أيقونة" else "Select Icon",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isAr) "ابحث عن إيموجي..." else "Search emojis...") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = TaktPurpleGlow) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaktEmojiCatalog.categories.forEach { cat ->
                            val sel = query.isBlank() && activeCatId == cat.id
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (sel) TaktPurple.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    .clickable {
                                        query = ""
                                        activeCatId = cat.id
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(cat.tabIcon, fontSize = 18.sp)
                            }
                        }
                    }
                    TextButton(onClick = {
                        onPick(TaktEmojiCatalog.allEmojis.random())
                        onDismiss()
                    }) {
                        Text(if (isAr) "عشوائي" else "Random", fontSize = 12.sp, color = TaktPurpleGlow)
                    }
                    TextButton(onClick = {
                        onPick(defaultEmoji)
                        onDismiss()
                    }) {
                        Text(if (isAr) "إعادة" else "Reset", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (displayed.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (isAr) "لا توجد نتائج" else "No matching emojis",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 46.dp),
                        modifier = Modifier.fillMaxWidth().height(270.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayed) { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onPick(emoji)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
