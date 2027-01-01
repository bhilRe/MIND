package com.mindspace.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class GeminiStream {
    suspend fun ask(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        onDelta: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        require(endpoint.startsWith("https://")) { "Use a secure HTTPS endpoint." }
        require(apiKey.isNotBlank()) { "Add your Gemini API key in Settings." }
        require(model.isNotBlank()) { "Enter a model name in Settings." }

        val payload = JSONObject()
            .put("model", model)
            .put("stream", true)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
            )

        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        try {
            connection.outputStream.use {
                it.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                val errorText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("AI request failed ($code): ${errorText.take(700)}")
            }

            val answer = StringBuilder()
            connection.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val chunk = try {
                        val choices = JSONObject(data).optJSONArray("choices")
                        val delta = choices?.optJSONObject(0)?.optJSONObject("delta")
                        delta?.optString("content").orEmpty()
                    } catch (_: Exception) {
                        ""
                    }

                    if (chunk.isNotEmpty()) {
                        answer.append(chunk)
                        withContext(Dispatchers.Main) { onDelta(chunk) }
                    }
                }
            }

            answer.toString()
        } finally {
            connection.disconnect()
        }
    }
}
