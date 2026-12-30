package com.mindspace.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.sin

private const val PREFS = "mind_v1"
private val Bg = Color(0xFF080808)
private val Surface = Color(0xFF171717)
private val Surface2 = Color(0xFF222222)
private val White = Color(0xFFF5F5F5)
private val Muted = Color(0xFFAAAAAA)

private data class Entry(
    val id: String,
    val title: String,
    val body: String,
    val kind: String,
    val category: String,
    val status: String = "Exploring",
    val created: Long = System.currentTimeMillis()
)

private val categories = listOf("Technology", "Business", "Human sciences", "Philosophy", "Practical skills", "Cooking")

private fun starterEntries(): List<Entry> {
    val rows = listOf(
        Entry("k1","Computer Engineering","Computer engineering and digital systems.","Concept","Technology","Applied"),
        Entry("k2","Electronics","Hands-on electronics, testing, components and personal projects.","Concept","Technology","Applied"),
        Entry("k3","Arduino Uno","Microcontroller platform used in electronics projects.","Concept","Technology","Applied"),
        Entry("k4","ESP32","Microcontroller and Bluetooth-capable embedded projects.","Concept","Technology","Applied"),
        Entry("k5","ESP8266","Wi-Fi microcontroller projects.","Concept","Technology","Applied"),
        Entry("k6","Raspberry Pi 4","Single-board computer and productivity display integration.","Concept","Technology","Applied"),
        Entry("k7","Raspberry Pi Pico","Microcontroller projects, including Gym Buddy.","Concept","Technology","Applied"),
        Entry("k8","Sensors","Experience with a range of sensors and modules.","Concept","Technology","Applied"),
        Entry("k9","Website development","Built websites and web projects.","Concept","Technology","Applied"),
        Entry("k10","App development","Built apps and connected software to hardware.","Concept","Technology","Applied"),
        Entry("k11","3D design and prototyping","Designed physical enclosures and product shells.","Concept","Technology","Applied"),
        Entry("b1","Business strategies","Business strategy and commercial planning.","Concept","Business","Applied"),
        Entry("b2","Marketing strategies","Marketing strategy and positioning.","Concept","Business","Applied"),
        Entry("b3","Advertising","Advertising and promotion.","Concept","Business","Applied"),
        Entry("b4","Robotics marketing and sales","Work in marketing and sales for a robotics department.","Experience","Business","Applied"),
        Entry("h1","Health design thinking","Human-centred design interests in health contexts.","Concept","Human sciences","Exploring"),
        Entry("h2","Neurology","Learning interest in the nervous system and neurological science.","Concept","Human sciences","Exploring"),
        Entry("h3","Psychology","Learning interest in human behaviour and mental processes.","Concept","Human sciences","Exploring"),
        Entry("h4","Anatomy","Learning interest in the structure of the human body.","Concept","Human sciences","Exploring"),
        Entry("h5","Neuroscience","Learning interest in the brain and nervous system.","Concept","Human sciences","Exploring"),
        Entry("p1","Stoicism","Philosophy and practical reflection.","Concept","Philosophy","Exploring"),
        Entry("p2","Hinduism","Study and exploration of Hindu philosophy and traditions.","Concept","Philosophy","Exploring"),
        Entry("r1","Plumbing","Practical hands-on skill.","Skill","Practical skills","Applied"),
        Entry("r2","Cleaning","Practical hands-on skill.","Skill","Practical skills","Applied"),
        Entry("r3","Furniture refurbishing","Practical repair and restoration skill.","Skill","Practical skills","Applied"),
        Entry("c1","Cooking","Cooking and exploring different cuisines.","Skill","Cooking","Applied"),
        Entry("pr1","Mixtape for Mom","ESP32 music player with SD-card music, Bluetooth earphone connection, physical play/pause/next/previous/volume/power buttons and a 3D-printed enclosure.","Project","Technology","Built"),
        Entry("pr2","Gym Buddy","Raspberry Pi Pico workout rest timer. A clock module supported a two-minute rest period after a set. Included favourite-anime motivational quotes and a 3D-designed outer shell.","Project","Technology","Built"),
        Entry("pr3","Productivity Screen","In progress. App connected to a Raspberry Pi 4 and display. Shows phone screen-time information, a 3D character sitting at a chair while working and sleeping during phone use, and adds books as completed-project reminders. The app tracks Digital Wellbeing-related phone usage, YouTube learning notes and understanding, projects, task timers and project timelines.","Project","Technology","In progress")
    )
    return rows
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty() else ""
        setContent { MindApp(shared, if (shared.isNotBlank()) "Capture" else (intent?.getStringExtra("open_tab") ?: "Home")) }
    }
}

@Composable
private fun MindApp(sharedText: String, initialTab: String) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    LaunchedEffect(Unit) { ThinkingWidget.refresh(context) }
    var entries by remember { mutableStateOf(loadEntries(prefs)) }
    var tab by remember { mutableStateOf(initialTab) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftBody by remember { mutableStateOf(sharedText) }
    var draftKind by remember { mutableStateOf(if (sharedText.contains("youtu.be") || sharedText.contains("youtube.com")) "YouTube" else "Idea") }
    var draftCategory by remember { mutableStateOf("Technology") }
    var aiPrompt by remember { mutableStateOf("") }
    var aiAnswer by remember { mutableStateOf("") }
    var aiMode by remember { mutableStateOf("Connect") }
    var busy by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }
    var apiKey by remember { mutableStateOf(prefs.getString("apiKey", "") ?: "") }
    var filter by remember { mutableStateOf("All") }

    fun persist() {
        prefs.edit().putString("entries", JSONArray().apply { entries.forEach { e -> put(JSONObject().put("id",e.id).put("title",e.title).put("body",e.body).put("kind",e.kind).put("category",e.category).put("status",e.status).put("created",e.created)) } }.toString()).apply()
        ThinkingWidget.refresh(context)
    }
    fun addEntry() {
        if (draftTitle.isBlank() && draftBody.isBlank()) return
        val title = draftTitle.ifBlank { draftBody.lineSequence().first().take(48) }
        val kind = if (draftBody.contains("youtube.com") || draftBody.contains("youtu.be")) "YouTube" else draftKind
        entries = entries + Entry(UUID.randomUUID().toString(), title, draftBody, kind, draftCategory, if (kind == "Project") "In progress" else "Exploring")
        persist(); draftTitle = ""; draftBody = ""
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = White, onPrimary = Bg, secondary = White, background = Bg, onBackground = White, surface = Surface, onSurface = White, surfaceVariant = Surface2, onSurfaceVariant = White)) {
        Scaffold(containerColor = Bg, bottomBar = {
            NavigationBar(containerColor = Color(0xFF111111)) {
                listOf("Home", "Map", "Capture", "AI", "Library").forEach { item ->
                    NavigationBarItem(selected = tab == item, onClick = { tab = item },
                        icon = { Icon(when(item) { "Map" -> Icons.Default.Map; "Capture" -> Icons.Default.Add; "AI" -> Icons.Default.AutoAwesome; "Library" -> Icons.Default.Book; else -> Icons.Default.Map }, null) },
                        label = { Text(item) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("MIND", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge, letterSpacing = 2.sp)
                    IconButton(onClick = { tab = "Settings" }) { Icon(Icons.Default.Settings, "Settings", tint = Muted) }
                }
                when (tab) {
                    "Home" -> HomeScreen(entries, onMap = { tab = "Map" }, onCapture = { tab = "Capture" }, onSelect = { selected = it })
                    "Map" -> MapScreen(entries, filter, { filter = it }, { selected = it })
                    "Capture" -> CaptureScreen(draftTitle, { draftTitle = it }, draftBody, { draftBody = it }, draftKind, { draftKind = it }, draftCategory, { draftCategory = it }, ::addEntry)
                    "AI" -> AiScreen(entries, endpoint, apiKey, model, aiPrompt, { aiPrompt = it }, aiMode, { aiMode = it }, aiAnswer, busy, {
                        busy = true; aiAnswer = "Thinking with your saved knowledge…"
                        val prompt = aiPrompt
                        thread { val result = askAI(endpoint, apiKey, model, aiMode, prompt, entries); android.os.Handler(context.mainLooper).post { aiAnswer = result; busy = false } }
                    }, { tab = "Settings" })
                    "Library" -> LibraryScreen(entries, { selected = it }, { tab = "Capture" })
                    "Settings" -> SettingsScreen(endpoint, { endpoint = it }, model, { model = it }, apiKey, { apiKey = it }, { prefs.edit().putString("endpoint",endpoint).putString("model",model).putString("apiKey",apiKey).apply() })
                }
            }
        }
            selected?.let { entry ->
            Dialog(onDismissRequest = { selected = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                    Column(Modifier.fillMaxHeight().fillMaxWidth(0.92f).background(Surface, RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("NODE DETAILS", color = Muted, style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { selected = null }) { Text("Close") }
                        }
                        Text(entry.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("${entry.kind}  ·  ${entry.category}  ·  ${entry.status}", color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text(entry.body, color = White)
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = { entries = entries.filterNot { it.id == entry.id }; persist(); selected = null }, modifier = Modifier.fillMaxWidth()) { Text("Delete node") }
                    }
                }
            }
        }
    }
}

@Composable private fun HomeScreen(entries: List<Entry>, onMap: () -> Unit, onCapture: () -> Unit, onSelect: (Entry) -> Unit) {
    val projects = entries.filter { it.kind == "Project" }
    val recent = entries.takeLast(4).reversed()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Your knowledge, connected.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Learn · Connect · Think · Create", color = Muted)
        }
        item { Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable { onMap() }) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Map, null); Spacer(Modifier.width(8.dp)); Text("YOUR KNOWLEDGE UNIVERSE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(8.dp)); MiniMap(entries)
                Text("${entries.size} knowledge items · ${projects.size} projects", color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onCapture, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Capture idea") }
            OutlinedButton(onClick = onMap, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Map, null); Spacer(Modifier.width(5.dp)); Text("Explore map") }
        } }
        item { Text("Your projects", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(projects, key = { it.id }) { e -> EntryCard(e, { onSelect(e) }) }
        item { Text("Recently added", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(recent, key = { it.id }) { e -> EntryCard(e, { onSelect(e) }) }
    }
}

@Composable private fun MiniMap(entries: List<Entry>) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(190.dp).background(Color(0xFF0D0D0D), RoundedCornerShape(14.dp))) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); val center = Offset(w/2f,h/2f)
        val points = categories.mapIndexed { i, _ -> val a = (2.0 * Math.PI * i / categories.size) - Math.PI/2; Offset((w/2 + w*.34*cos(a)).toFloat(), (h/2 + h*.34*sin(a)).toFloat()) }
        Canvas(Modifier.fillMaxSize()) {
            points.forEach { p -> drawLine(Color(0xFF777777), center, p, strokeWidth=1.5.dp.toPx()); drawCircle(White, 4.dp.toPx(), p) }
            drawCircle(White, 8.dp.toPx(), center)
        }
        Text("MIND", Modifier.align(Alignment.Center).background(Color(0xFF242424), RoundedCornerShape(8.dp)).padding(horizontal=10.dp, vertical=5.dp), fontWeight=FontWeight.Bold)
        points.forEachIndexed { i, p ->
            val count = entries.count { it.category == categories[i] }
            val x = (p.x/w*maxWidth.value).dp - 43.dp; val y = (p.y/h*maxHeight.value).dp - 16.dp
            Text("${categories[i]} · $count", Modifier.offset(x.coerceIn(0.dp,maxWidth-86.dp), y.coerceIn(0.dp,maxHeight-30.dp)).background(Color(0xFF202020), RoundedCornerShape(7.dp)).padding(horizontal=6.dp,vertical=4.dp), style=MaterialTheme.typography.labelSmall, maxLines=1)
        }
    }
}

@Composable private fun MapScreen(entries: List<Entry>, filter: String, onFilter: (String) -> Unit, onSelect: (Entry) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val positions = remember {
        val state = androidx.compose.runtime.mutableStateMapOf<String, Pair<Float, Float>>()
        categories.forEachIndexed { i, name ->
            val angle = (2.0 * Math.PI * i / categories.size) - Math.PI / 2
            state[name] = Pair((0.5 + 0.32 * cos(angle)).toFloat(), (0.5 + 0.30 * sin(angle)).toFloat())
        }
        try {
            val saved = JSONObject(prefs.getString("map_positions", "{}") ?: "{}")
            categories.forEach { name -> if (saved.has(name)) state[name] = Pair(saved.getJSONArray(name).getDouble(0).toFloat(), saved.getJSONArray(name).getDouble(1).toFloat()) }
        } catch (_: Exception) { }
        state
    }
    fun savePositions() {
        val json = JSONObject()
        positions.forEach { (name, pos) -> json.put(name, JSONArray().put(pos.first).put(pos.second)) }
        prefs.edit().putString("map_positions", json.toString()).apply()
    }
    fun autoArrange() {
        categories.forEachIndexed { i, name ->
            val angle = (2.0 * Math.PI * i / categories.size) - Math.PI / 2
            positions[name] = Pair((0.5 + 0.32 * cos(angle)).toFloat(), (0.5 + 0.30 * sin(angle)).toFloat())
        }
        savePositions()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Knowledge Universe", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Drag clusters to arrange your map.", color = Muted)
            }
            TextButton(onClick = { autoArrange() }) { Text("Auto arrange") }
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(300.dp).background(Color(0xFF0D0D0D), RoundedCornerShape(16.dp))) {
            val w = maxWidth.value; val h = maxHeight.value
            val centerX = w / 2f; val centerY = h / 2f
            Canvas(Modifier.fillMaxSize()) {
                categories.forEach { name ->
                    val pos = positions[name] ?: Pair(.5f,.5f)
                    drawLine(Color(0xFF666666), Offset(centerX.dp.toPx(), centerY.dp.toPx()), Offset(pos.first * size.width, pos.second * size.height), strokeWidth = 1.5.dp.toPx())
                }
                drawCircle(White, 9.dp.toPx(), Offset(centerX.dp.toPx(), centerY.dp.toPx()))
            }
            Text("MIND", Modifier.offset(x = (centerX - 28).dp, y = (centerY - 15).dp).background(Color(0xFF292929), RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 5.dp), fontWeight = FontWeight.Bold)
            categories.forEach { name ->
                val pos = positions[name] ?: Pair(.5f,.5f)
                val count = entries.count { it.category == name }
                Box(Modifier.offset(x = (pos.first * w - 65f).dp, y = (pos.second * h - 22f).dp).width(130.dp).background(Color(0xFF242424), RoundedCornerShape(12.dp)).pointerInput(name, w, h) {
                    detectDragGestures(onDragEnd = { savePositions() }) { change, dragAmount ->
                        change.consume()
                        val old = positions[name] ?: pos
                        val dx = with(density) { dragAmount.x.toDp().value } / w
                        val dy = with(density) { dragAmount.y.toDp().value } / h
                        positions[name] = Pair((old.first + dx).coerceIn(.10f,.90f), (old.second + dy).coerceIn(.12f,.88f))
                    }
                }.clickable { onFilter(name) }.padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(name, color = White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("$count items", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf("All") + categories).forEach { c -> FilterChip(selected = filter == c, onClick = { onFilter(c) }, label = { Text(c, maxLines = 1) }) }
        }
        Spacer(Modifier.height(5.dp))
        val shown = if (filter == "All") entries else entries.filter { it.category == filter }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
            items(shown, key = { it.id }) { e -> EntryCard(e) { onSelect(e) } }
        }
    }
}

@Composable private fun CaptureScreen(title: String, setTitle: (String)->Unit, body: String, setBody: (String)->Unit, kind: String, setKind: (String)->Unit, category: String, setCategory: (String)->Unit, save: ()->Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        item { Text("Quick capture", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Catch the thought now. Organise it later.", color = Muted) }
        item { OutlinedTextField(title, setTitle, label = { Text("Title") }, modifier = Modifier.fillMaxWidth()) }
        item { Text("What are you capturing?", color = Muted) }
        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Idea","Note","Book","YouTube","Project").forEach { FilterChip(selected = kind == it, onClick = { setKind(it) }, label = { Text(it) }) } } }
        item { OutlinedTextField(body, setBody, label = { Text("Link, thought, learning or project details") }, modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp)) }
        item { Text("Subject", color = Muted) }
        item { Column { categories.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { pair.forEach { c -> FilterChip(selected = category == c, onClick = { setCategory(c) }, label = { Text(c) }) } } } } }
        item { Button(onClick = save, modifier = Modifier.fillMaxWidth(), enabled = title.isNotBlank() || body.isNotBlank()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Save to MIND") } }
    }
}

@Composable private fun AiScreen(entries: List<Entry>, endpoint: String, key: String, model: String, prompt: String, setPrompt: (String)->Unit, mode: String, setMode: (String)->Unit, answer: String, busy: Boolean, ask: ()->Unit, settings: ()->Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
        item { Text("AI thinking partner", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Ask questions grounded in your saved knowledge.", color = Muted) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf("Explain","Connect","Challenge","Create","Apply").forEach { FilterChip(selected = mode == it, onClick = { setMode(it) }, label = { Text(it) }) } } }
        item { OutlinedTextField(prompt, setPrompt, label = { Text("Ask MIND anything about your knowledge…") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)) }
        item { Button(onClick = ask, enabled = !busy && prompt.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(if (busy) "Thinking…" else "Ask MIND") } }
        item { if (key.isBlank()) Text("Add your AI provider API key in Settings to activate the online AI partner.", color = Muted) }
        if (answer.isNotBlank()) item { Card(colors = CardDefaults.cardColors(containerColor = Surface), modifier = Modifier.fillMaxWidth()) { Text(answer, Modifier.padding(16.dp), color = White) } }
        item { Text("MIND will use your saved knowledge as context. It won't invent experience or mark AI suggestions as your own.", color = Muted, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable private fun LibraryScreen(entries: List<Entry>, onSelect: (Entry)->Unit, add: ()->Unit) {
    val sources = entries.filter { it.kind in listOf("Book","YouTube") }
    Column(Modifier.fillMaxSize()) {
        Text("Library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Books and videos you want to learn from.", color = Muted)
        Spacer(Modifier.height(10.dp))
        if (sources.isEmpty()) Text("Your library is ready. Add a book or share a YouTube link into MIND.", color = Muted)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(sources, key = { it.id }) { EntryCard(it) { onSelect(it) } } }
        Spacer(Modifier.height(8.dp)); Button(onClick = add, modifier = Modifier.fillMaxWidth()) { Text("Add a source") }
    }
}

@Composable private fun SettingsScreen(endpoint: String, setEndpoint: (String)->Unit, model: String, setModel: (String)->Unit, key: String, setKey: (String)->Unit, save: ()->Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
        item { Text("AI settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Configure an OpenAI-compatible online AI provider. Your key stays in this app's private local preferences.", color = Muted) }
        item { OutlinedTextField(endpoint, setEndpoint, label = { Text("API endpoint") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(model, setModel, label = { Text("Model name") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(key, setKey, label = { Text("API key") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
        item { Button(onClick = save, modifier = Modifier.fillMaxWidth()) { Text("Save AI settings") } }
        item { Text("AI requires an API key from your chosen provider and an internet connection. MIND's map, notes and capture work offline.", color = Muted) }
    }
}

@Composable private fun EntryCard(e: Entry, onClick: ()->Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("${e.kind.uppercase()}  ·  ${e.category}", color = Muted, style = MaterialTheme.typography.labelSmall)
                Text(e.status, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
            Text(e.title, fontWeight = FontWeight.SemiBold)
            Text(e.body, color = Muted, maxLines = 2, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun loadEntries(prefs: android.content.SharedPreferences): List<Entry> {
    val raw = prefs.getString("entries", null) ?: return starterEntries().also { list -> prefs.edit().putString("entries", encode(list)).apply() }
    return try { val a = JSONArray(raw); (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getString("id"),it.getString("title"),it.getString("body"),it.getString("kind"),it.optString("category","Technology"),it.optString("status","Exploring"),it.optLong("created")) } } }
    catch (_: Exception) { starterEntries() }
}
private fun encode(entries: List<Entry>) = JSONArray().apply { entries.forEach { put(JSONObject().put("id",it.id).put("title",it.title).put("body",it.body).put("kind",it.kind).put("category",it.category).put("status",it.status).put("created",it.created)) } }.toString()

private fun askAI(endpoint: String, key: String, model: String, mode: String, prompt: String, entries: List<Entry>): String {
    if (key.isBlank()) return "Add your API key in Settings first. Your saved MIND data remains available offline."
    return try {
        val context = entries.take(45).joinToString("\n") { "[${it.kind} | ${it.category} | ${it.status}] ${it.title}: ${it.body.take(500)}" }
        val instruction = when(mode) {
            "Explain" -> "Explain clearly, distinguish established facts from uncertainty, and connect to relevant saved knowledge."
            "Challenge" -> "Challenge assumptions respectfully, identify gaps and counterarguments, and distinguish user notes from your suggestions."
            "Create" -> "Help develop original ideas by combining relevant saved knowledge. Propose practical, testable concepts."
            "Apply" -> "Turn relevant knowledge into realistic actions, experiments or project steps."
            else -> "Find useful connections across the user's saved knowledge. Explain why each connection is relevant and label speculative suggestions."
        }
        val system = "You are MIND, a personal knowledge thinking partner. Use the supplied knowledge context when relevant. Never claim the user has done something unless the context says so. Do not invent sources or facts. Clearly label your own suggestions. $instruction\n\nSAVED KNOWLEDGE CONTEXT:\n$context"
        val payload = JSONObject().put("model",model).put("messages",JSONArray().put(JSONObject().put("role","system").put("content",system)).put(JSONObject().put("role","user").put("content",prompt)))
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply { requestMethod="POST"; connectTimeout=20000; readTimeout=45000; doOutput=true; setRequestProperty("Content-Type","application/json"); setRequestProperty("Authorization","Bearer $key") }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode; val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) "AI request failed ($code): ${response.take(1200)}" else JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    } catch (e: Exception) { "Could not reach the AI service: ${e.message}" }
}
