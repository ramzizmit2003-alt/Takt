package com.nexohub.takt.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexohub.takt.R
import com.nexohub.takt.ui.theme.TaktPurple
import com.nexohub.takt.ui.theme.TaktPurpleGlow

@Composable
fun LoginScreen(
    isAr: Boolean,
    busy: Boolean,
    statusMsg: String,
    statusIsError: Boolean,
    onGoogleSignIn: () -> Unit
) {
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0B0714),
            Color(0xFF130B24),
            Color(0xFF0B0714)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(TaktPurple.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.takt_logo),
                    contentDescription = "Takt",
                    modifier = Modifier.size(64.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Takt",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "Nexo Hub",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TaktPurpleGlow
                )
            }

            Text(
                text = if (isAr) {
                    "سجّل الدخول بحساب Google للوصول إلى مهامك وعاداتك ومزامنتها تلقائياً مع السحابة."
                } else {
                    "Sign in with Google to access your tasks & habits and keep them synced with the cloud."
                },
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = Color(0xFFB7AECB),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF181126),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CloudSync, null, tint = TaktPurpleGlow, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (isAr) "البيانات مرتبطة بحسابك بأمان" else "Your data stays tied to your account",
                            fontSize = 12.sp,
                            color = Color(0xFFC9C0DD)
                        )
                    }

                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.AccountCircle, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (isAr) "تسجيل الدخول بـ Google" else "Sign in with Google",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    if (busy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = TaktPurpleGlow
                        )
                    }

                    if (statusMsg.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (statusIsError) Color(0xFFEF4444).copy(alpha = 0.16f) else Color(0xFF10B981).copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMsg,
                                color = if (statusIsError) Color(0xFFEF4444) else Color(0xFF10B981),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
