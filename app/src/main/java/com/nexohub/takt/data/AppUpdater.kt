package com.nexohub.takt.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.nexohub.takt.ui.theme.TaktPurple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RemoteAppUpdate(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String
)

object AppUpdater {
    private const val APP_ID = "takt"
    private const val UPDATES_TABLE = "app_updates"
    private const val PREFS_NAME = "takt_updater"
    private const val KEY_DL_CODE = "downloaded_version_code"
    private const val KEY_NOTIF_CODE = "notified_version_code"
    private const val APK_FILE_NAME = "Takt-update.apk"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun apkFile(context: Context): File {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, APK_FILE_NAME)
    }

    fun getReadyApkFile(context: Context, versionCode: Int): File? {
        val savedCode = prefs(context).getInt(KEY_DL_CODE, -1)
        val f = apkFile(context)
        return if (savedCode == versionCode && f.exists() && f.length() > 1_000_000L) f else null
    }

    fun markDownloaded(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_DL_CODE, versionCode).apply()
    }

    fun shouldNotify(context: Context, versionCode: Int): Boolean {
        return prefs(context).getInt(KEY_NOTIF_CODE, -1) != versionCode
    }

    fun markNotified(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_NOTIF_CODE, versionCode).apply()
    }

    fun currentVersionCode(context: Context): Int {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (_: Exception) {
            0
        }
    }

    fun currentVersionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    suspend fun checkForUpdate(
        context: Context,
        appId: String = APP_ID
    ): Result<RemoteAppUpdate?> = withContext(Dispatchers.IO) {
        try {
            val endpoint = "${SupabaseAuthAndSync.SUPABASE_URL}/rest/v1/$UPDATES_TABLE" +
                "?app_id=eq.$appId&select=version_code,version_name,apk_url,changelog&limit=1"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("apikey", SupabaseAuthAndSync.SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer ${SupabaseAuthAndSync.SUPABASE_PUBLISHABLE_KEY}")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext Result.failure(Exception("HTTP $code: $body"))
            }
            val arr = JSONArray(body)
            if (arr.length() == 0) {
                return@withContext Result.success(null)
            }
            val obj = arr.getJSONObject(0)
            val remoteCode = obj.optInt("version_code", 0)
            val remoteName = obj.optString("version_name", "")
            val apkUrl = obj.optString("apk_url", "")
            val changelog = obj.optString("changelog", "")
            val localCode = currentVersionCode(context)

            if (remoteCode > localCode && apkUrl.isNotBlank()) {
                Result.success(RemoteAppUpdate(remoteCode, remoteName, apkUrl, changelog))
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        versionCode: Int = -1,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val outFile = apkFile(context)
            val tmpFile = File(outFile.parentFile, "$APK_FILE_NAME.tmp")
            if (tmpFile.exists()) tmpFile.delete()

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 60_000
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(Exception("HTTP $code"))
            }

            val total = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
            conn.disconnect()

            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            if (versionCode > 0) {
                markDownloaded(context, versionCode)
            }
            onProgress(1f)
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}

@Composable
fun AppUpdateDialog(
    update: RemoteAppUpdate,
    isAr: Boolean,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var downloadedFile by remember(update.versionCode) {
        mutableStateOf(AppUpdater.getReadyApkFile(ctx, update.versionCode))
    }
    var errorMsg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        icon = { Icon(Icons.Default.SystemUpdate, null, tint = TaktPurple) },
        title = {
            Text(
                if (downloadedFile != null) {
                    if (isAr) "التحديث جاهز للتثبيت (${update.versionName})" else "Update ready to install (v${update.versionName})"
                } else {
                    if (isAr) "تحديث جديد متوفر (${update.versionName})" else "Update available (v${update.versionName})"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    (if (isAr) "الإصدار الحالي: " else "Current: ") +
                        "v${AppUpdater.currentVersionName(ctx)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (update.changelog.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            update.changelog,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (downloadedFile != null && !downloading) {
                    Text(
                        if (isAr) "تم تحميل التحديث في الخلفية — جاهز للتثبيت فوراً." else "Downloaded in background — ready to install now.",
                        fontSize = 12.sp,
                        color = Color(0xFF10B981)
                    )
                }
                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = TaktPurple
                        )
                        Text(
                            "${(progress * 100).toInt()}%",
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
                if (errorMsg.isNotBlank()) {
                    Text(errorMsg, fontSize = 12.sp, color = Color(0xFFEF4444))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ready = downloadedFile
                    if (ready != null && ready.exists()) {
                        val started = AppUpdater.installApk(ctx, ready)
                        if (!started) {
                            errorMsg = if (isAr) {
                                "فعّل خيار التثبيت من هذا المصدر ثم اضغط تثبيت مجدداً"
                            } else {
                                "Allow installing from this source, then tap Install again"
                            }
                        }
                    } else {
                        downloading = true
                        errorMsg = ""
                        scope.launch {
                            val res = AppUpdater.downloadApk(
                                ctx,
                                update.apkUrl,
                                versionCode = update.versionCode
                            ) { p -> progress = p }
                            downloading = false
                            res.onSuccess { file ->
                                downloadedFile = file
                                val started = AppUpdater.installApk(ctx, file)
                                if (!started) {
                                    errorMsg = if (isAr) {
                                        "فعّل خيار التثبيت من هذا المصدر ثم اضغط تثبيت مجدداً"
                                    } else {
                                        "Allow installing from this source, then tap Install again"
                                    }
                                }
                            }.onFailure { err ->
                                errorMsg = (if (isAr) "فشل التحميل: " else "Download failed: ") + (err.message ?: "")
                            }
                        }
                    }
                },
                enabled = !downloading,
                colors = ButtonDefaults.buttonColors(containerColor = TaktPurple),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    when {
                        downloading -> if (isAr) "جارٍ التحميل..." else "Downloading..."
                        downloadedFile != null -> if (isAr) "تثبيت الآن" else "Install Now"
                        else -> if (isAr) "تحديث الآن" else "Update Now"
                    },
                    color = Color.White
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !downloading
            ) {
                Text(if (isAr) "لاحقاً" else "Later")
            }
        }
    )
}
