package com.mindspace.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.mindspace.app.ai.GeminiStream
import com.mindspace.app.backup.BackupSchedule
import com.mindspace.app.backup.DriveBackup
import com.mindspace.app.data.ChatMessage
import com.mindspace.app.data.Conversation
import com.mindspace.app.data.MindDatabase
import com.mindspace.app.data.MindEntry
import com.mindspace.app.widget.MindWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

private val Black = Color(0xFF080808)
private val Panel = Color(0xFF181818)
private val Panel2 = Color(0xFF242424)
private val White = Color(0xFFF5F5F5)
private val Grey = Color(0xFFAAAAAA)
private val Categories = listOf("Technology", "Business", "Human sciences", "Philosophy", "Practical skills", "Cooking")
private val Kinds = listOf("Idea", "Note", "YouTube", "Book", "Project", "Concept", "Skill")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BackupSchedule.enable(this)
        val shared = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else ""
        val initialTab = intent?.getStringExtra("open_tab") ?: if (shared.isNotBlank()) "Capture" else "Home"
        setContent { MindApp(shared, initialTab) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
private fun MindApp(sharedText: String, initialTab: String) {
    val context = LocalContext.current
    val database = remember { MindDatabase.get(context) }
    val dao = remember { database.dao() }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("mind_settings", 0) }

    val entries by dao.observeEntries().collectAsState(initial = emptyList())
    val conversations by dao.observeConversations().collectAsState(initial = emptyList())

    var tab by remember { mutableStateOf(initialTab) }
    var selectedEntry by remember { mutableStateOf<MindEntry?>(null) }
    var selectedChatId by remember { mutableStateOf<String?>(null) }
    val messages by dao.observeMessages(selectedChatId ?: "__none__").collectAsState(initial = emptyList())

    var draftTitle by remember { mutableStateOf("") }
    var draftBody by remember { mutableStateOf(sharedText) }
    var draftKind by remember { mutableStateOf(if (sharedText.contains("youtube.com") || sharedText.contains("youtu.be")) "YouTube" else "Idea") }
    var draftCategory by remember { mutableStateOf("Technology") }
    var filter by remember { mutableStateOf("All") }

    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model", "gemini-helium") ?: "") }
    var apiKey by remember { mutableStateOf(prefs.getString("apiKey", "") ?: "") }
    var prompt by remember { mutableStateOf("") }
    var streamedAnswer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var operationStatus by remember { mutableStateOf("Drive backup is not connected.") }
    var driveBusy by remember { mutableStateOf(false) }
    var pendingDriveAction by remember { mutableStateOf("backup") }

    val driveOptions = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DriveBackup.SCOPE))
            .build()
    }

    suspend fun executeDriveAction(action: String, account: com.google.android.gms.auth.api.signin.GoogleSignInAccount) {
        driveBusy = true
        operationStatus = "Connecting to Google Drive…"
        try {
            val token = DriveBackup.accessToken(context, account)
            if (action == "restore") {
                operationStatus = DriveBackup.restoreLatest(context, token)
            } else {
                val result = DriveBackup.backup(context, token)
                operationStatus = "Backup complete. Latest four backups are retained."
            }
            prefs.edit().putBoolean("drive_connected", true).apply()
        } catch (e: Exception) {
            operationStatus = "Drive operation failed: ${e.message ?: "Unknown error"}"
        } finally {
            driveBusy = false
        }
    }

    val driveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java)
            scope.launch { executeDriveAction(pendingDriveAction, account) }
        } catch (e: Exception) {
            operationStatus = "Google sign-in was not completed: ${e.message ?: "Cancelled"}"
        }
    }

    fun startDriveAction(action: String) {
        pendingDriveAction = action
        val existing = GoogleSignIn.getLastSignedInAccount(context)
        if (existing != null) {
            scope.launch { executeDriveAction(action, existing) }
        } else {
            driveLauncher.launch(GoogleSignIn.getClient(context, driveOptions).signInIntent)
        }
    }

    fun saveEntry() {
        if (draftTitle.isBlank() && draftBody.isBlank()) return
        val body = draftBody.trim()
        val detectedKind = if (body.contains("youtube.com") || body.contains("youtu.be")) "YouTube" else draftKind
        val title = draftTitle.trim().ifBlank { body.lineSequence().firstOrNull()?.take(64) ?: "Untitled" }
        scope.launch {
            dao.saveEntry(
                MindEntry(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    body = body,
                    kind = detectedKind,
                    category = draftCategory,
                    status = if (detectedKind == "Project") "In progress" else "Exploring"
                )
            )
            draftTitle = ""
            draftBody = ""
            draftKind = "Idea"
            tab = "Home"
            MindWidget.refresh(context)
        }
    }

    fun sendPrompt() {
        if (prompt.isBlank() || busy) return
        val question = prompt.trim()
        val chatId = selectedChatId ?: UUID.randomUUID().toString()
        if (selectedChatId == null) {
            selectedChatId = chatId
            scope.launch {
                dao.saveConversation(Conversation(chatId, question.take(52), System.currentTimeMillis(), System.currentTimeMillis()))
            }
        }
        prompt = ""
        busy = true
        streamedAnswer = ""
        scope.launch {
            dao.saveMessage(ChatMessage(UUID.randomUUID().toString(), chatId, "user", question))
            dao.touchConversation(chatId, System.currentTimeMillis())
            val knowledgeContext = entries.take(30).joinToString("\n") {
                "- ${it.title} [${it.kind}, ${it.category}, ${it.status}]: ${it.body.take(500)}"
            }.take(12_000)
            val systemPrompt =
                "You are MIND, a thoughtful knowledge and idea assistant.\\n" +
                "Help the user connect ideas, clarify understanding, plan learning, and turn knowledge into practical next steps.\\n" +
                "Use this locally saved knowledge only when relevant. Do not pretend to know facts that are not present.\\n" +
                "Saved MIND knowledge:\\n" +
                (knowledgeContext.ifBlank { "(No saved knowledge yet.)" })
            try {
                val fullAnswer = GeminiStream().ask(
                    endpoint = endpoint,
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = question
                ) { delta -> streamedAnswer += delta }
                dao.saveMessage(ChatMessage(UUID.randomUUID().toString(), chatId, "assistant", fullAnswer))
                streamedAnswer = ""
                dao.touchConversation(chatId, System.currentTimeMillis())
            } catch (e: Exception) {
                streamedAnswer = "Request failed: ${e.message ?: "Unknown error"}"
                dao.saveMessage(ChatMessage(UUID.randomUUID().toString(), chatId, "assistant", streamedAnswer))
            } finally {
                busy = false
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = White,
            onPrimary = Black,
            secondary = White,
            background = Black,
            onBackground = White,
            surface = Panel,
            onSurface = White,
            surfaceVariant = Panel2,
            onSurfaceVariant = White
        )
    ) {
        Scaffold(
            containerColor = Black,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF111111)) {
                    val tabs = listOf(
                        Triple("Home", Icons.Default.Home, "Home"),
                        Triple("Map", Icons.Default.Map, "Map"),
                        Triple("Capture", Icons.Default.Add, "Capture"),
                        Triple("AI", Icons.Default.AutoAwesome, "AI"),
                        Triple("Library", Icons.Default.Book, "Library")
                    )
                    tabs.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item.first,
                            onClick = { tab = item.first },
                            icon = { Icon(item.second, contentDescription = item.third) },
                            label = { Text(item.first) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("MIND", fontWeight = FontWeight.Black, fontSize = 25.sp, letterSpacing = 3.sp)
                    IconButton(onClick = { tab = "Settings" }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Grey)
                    }
                }

                when (tab) {
                    "Home" -> HomeScreen(
                        entries = entries,
                        onMap = { tab = "Map" },
                        onCapture = { tab = "Capture" },
                        onSelect = { selectedEntry = it }
                    )
                    "Map" -> MapScreen(entries, onSelectCategory = { filter = it }, onSelectEntry = { selectedEntry = it })
                    "Capture" -> CaptureScreen(
                        title = draftTitle, onTitle = { draftTitle = it },
                        body = draftBody, onBody = { draftBody = it },
                        kind = draftKind, onKind = { draftKind = it },
                        category = draftCategory, onCategory = { draftCategory = it },
                        onSave = ::saveEntry
                    )
                    "AI" -> AiScreen(
                        chats = conversations,
                        messages = messages,
                        selectedChatId = selectedChatId,
                        onSelectChat = { selectedChatId = it; streamedAnswer = "" },
                        onNewChat = { selectedChatId = null; streamedAnswer = ""; prompt = "" },
                        prompt = prompt, onPrompt = { prompt = it },
                        streamedAnswer = streamedAnswer,
                        busy = busy, onSend = ::sendPrompt,
                        onSettings = { tab = "Settings" }
                    )
                    "Library" -> LibraryScreen(entries, filter, { filter = it }, { selectedEntry = it })
                    "Settings" -> SettingsScreen(
                        endpoint = endpoint, onEndpoint = { endpoint = it },
                        model = model, onModel = { model = it },
                        apiKey = apiKey, onApiKey = { apiKey = it },
                        onSaveAI = {
                            prefs.edit().putString("endpoint", endpoint).putString("model", model).putString("apiKey", apiKey).apply()
                        },
                        onBackup = { startDriveAction("backup") },
                        onRestore = { startDriveAction("restore") },
                        backupStatus = operationStatus,
                        driveBusy = driveBusy
                    )
                }
            }
        }

        selectedEntry?.let { entry ->
            Dialog(
                onDismissRequest = { selectedEntry = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.82f)
                        .clip(RoundedCornerShape(24.dp)).background(Panel).padding(20.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("KNOWLEDGE ITEM", color = Grey, style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { selectedEntry = null }) { Text("Close") }
                    }
                    Text(entry.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("${entry.kind}  ·  ${entry.category}  ·  ${entry.status}", color = Grey)
                    Spacer(Modifier.height(16.dp))
                    Text(entry.body)
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            scope.launch { dao.deleteEntry(entry.id) }
                            selectedEntry = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Delete item") }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    entries: List<MindEntry>,
    onMap: () -> Unit,
    onCapture: () -> Unit,
    onSelect: (MindEntry) -> Unit
) {
    val projects = entries.filter { it.kind == "Project" }
    val youtube = entries.filter { it.kind == "YouTube" }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 22.dp)
    ) {
        item {
            Text("Your knowledge, connected.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Learn · Connect · Think · Create", color = Grey)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onMap),
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("YOUR KNOWLEDGE UNIVERSE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    MiniMap(entries)
                    Spacer(Modifier.height(8.dp))
                    Text("${entries.size} saved items  ·  ${projects.size} projects  ·  ${youtube.size} YouTube links", color = Grey)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCapture, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Capture")
                }
                OutlinedButton(onClick = onMap, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Map, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Explore map")
                }
            }
        }
        item { Text("Projects", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (projects.isEmpty()) item { EmptyHint("Your projects will appear here.") }
        items(projects.take(8), key = { it.id }) { EntryCard(it) { onSelect(it) } }
        item { Text("Recently added", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (entries.isEmpty()) item { EmptyHint("Capture an idea, book, note or learning link to begin.") }
        items(entries.take(8), key = { it.id }) { EntryCard(it) { onSelect(it) } }
    }
}

@Composable
private fun MiniMap(entries: List<MindEntry>) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0D0D0D))
    ) {
        val center = Offset(constraints.maxWidth / 2f, constraints.maxHeight / 2f)
        val points = Categories.mapIndexed { index, _ ->
            val angle = (2.0 * Math.PI * index / Categories.size) - Math.PI / 2
            Offset(
                (center.x + constraints.maxWidth * 0.34 * cos(angle)).toFloat(),
                (center.y + constraints.maxHeight * 0.34 * sin(angle)).toFloat()
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            points.forEach { point ->
                drawLine(Color(0xFF555555), center, point, strokeWidth = 1.5.dp.toPx())
                drawCircle(White, 4.dp.toPx(), point)
            }
            drawCircle(White, 8.dp.toPx(), center)
        }
        Text(
            "MIND",
            Modifier.align(Alignment.Center).background(Panel2, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
            fontWeight = FontWeight.Bold
        )
        points.forEachIndexed { index, point ->
            val label = Categories[index]
            val count = entries.count { it.category == label }
            val x = (point.x / constraints.maxWidth * maxWidth.value - 45).dp
            val y = (point.y / constraints.maxHeight * maxHeight.value - 14).dp
            Text(
                "$label · $count",
                Modifier.offset(x.coerceIn(0.dp, maxWidth - 100.dp), y.coerceIn(0.dp, maxHeight - 28.dp))
                    .background(Color(0xFF202020), RoundedCornerShape(7.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MapScreen(
    entries: List<MindEntry>,
    onSelectCategory: (String) -> Unit,
    onSelectEntry: (MindEntry) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mind_map", 0) }
    val positions = remember {
        val state = mutableStateMapOf<String, Offset>()
        Categories.forEachIndexed { index, category ->
            val angle = (2.0 * Math.PI * index / Categories.size) - Math.PI / 2
            state[category] = Offset(
                (0.5 + 0.32 * cos(angle)).toFloat(),
                (0.5 + 0.30 * sin(angle)).toFloat()
            )
        }
        val saved = prefs.getString("positions", null)
        if (!saved.isNullOrBlank()) {
            try {
                val json = org.json.JSONObject(saved)
                Categories.forEach { category ->
                    if (json.has(category)) {
                        val pair = json.getJSONArray(category)
                        state[category] = Offset(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
                    }
                }
            } catch (_: Exception) { }
        }
        state
    }

    fun persistPositions() {
        val json = org.json.JSONObject()
        positions.forEach { (key, value) -> json.put(key, org.json.JSONArray().put(value.x).put(value.y)) }
        prefs.edit().putString("positions", json.toString()).apply()
    }

    var activeCategory by remember { mutableStateOf(Categories.first()) }

    Column(Modifier.fillMaxSize()) {
        Text("Knowledge map", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Drag the category nodes. Their positions are saved on this phone.", color = Grey)
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0D0D0D))
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            val heightPx = constraints.maxHeight.toFloat()
            val center = Offset(widthPx / 2f, heightPx / 2f)
            Canvas(Modifier.fillMaxSize()) {
                positions.values.forEach { point ->
                    drawLine(
                        Color(0xFF555555), center,
                        Offset(point.x * size.width, point.y * size.height),
                        strokeWidth = 1.6.dp.toPx()
                    )
                }
                drawCircle(White, 14.dp.toPx(), center)
            }
            Text("MIND", Modifier.offset(x = (maxWidth / 2 - 22.dp), y = (maxHeight / 2 - 12.dp)), fontWeight = FontWeight.Bold)
            Categories.forEach { category ->
                val point = positions[category] ?: Offset(0.5f, 0.5f)
                val x = (point.x * maxWidth.value - 58).dp
                val y = (point.y * maxHeight.value - 22).dp
                Surface(
                    modifier = Modifier.offset(x.coerceIn(0.dp, maxWidth - 116.dp), y.coerceIn(0.dp, maxHeight - 44.dp))
                        .pointerInput(category) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val old = positions[category] ?: Offset(0.5f, 0.5f)
                                positions[category] = Offset(
                                    (old.x + drag.x / widthPx).coerceIn(0.08f, 0.92f),
                                    (old.y + drag.y / heightPx).coerceIn(0.10f, 0.90f)
                                )
                                persistPositions()
                            }
                        }
                        .clickable { activeCategory = category; onSelectCategory(category) },
                    color = if (activeCategory == category) White else Panel2,
                    contentColor = if (activeCategory == category) Black else White,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
                        Text(category, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("${entries.count { it.category == category }} items", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Categories.forEach { category ->
                FilterChip(
                    selected = activeCategory == category,
                    onClick = { activeCategory = category; onSelectCategory(category) },
                    label = { Text(category) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            val matching = entries.filter { it.category == activeCategory }
            if (matching.isEmpty()) item { EmptyHint("Nothing saved in $activeCategory yet.") }
            items(matching, key = { it.id }) { EntryCard(it) { onSelectEntry(it) } }
        }
    }
}

@Composable
private fun CaptureScreen(
    title: String, onTitle: (String) -> Unit,
    body: String, onBody: (String) -> Unit,
    kind: String, onKind: (String) -> Unit,
    category: String, onCategory: (String) -> Unit,
    onSave: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Text("Quick capture", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Save the thought before it disappears.", color = Grey)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = title, onValueChange = onTitle, modifier = Modifier.fillMaxWidth(),
            label = { Text("Title") }, singleLine = true
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = body, onValueChange = onBody, modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            label = { Text("Note, idea, book details or YouTube URL") },
            minLines = 5, maxLines = 10
        )
        Spacer(Modifier.height(12.dp))
        Text("Type", color = Grey, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Kinds.forEach { value ->
                FilterChip(selected = kind == value, onClick = { onKind(value) }, label = { Text(value) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Category", color = Grey, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Categories.forEach { value ->
                FilterChip(selected = category == value, onClick = { onCategory(value) }, label = { Text(value) })
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onSave,
            enabled = title.isNotBlank() || body.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Save to MIND") }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AiScreen(
    chats: List<Conversation>,
    messages: List<ChatMessage>,
    selectedChatId: String?,
    onSelectChat: (String) -> Unit,
    onNewChat: () -> Unit,
    prompt: String,
    onPrompt: (String) -> Unit,
    streamedAnswer: String,
    busy: Boolean,
    onSend: () -> Unit,
    onSettings: () -> Unit
) {
    var showHistory by remember { mutableStateOf(selectedChatId == null && chats.isNotEmpty()) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("MIND AI", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Think with your saved knowledge.", color = Grey)
            }
            TextButton(onClick = onSettings) { Text("Settings") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showHistory = !showHistory }) { Text(if (showHistory) "Hide history" else "History") }
            Button(onClick = { onNewChat(); showHistory = false }) { Text("New chat") }
        }

        if (showHistory && chats.isNotEmpty()) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(chats, key = { it.id }) { chat ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onSelectChat(chat.id); showHistory = false },
                        colors = CardDefaults.cardColors(containerColor = Panel)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(chat.title, fontWeight = FontWeight.SemiBold)
                            Text("Open saved conversation", color = Grey, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                if (selectedChatId == null && messages.isEmpty()) {
                    item { EmptyHint("Ask a question, connect two ideas or plan what to learn next.") }
                }
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message.role, message.content)
                }
                if (streamedAnswer.isNotBlank()) item { MessageBubble("assistant", streamedAnswer) }
                if (busy && streamedAnswer.isBlank()) item { Text("MIND is thinking…", color = Grey) }
            }
            OutlinedTextField(
                value = prompt,
                onValueChange = onPrompt,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Ask MIND") },
                minLines = 1,
                maxLines = 4
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onSend, enabled = prompt.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "Thinking…" else "Send")
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun MessageBubble(role: String, content: String) {
    val user = role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
        Card(
            modifier = Modifier.fillMaxWidth(if (user) 0.90f else 1f),
            colors = CardDefaults.cardColors(containerColor = if (user) Color(0xFF303030) else Panel),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(13.dp)) {
                Text(if (user) "YOU" else "MIND", color = Grey, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(content)
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    entries: List<MindEntry>,
    filter: String,
    onFilter: (String) -> Unit,
    onSelect: (MindEntry) -> Unit
) {
    val filters = listOf("All", "YouTube", "Book", "Note", "Idea", "Project")
    Column(Modifier.fillMaxSize()) {
        Text("Library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Everything you have captured.", color = Grey)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            filters.forEach { value ->
                FilterChip(selected = filter == value, onClick = { onFilter(value) }, label = { Text(value) })
            }
        }
        Spacer(Modifier.height(8.dp))
        val visible = if (filter == "All") entries else entries.filter { it.kind == filter }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (visible.isEmpty()) item { EmptyHint("No ${filter.lowercase()} items saved yet.") }
            items(visible, key = { it.id }) { EntryCard(it) { onSelect(it) } }
        }
    }
}

@Composable
private fun SettingsScreen(
    endpoint: String, onEndpoint: (String) -> Unit,
    model: String, onModel: (String) -> Unit,
    apiKey: String, onApiKey: (String) -> Unit,
    onSaveAI: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    backupStatus: String,
    driveBusy: Boolean
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("AI connection and backup.", color = Grey)
        }
        item {
            SectionCard("AI SERVICE") {
                OutlinedTextField(
                    endpoint, onEndpoint, modifier = Modifier.fillMaxWidth(),
                    label = { Text("OpenAI-compatible endpoint") }, minLines = 2
                )
                OutlinedTextField(
                    model, onModel, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Model") }, singleLine = true
                )
                OutlinedTextField(
                    apiKey, onApiKey, modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                Button(onClick = onSaveAI, modifier = Modifier.fillMaxWidth()) { Text("Save AI settings") }
                Text("Default model: gemini-helium. Your API key stays in this app's private preferences.", color = Grey, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SectionCard("GOOGLE DRIVE BACKUP") {
                Text("Connect Google Drive to back up your MIND notes and AI conversations. Backups run weekly and the latest four are kept.", color = Grey)
                Button(onClick = onBackup, enabled = !driveBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (driveBusy) "Working…" else "Connect / Back up now")
                }
                OutlinedButton(onClick = onRestore, enabled = !driveBusy, modifier = Modifier.fillMaxWidth()) {
                    Text("Restore latest backup")
                }
                Text(backupStatus, color = Grey, style = MaterialTheme.typography.bodySmall)
                Text("Drive uses the app's private app-data area. Enable Google Drive API and configure an Android OAuth client for this package before using it.", color = Grey, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SectionCard("LOCAL DATA") {
                Text("Notes, knowledge items, map positions and AI conversation history are stored locally on this phone. AI requests and Drive backups use the internet.", color = Grey)
                Text("MIND 1.0.0  ·  Android 8.0+  ·  Designed for Android 14", color = Grey)
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Grey)
            content()
        }
    }
}

@Composable
private fun EntryCard(entry: MindEntry, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(15.dp)
    ) {
        Column(Modifier.padding(13.dp)) {
            Text(entry.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(3.dp))
            Text("${entry.kind}  ·  ${entry.category}  ·  ${entry.status}", color = Grey, style = MaterialTheme.typography.labelSmall)
            if (entry.body.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(entry.body, maxLines = 2, color = Color(0xFFDDDDDD), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Text(text, Modifier.fillMaxWidth().padding(15.dp), color = Grey)
    }
}
