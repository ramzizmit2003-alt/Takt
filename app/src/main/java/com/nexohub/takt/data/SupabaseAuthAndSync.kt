package com.nexohub.takt.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SupabaseSession(
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val expiresAtMs: Long = 0L,
    val lastSyncAtMs: Long = 0L,
    val autoSync: Boolean = true
) {
    val isSignedIn: Boolean get() = userId.isNotBlank() && email.isNotBlank()
}

data class InboxTaskItem(
    val id: String,
    val sourceApp: String = "ember",
    val title: String,
    val quadrant: String = "DO_FIRST",
    val priority: String = "NONE",
    val tags: List<String> = emptyList(),
    val createdAt: String = ""
)

sealed class CloudResult<out T> {
    data class Ok<T>(val value: T) : CloudResult<T>()
    data class Err(val message: String) : CloudResult<Nothing>()
}

class SupabaseAuthAndSync(private val context: Context) {

    companion object {
        const val SUPABASE_URL = "https://gadqkjvyzoazrcxplasy.supabase.co"
        const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_6zsD6ywEsuWKFeFTg2PSEg__lchADCX"
        const val REDIRECT_URI = "com.nexohub.takt://auth/callback"
        private const val TABLE = "takt_backups"
        private const val INBOX_TABLE = "takt_inbox"
        private const val PREFS_NAME = "takt_supabase_auth"

        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_EXPIRES = "expires_at_ms"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_NAME = "display_name"
        private const val KEY_LAST_SYNC = "last_sync_at_ms"
        private const val KEY_LAST_REMOTE_UPDATED_AT = "last_remote_updated_at"
        private const val KEY_AUTO_SYNC = "auto_sync"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSession(): SupabaseSession {
        return SupabaseSession(
            userId = prefs.getString(KEY_USER_ID, "") ?: "",
            email = prefs.getString(KEY_EMAIL, "") ?: "",
            displayName = prefs.getString(KEY_NAME, "") ?: "",
            expiresAtMs = prefs.getLong(KEY_EXPIRES, 0L),
            lastSyncAtMs = prefs.getLong(KEY_LAST_SYNC, 0L),
            autoSync = prefs.getBoolean(KEY_AUTO_SYNC, true)
        )
    }

    fun setAutoSync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun buildGoogleSignInUrl(): String {
        val encodedRedirect = URLEncoder.encode(REDIRECT_URI, "UTF-8")
        return "$SUPABASE_URL/auth/v1/authorize?provider=google&redirect_to=$encodedRedirect"
    }

    fun launchGoogleSignIn(activityContext: Context): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildGoogleSignInUrl())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(intent)
        }.isSuccess
    }

    suspend fun handleAuthCallback(uri: Uri): CloudResult<SupabaseSession> = withContext(Dispatchers.IO) {
        val params = linkedMapOf<String, String>()
        uri.fragment?.let { parseQueryParams(it, params) }
        uri.query?.let { parseQueryParams(it, params) }

        val err = params["error_description"] ?: params["error"]
        if (!err.isNullOrBlank()) {
            return@withContext CloudResult.Err(err)
        }

        val accessToken = params["access_token"].orEmpty()
        val refreshToken = params["refresh_token"].orEmpty()
        val expiresInSec = params["expires_in"]?.toLongOrNull() ?: 3600L

        if (accessToken.isBlank()) {
            return@withContext CloudResult.Err("Missing access token in sign-in response")
        }

        val expiresAtMs = System.currentTimeMillis() + (expiresInSec * 1000L)
        when (val userRes = fetchUser(accessToken)) {
            is CloudResult.Ok -> {
                val (userId, email, name) = userRes.value
                prefs.edit()
                    .putString(KEY_ACCESS, accessToken)
                    .putString(KEY_REFRESH, refreshToken)
                    .putLong(KEY_EXPIRES, expiresAtMs)
                    .putString(KEY_USER_ID, userId)
                    .putString(KEY_EMAIL, email)
                    .putString(KEY_NAME, name)
                    .apply()
                CloudResult.Ok(loadSession())
            }
            is CloudResult.Err -> CloudResult.Err(userRes.message)
        }
    }

    suspend fun uploadBackup(jsonPayload: String): CloudResult<Long> = withContext(Dispatchers.IO) {
        val tokenRes = ensureValidAccessToken()
        val accessToken = when (tokenRes) {
            is CloudResult.Ok -> tokenRes.value
            is CloudResult.Err -> return@withContext CloudResult.Err(tokenRes.message)
        }
        val userId = prefs.getString(KEY_USER_ID, "").orEmpty()
        if (userId.isBlank()) return@withContext CloudResult.Err("Not signed in")

        runCatching {
            val dataObj = JSONObject(jsonPayload)
            val uploadedIso = nowIsoUtc()
            val body = JSONObject().apply {
                put("user_id", userId)
                put("data", dataObj)
                put("updated_at", uploadedIso)
            }
            val url = URL("$SUPABASE_URL/rest/v1/$TABLE?on_conflict=user_id")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code in 200..299) {
                val ts = System.currentTimeMillis()
                prefs.edit()
                    .putLong(KEY_LAST_SYNC, ts)
                    .putString(KEY_LAST_REMOTE_UPDATED_AT, uploadedIso)
                    .apply()
                conn.disconnect()
                CloudResult.Ok(ts)
            } else {
                val errBody = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                conn.disconnect()
                CloudResult.Err("HTTP $code: ${errBody.take(180)}")
            }
        }.getOrElse { e -> CloudResult.Err(e.message ?: "Upload failed") }
    }


    fun getLastRemoteUpdatedAt(): String =
        prefs.getString(KEY_LAST_REMOTE_UPDATED_AT, "").orEmpty()

    suspend fun fetchBackupUpdatedAt(): CloudResult<String?> = withContext(Dispatchers.IO) {
        val tokenRes = ensureValidAccessToken()
        val accessToken = when (tokenRes) {
            is CloudResult.Ok -> tokenRes.value
            is CloudResult.Err -> return@withContext CloudResult.Err(tokenRes.message)
        }
        val userId = prefs.getString(KEY_USER_ID, "").orEmpty()
        if (userId.isBlank()) return@withContext CloudResult.Err("Not signed in")

        runCatching {
            val encodedId = URLEncoder.encode(userId, "UTF-8")
            val url = URL("$SUPABASE_URL/rest/v1/$TABLE?user_id=eq.$encodedId&select=updated_at&limit=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching { stream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return@runCatching CloudResult.Err("HTTP $code: ${text.take(180)}")
            }
            val arr = JSONArray(text)
            if (arr.length() == 0) return@runCatching CloudResult.Ok(null)
            val updatedAt = arr.getJSONObject(0).optString("updated_at", "").trim()
            CloudResult.Ok(updatedAt.ifBlank { null })
        }.getOrElse { e -> CloudResult.Err(e.message ?: "Check failed") }
    }

    suspend fun downloadBackup(): CloudResult<Pair<String, String>?> = withContext(Dispatchers.IO) {
        val tokenRes = ensureValidAccessToken()
        val accessToken = when (tokenRes) {
            is CloudResult.Ok -> tokenRes.value
            is CloudResult.Err -> return@withContext CloudResult.Err(tokenRes.message)
        }
        val userId = prefs.getString(KEY_USER_ID, "").orEmpty()
        if (userId.isBlank()) return@withContext CloudResult.Err("Not signed in")

        runCatching {
            val encodedId = URLEncoder.encode(userId, "UTF-8")
            val url = URL("$SUPABASE_URL/rest/v1/$TABLE?user_id=eq.$encodedId&select=data,updated_at&limit=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching { stream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@runCatching CloudResult.Err("HTTP $code: ${text.take(180)}")
            }
            val arr = JSONArray(text)
            if (arr.length() == 0) {
                return@runCatching CloudResult.Ok(null)
            }
            val row = arr.getJSONObject(0)
            val dataObj = row.optJSONObject("data") ?: return@runCatching CloudResult.Ok(null)
            val updatedAt = row.optString("updated_at", "")
            val ed = prefs.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            if (updatedAt.isNotBlank()) ed.putString(KEY_LAST_REMOTE_UPDATED_AT, updatedAt)
            ed.apply()
            CloudResult.Ok(dataObj.toString() to updatedAt)
        }.getOrElse { e -> CloudResult.Err(e.message ?: "Download failed") }
    }

    suspend fun fetchPendingInboxTasks(): CloudResult<List<InboxTaskItem>> = withContext(Dispatchers.IO) {
        val tokenRes = ensureValidAccessToken()
        val accessToken = when (tokenRes) {
            is CloudResult.Ok -> tokenRes.value
            is CloudResult.Err -> return@withContext CloudResult.Err(tokenRes.message)
        }
        val userId = prefs.getString(KEY_USER_ID, "").orEmpty()
        if (userId.isBlank()) return@withContext CloudResult.Err("Not signed in")

        runCatching {
            val encodedId = URLEncoder.encode(userId, "UTF-8")
            val url = URL("$SUPABASE_URL/rest/v1/$INBOX_TABLE?user_id=eq.$encodedId&status=eq.pending&order=created_at.asc")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching { stream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@runCatching CloudResult.Err("HTTP $code: ${text.take(180)}")
            }
            val arr = JSONArray(text)
            val result = mutableListOf<InboxTaskItem>()
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val id = row.optString("id", "").trim()
                val title = row.optString("title", "").trim()
                if (id.isBlank() || title.isBlank()) continue
                val sourceApp = row.optString("source_app", "ember").trim().ifBlank { "ember" }
                val quadrant = row.optString("quadrant", "DO_FIRST").trim().uppercase(Locale.US)
                val priority = row.optString("priority", "NONE").trim().uppercase(Locale.US)
                val tagsList = mutableListOf<String>()
                val tagsArr = row.optJSONArray("tags")
                if (tagsArr != null) {
                    for (t in 0 until tagsArr.length()) {
                        val tag = tagsArr.optString(t, "").trim().removePrefix("#")
                        if (tag.isNotBlank()) tagsList.add(tag)
                    }
                }
                val createdAt = row.optString("created_at", "")
                result.add(
                    InboxTaskItem(
                        id = id,
                        sourceApp = sourceApp,
                        title = title,
                        quadrant = quadrant,
                        priority = priority,
                        tags = tagsList.distinct(),
                        createdAt = createdAt
                    )
                )
            }
            CloudResult.Ok(result)
        }.getOrElse { e -> CloudResult.Err(e.message ?: "Inbox fetch failed") }
    }

    suspend fun markInboxTaskImported(inboxId: String): CloudResult<Unit> = withContext(Dispatchers.IO) {
        val tokenRes = ensureValidAccessToken()
        val accessToken = when (tokenRes) {
            is CloudResult.Ok -> tokenRes.value
            is CloudResult.Err -> return@withContext CloudResult.Err(tokenRes.message)
        }
        if (inboxId.isBlank()) return@withContext CloudResult.Err("Empty inbox id")

        runCatching {
            val encodedId = URLEncoder.encode(inboxId, "UTF-8")
            val url = URL("$SUPABASE_URL/rest/v1/$INBOX_TABLE?id=eq.$encodedId")
            val body = JSONObject().apply {
                put("status", "imported")
                put("imported_at", nowIsoUtc())
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "return=minimal")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code in 200..299) {
                conn.disconnect()
                CloudResult.Ok(Unit)
            } else {
                val errBody = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                conn.disconnect()
                CloudResult.Err("HTTP $code: ${errBody.take(180)}")
            }
        }.getOrElse { e -> CloudResult.Err(e.message ?: "Inbox mark failed") }
    }

    suspend fun signOut(): CloudResult<Unit> = withContext(Dispatchers.IO) {
        val token = prefs.getString(KEY_ACCESS, "").orEmpty()
        if (token.isNotBlank()) {
            runCatching {
                val url = URL("$SUPABASE_URL/auth/v1/logout")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                    setRequestProperty("Authorization", "Bearer $token")
                }
                conn.responseCode
                conn.disconnect()
            }
        }
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_EXPIRES)
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_NAME)
            .apply()
        CloudResult.Ok(Unit)
    }

    private suspend fun ensureValidAccessToken(): CloudResult<String> = withContext(Dispatchers.IO) {
        val currentToken = prefs.getString(KEY_ACCESS, "").orEmpty()
        val expiresAt = prefs.getLong(KEY_EXPIRES, 0L)
        val refreshToken = prefs.getString(KEY_REFRESH, "").orEmpty()

        if (currentToken.isNotBlank() && System.currentTimeMillis() < expiresAt - 60_000L) {
            return@withContext CloudResult.Ok(currentToken)
        }
        if (refreshToken.isBlank()) {
            return@withContext CloudResult.Err("Session expired — please sign in again")
        }

        runCatching {
            val url = URL("$SUPABASE_URL/auth/v1/token?grant_type=refresh_token")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().put("refresh_token", refreshToken).toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching { stream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@runCatching CloudResult.Err("Session refresh failed ($code)")
            }
            val obj = JSONObject(text)
            val newAccess = obj.optString("access_token", "")
            val newRefresh = obj.optString("refresh_token", refreshToken)
            val expiresInSec = obj.optLong("expires_in", 3600L)
            if (newAccess.isBlank()) {
                return@runCatching CloudResult.Err("Empty refreshed token")
            }
            val newExpires = System.currentTimeMillis() + (expiresInSec * 1000L)
            prefs.edit()
                .putString(KEY_ACCESS, newAccess)
                .putString(KEY_REFRESH, newRefresh)
                .putLong(KEY_EXPIRES, newExpires)
                .apply()
            CloudResult.Ok(newAccess)
        }.getOrElse { e -> CloudResult.Err(e.message ?: "Refresh error") }
    }

    private fun fetchUser(accessToken: String): CloudResult<Triple<String, String, String>> {
        return runCatching {
            val url = URL("$SUPABASE_URL/auth/v1/user")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = runCatching { stream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return@runCatching CloudResult.Err("User fetch failed ($code)")
            }
            val obj = JSONObject(text)
            val id = obj.optString("id", "")
            val email = obj.optString("email", "")
            val meta = obj.optJSONObject("user_metadata")
            val name = meta?.optString("full_name", "")?.takeIf { it.isNotBlank() }
                ?: meta?.optString("name", "")?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@")
            if (id.isBlank()) {
                CloudResult.Err("Missing user id")
            } else {
                CloudResult.Ok(Triple(id, email, name))
            }
        }.getOrElse { e -> CloudResult.Err(e.message ?: "User fetch error") }
    }

    private fun parseQueryParams(raw: String, out: MutableMap<String, String>) {
        raw.split("&").forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault(pair.substring(0, idx))
                val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault(pair.substring(idx + 1))
                out[k] = v
            }
        }
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
