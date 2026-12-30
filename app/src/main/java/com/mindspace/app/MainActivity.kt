package com.mindspace.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class Entry(val id: Long, val title: String, val body: String, val kind: String, val created: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty() else ""
        setContent { MindspaceApp(shared) }
    }
}

private val Ink = Color(0xFF000000)
private val Violet = Color(0xFF000000)
private val Paper = Color(0xFFFFFFFF)
private val SoftGray = Color(0xFFF1F1F1)

@Composable
fun MindspaceApp(sharedText: String) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mindspace", 0) }
    var entries by remember { mutableStateOf(loadEntries(prefs)) }
    var tab by remember { mutableStateOf("Home") }
    var draft by remember { mutableStateOf(sharedText) }
    var title by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Explore") }
    var answer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "") }
    var apiKey by remember { mutableStateOf(prefs.getString("apiKey", "") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }

    fun save() {
        prefs.edit().putString("entries", JSONArray().apply {
            entries.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("kind", it.kind).put("created", it.created)) }
        }.toString()).apply()
    }
    fun addEntry(kind: String, text: String, heading: String = "") {
        if (text.isBlank()) return
        val item = Entry(System.currentTimeMillis(), heading.ifBlank { text.take(48) }, text, kind, System.currentTimeMillis())
        entries = listOf(item) + entries
        save()
        draft = ""; title = ""
    }

    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color.Black, onPrimary = Color.White,
        secondary = Color.Black, onSecondary = Color.White,
        background = Color.White, onBackground = Color.Black,
        surface = Color.White, onSurface = Color.Black,
        surfaceVariant = Color(0xFFF1F1F1), onSurfaceVariant = Color.Black
    )) {
        Scaffold(
            containerColor = Paper,
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    listOf("Home", "Inbox", "Map", "Think", "Settings").forEach { item ->
                        NavigationBarItem(selected = tab == item, onClick = { tab = item },
                            icon = { Icon(when(item) { "Inbox" -> Icons.Default.VideoLibrary; "Think" -> Icons.Default.AutoAwesome; "Map" -> Icons.Default.Search; "Settings" -> Icons.Default.Settings; else -> Icons.Default.Lightbulb }, null) },
                            label = { Text(item) })
                    }
                }
            }
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 18.dp)) {
                Spacer(Modifier.height(18.dp))
                Text("MINDSPACE", style = MaterialTheme.typography.labelLarge, color = Violet, fontWeight = FontWeight.Bold)
                when(tab) {
                    "Home" -> {
                        Text("Make room for ideas.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
                        Text("A quiet place to collect, connect and think.", color = Color.Gray)
                        Spacer(Modifier.height(18.dp))
                        PromptCard()
                        Spacer(Modifier.height(18.dp))
                        Text("Quick capture", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (optional)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = draft, onValueChange = { draft = it }, label = { Text("Write a thought or paste a YouTube link") }, modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp))
                        Button(onClick = { addEntry(if (draft.contains("youtube.com") || draft.contains("youtu.be")) "YouTube" else "Note", draft, title) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Save to my space")
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Recent thoughts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        EntryList(entries.take(4), onDelete = { entries = entries.filterNot { e -> e.id == it }; save() })
                    }
                    "Inbox" -> {
                        Text("Your inbox", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Links and thoughts you want to revisit.")
                        Spacer(Modifier.height(12.dp))
                        EntryList(entries, onDelete = { entries = entries.filterNot { e -> e.id == it }; save() })
                    }
                    "Map" -> {
                        MindMap(entries)
                    }
                    "Think" -> {
                        Text("Think it through", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Choose a lens, then give an idea room to move.")
                        Spacer(Modifier.height(12.dp))
                        var prompt by remember { mutableStateOf("") }
                        OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("What are you thinking about?") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
                        listOf("Explore", "Challenge", "Connect", "Plan").forEach { m ->
                            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                        }
                        Button(enabled = !busy && prompt.isNotBlank(), onClick = {
                            busy = true; answer = "Thinking…"
                            thread {
                                val result = askAI(endpoint, apiKey, model, mode, prompt)
                                android.os.Handler(context.mainLooper).post { answer = result; busy = false }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Working…" else "Think with AI") }
                        if (answer.isNotBlank()) Card(Modifier.fillMaxWidth()) { Text(answer, Modifier.padding(16.dp)) }
                    }
                    "Settings" -> {
                        Text("AI settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Your endpoint and key are stored on this device. Never share your key.")
                        OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Chat completions URL") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API key") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { prefs.edit().putString("endpoint", endpoint).putString("model", model).putString("apiKey", apiKey).apply() }) { Text("Save settings") }
                    }
                }
            }
        }
    }
}


@Composable
private fun MindMap(entries: List<Entry>) {
    val nodes = entries.take(6)
    Column(Modifier.fillMaxSize()) {
        Text("Your mind map", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Your saved notes and links appear as connected ideas.", color = Color.DarkGray)
        Spacer(Modifier.height(12.dp))
        if (nodes.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = SoftGray), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text("Your map starts with a thought.", fontWeight = FontWeight.Bold)
                    Text("Save a note or YouTube link from Home. It will appear here.")
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth().height(340.dp)) {
                val w = constraints.maxWidth.toFloat()
                val h = constraints.maxHeight.toFloat()
                val center = Offset(w / 2f, h / 2f)
                val positions = nodes.indices.map { i ->
                    val angle = (2.0 * Math.PI * i / nodes.size) - Math.PI / 2.0
                    Offset(
                        (w / 2f + (w * 0.34f) * kotlin.math.cos(angle)).toFloat(),
                        (h / 2f + (h * 0.34f) * kotlin.math.sin(angle)).toFloat()
                    )
                }
                Canvas(Modifier.fillMaxSize()) {
                    positions.forEach { p ->
                        drawLine(Color.DarkGray, center, p, strokeWidth = 2.dp.toPx())
                        drawCircle(Color.Black, radius = 4.dp.toPx(), center = p)
                    }
                    drawCircle(Color.Black, radius = 7.dp.toPx(), center = center)
                }
                Card(
                    modifier = Modifier.offset(x = (maxWidth / 2) - 62.dp, y = (maxHeight / 2) - 24.dp).width(124.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Black),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text("MINDSPACE", Modifier.padding(12.dp), color = Color.White, fontWeight = FontWeight.Bold)
                }
                nodes.forEachIndexed { i, entry ->
                    val p = positions[i]
                    val x = (p.x / w * maxWidth.value).dp - 58.dp
                    val y = (p.y / h * maxHeight.value).dp - 25.dp
                    Card(
                        modifier = Modifier.offset(x = x.coerceIn(0.dp, maxWidth - 116.dp), y = y.coerceIn(0.dp, maxHeight - 54.dp)).width(116.dp),
                        colors = CardDefaults.cardColors(containerColor = SoftGray),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.padding(8.dp)) {
                            Text(entry.kind, style = MaterialTheme.typography.labelSmall, color = Color.DarkGray)
                            Text(entry.title, maxLines = 2, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptCard() {
    val prompts = listOf("What idea deserves ten more minutes of your attention?", "Which two things you learned recently might connect?", "What would you explore if failure were useful data?")
    val day = remember { java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR) }
    Card(colors = CardDefaults.cardColors(containerColor = Color.Black), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("TODAY'S THINKING PROMPT", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Text(prompts[day % prompts.size], color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EntryList(entries: List<Entry>, onDelete: (Long) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(entries, key = { it.id }) { entry ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.kind.uppercase(), color = Violet, style = MaterialTheme.typography.labelSmall)
                        Text("Remove", color = Color.Gray, modifier = Modifier.clickable { onDelete(entry.id) })
                    }
                    Text(entry.title, fontWeight = FontWeight.Bold)
                    Text(entry.body, maxLines = 4, color = Color.DarkGray)
                }
            }
        }
    }
}

private fun loadEntries(prefs: android.content.SharedPreferences): List<Entry> = try {
    val a = JSONArray(prefs.getString("entries", "[]"))
    (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getLong("id"), it.getString("title"), it.getString("body"), it.getString("kind"), it.getLong("created")) } }
} catch (_: Exception) { emptyList() }

private fun askAI(endpoint: String, key: String, model: String, mode: String, prompt: String): String {
    if (key.isBlank()) return "Add your API key in Settings first."
    return try {
        val instruction = when(mode) {
            "Challenge" -> "Challenge assumptions, identify weaknesses and offer counterarguments."
            "Connect" -> "Find surprising connections, analogies and related concepts."
            "Plan" -> "Turn this into a practical step-by-step plan with milestones."
            else -> "Explore this idea deeply, ask useful questions and expand possibilities."
        }
        val payload = JSONObject().put("model", model).put("messages", JSONArray()
            .put(JSONObject().put("role", "system").put("content", instruction))
            .put(JSONObject().put("role", "user").put("content", prompt)))
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20000; readTimeout = 30000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        if (conn.responseCode !in 200..299) "AI request failed (${conn.responseCode}): $response"
        else JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    } catch (e: Exception) { "Could not reach the AI service: ${e.message}" }
}
