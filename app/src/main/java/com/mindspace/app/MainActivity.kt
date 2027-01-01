package com.mindspace.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.mindspace.app.ai.GeminiStream
import com.mindspace.app.backup.BackupSchedule
import com.mindspace.app.data.*
import kotlinx.coroutines.launch
import java.util.UUID

private val Black = Color(0xFF080808)
private val Panel = Color(0xFF191919)
private val White = Color(0xFFF5F5F5)
private val Grey = Color(0xFFAAAAAA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = MindDatabase.get(this).dao()
        BackupSchedule.enable(this)
        val prefs = getSharedPreferences("mind_settings", MODE_PRIVATE)
        setContent {
            var tab by remember { mutableStateOf("Notes") }
            var notes by remember { mutableStateOf(emptyList<Note>()) }
            var chats by remember { mutableStateOf(emptyList<Chat>()) }
            var activeChat by remember { mutableStateOf<String?>(null) }
            var messages by remember { mutableStateOf(emptyList<ChatMessage>()) }
            var title by remember { mutableStateOf("") }
            var body by remember { mutableStateOf("") }
            var prompt by remember { mutableStateOf("") }
            var answer by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions") ?: "") }
            var model by remember { mutableStateOf(prefs.getString("model", "gemini-helium") ?: "") }
            var apiKey by remember { mutableStateOf(prefs.getString("apiKey", "") ?: "") }

            LaunchedEffect(Unit) {
                launch { dao.notes().collect { notes = it } }
                launch { dao.chats().collect { chats = it } }
            }
            LaunchedEffect(activeChat) {
                val id = activeChat
                if (id != null) dao.messages(id).collect { messages = it } else messages = emptyList()
            }

            MaterialTheme(colorScheme = darkColorScheme(primary = White, background = Black, surface = Panel, onSurface = White)) {
                Scaffold(containerColor = Black, bottomBar = {
                    NavigationBar(containerColor = Panel) {
                        listOf("Notes", "AI", "History", "Settings").forEach { item ->
                            NavigationBarItem(selected = tab == item, onClick = { tab = item },
                                icon = {}, label = { Text(item) })
                        }
                    }
                }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                        Text("MIND", style = MaterialTheme.typography.headlineMedium, color = White)
                        Text("Your knowledge, connected.", color = Grey)
                        Spacer(Modifier.height(14.dp))
                        when (tab) {
                            "Notes" -> {
                                var category by remember { mutableStateOf("Ideas") }
                                OutlinedTextField(title, { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(body, { body = it }, label = { Text("Note / idea") }, modifier = Modifier.fillMaxWidth())
                                Button(onClick = {
                                    if (title.isNotBlank() || body.isNotBlank()) {
                                        lifecycleScope.launch {
                                            dao.saveNote(Note(UUID.randomUUID().toString(), title.ifBlank { "Untitled" }, body, category))
                                            title = ""; body = ""
                                        }
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text("Save note") }
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(notes, key = { it.id }) { note ->
                                        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(note.title, color = White, style = MaterialTheme.typography.titleMedium)
                                                Text(note.body, color = Grey)
                                                TextButton(onClick = { lifecycleScope.launch { dao.deleteNote(note.id) } }) { Text("Delete") }
                                            }
                                        }
                                    }
                                }
                            }
                            "AI" -> {
                                OutlinedTextField(prompt, { prompt = it }, label = { Text("Ask MIND") }, modifier = Modifier.fillMaxWidth())
                                Button(enabled = !busy && prompt.isNotBlank(), onClick = {
                                    busy = true; answer = ""
                                    lifecycleScope.launch {
                                        val chatId = activeChat ?: UUID.randomUUID().toString().also {
                                            activeChat = it
                                            dao.saveChat(Chat(it, prompt.take(48).ifBlank { "New conversation" }))
                                        }
                                        dao.saveMessage(ChatMessage(UUID.randomUUID().toString(), chatId, "user", prompt))
                                        val question = prompt
                                        prompt = ""
                                        try {
                                            val context = notes.take(12).joinToString("\n") { "${it.title}: ${it.body.take(300)}" }
                                            val system = "You are MIND, a practical knowledge assistant. Use this saved context when relevant. Clearly label suggestions.\n$context"
                                            val full = GeminiStream().ask(endpoint, apiKey, model, system, question) { delta ->
                                                answer += delta
                                            }
                                            dao.saveMessage(ChatMessage(UUID.randomUUID().toString(), chatId, "assistant", full))
                                            dao.touchChat(chatId, System.currentTimeMillis())
                                        } catch (e: Exception) {
                                            answer = "Request failed: ${e.message}"
                                        } finally { busy = false }
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Thinking…" else "Ask MIND") }
                                if (answer.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                    Text(answer, Modifier.padding(14.dp), color = White)
                                }
                                Text("Gemini uses the internet. Notes remain on this phone.", color = Grey)
                            }
                            "History" -> {
                                LazyColumn {
                                    items(chats, key = { it.id }) { chat ->
                                        TextButton(onClick = { activeChat = chat.id; tab = "AI" }, modifier = Modifier.fillMaxWidth()) {
                                            Text(chat.title, color = White)
                                        }
                                    }
                                }
                            }
                            "Settings" -> {
                                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Gemini endpoint") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("Gemini API key") }, modifier = Modifier.fillMaxWidth())
                                Button(onClick = {
                                    prefs.edit().putString("endpoint", endpoint).putString("model", model).putString("apiKey", apiKey).apply()
                                }, modifier = Modifier.fillMaxWidth()) { Text("Save AI settings") }
                                Text("Weekly backup is scheduled. Connect Google Drive OAuth before uploads can run.", color = Grey)
                            }
                        }
                    }
                }
            }
        }
    }
}
