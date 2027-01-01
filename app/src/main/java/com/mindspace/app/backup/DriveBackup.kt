package com.mindspace.app.backup

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.GoogleAuthUtil
import com.mindspace.app.data.MindDatabase
import com.mindspace.app.data.MindEntry
import com.mindspace.app.data.Conversation
import com.mindspace.app.data.ChatMessage
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

object DriveBackup {
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val BASE = "https://www.googleapis.com/drive/v3/files"

    suspend fun accessToken(context: Context, account: GoogleSignInAccount): String =
        withContext(Dispatchers.IO) {
            val androidAccount: Account = account.account ?: error("Google account is unavailable.")
            GoogleAuthUtil.getToken(context, androidAccount, "oauth2:$SCOPE")
        }

    suspend fun backup(context: Context, token: String): String = withContext(Dispatchers.IO) {
        val dao = MindDatabase.get(context).dao()
        val snapshot = JSONObject()
            .put("formatVersion", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("entries", JSONArray().apply {
                dao.allEntries().forEach { e ->
                    put(JSONObject()
                        .put("id", e.id).put("title", e.title).put("body", e.body)
                        .put("kind", e.kind).put("category", e.category)
                        .put("status", e.status).put("createdAt", e.createdAt))
                }
            })
            .put("conversations", JSONArray().apply {
                dao.allConversations().forEach { c ->
                    put(JSONObject()
                        .put("id", c.id).put("title", c.title)
                        .put("createdAt", c.createdAt).put("updatedAt", c.updatedAt))
                }
            })
            .put("messages", JSONArray().apply {
                dao.allMessages().forEach { m ->
                    put(JSONObject()
                        .put("id", m.id).put("conversationId", m.conversationId)
                        .put("role", m.role).put("content", m.content).put("createdAt", m.createdAt))
                }
            })

        val fileName = "mind-backup-${System.currentTimeMillis()}.json"
        val boundary = "mind_${UUID.randomUUID()}"
        val metadata = JSONObject()
            .put("name", fileName)
            .put("mimeType", "application/json")
            .put("parents", JSONArray().put("appDataFolder"))

        val body = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(snapshot.toString())
            append("\r\n--$boundary--")
        }

        val uploadUrl = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
        val upload = (uploadUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        val created = try {
            upload.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = upload.responseCode
            val response = (if (code in 200..299) upload.inputStream else upload.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Drive upload failed ($code): ${response.take(500)}")
            JSONObject(response).optString("id")
        } finally {
            upload.disconnect()
        }

        trimToFour(token)
        created.ifBlank { fileName }
    }

    suspend fun restoreLatest(context: Context, token: String): String = withContext(Dispatchers.IO) {
        val files = listBackups(token)
        if (files.length() == 0) error("No MIND backup was found in this Google Drive account.")
        val newest = files.getJSONObject(0)
        val id = newest.getString("id")

        val connection = (URL("$BASE/${encode(id)}?alt=media").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        val json = try {
            val code = connection.responseCode
            val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Drive restore failed ($code): ${response.take(500)}")
            JSONObject(response)
        } finally {
            connection.disconnect()
        }

        val entries = mutableListOf<MindEntry>()
        val entryArray = json.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until entryArray.length()) {
            val e = entryArray.getJSONObject(i)
            entries += MindEntry(
                id = e.optString("id", UUID.randomUUID().toString()),
                title = e.optString("title", "Untitled"),
                body = e.optString("body"),
                kind = e.optString("kind", "Idea"),
                category = e.optString("category", "Technology"),
                status = e.optString("status", "Exploring"),
                createdAt = e.optLong("createdAt", System.currentTimeMillis())
            )
        }

        val conversations = mutableListOf<Conversation>()
        val conversationArray = json.optJSONArray("conversations") ?: JSONArray()
        for (i in 0 until conversationArray.length()) {
            val c = conversationArray.getJSONObject(i)
            conversations += Conversation(
                id = c.optString("id", UUID.randomUUID().toString()),
                title = c.optString("title", "Conversation"),
                createdAt = c.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = c.optLong("updatedAt", System.currentTimeMillis())
            )
        }

        val messages = mutableListOf<ChatMessage>()
        val messageArray = json.optJSONArray("messages") ?: JSONArray()
        for (i in 0 until messageArray.length()) {
            val m = messageArray.getJSONObject(i)
            messages += ChatMessage(
                id = m.optString("id", UUID.randomUUID().toString()),
                conversationId = m.optString("conversationId"),
                role = m.optString("role", "user"),
                content = m.optString("content"),
                createdAt = m.optLong("createdAt", System.currentTimeMillis())
            )
        }

        val database = MindDatabase.get(context)
        database.withTransaction {
            val dao = database.dao()
            dao.clearMessages()
            dao.clearConversations()
            dao.clearEntries()
            dao.saveEntries(entries)
            conversations.forEach { dao.saveConversation(it) }
            dao.saveMessages(messages)
        }
        "Restored ${entries.size} items and ${conversations.size} AI conversations."
    }

    private fun trimToFour(token: String) {
        val files = listBackupsBlocking(token)
        for (i in 4 until files.length()) {
            val id = files.getJSONObject(i).optString("id")
            if (id.isNotBlank()) {
                val connection = (URL("$BASE/${encode(id)}").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("Authorization", "Bearer $token")
                }
                try { connection.responseCode } finally { connection.disconnect() }
            }
        }
    }

    private fun listBackups(token: String): JSONArray = listBackupsBlocking(token)

    private fun listBackupsBlocking(token: String): JSONArray {
        val query = "name contains 'mind-backup-' and 'appDataFolder' in parents and trashed=false"
        val url = "$BASE?q=${encode(query)}&spaces=appDataFolder&orderBy=createdTime%20desc&pageSize=100&fields=files(id,name,createdTime)"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = connection.responseCode
            val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("Drive list failed ($code): ${response.take(400)}")
            return JSONObject(response).optJSONArray("files") ?: JSONArray()
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())
}
