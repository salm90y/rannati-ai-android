package com.rannati.ai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val storage = StorageManager(this)

        setContent {
            var settings by remember { mutableStateOf(storage.loadSettings()) }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RannatiTheme(darkTheme = settings.darkTheme) {
                    RannatiApp(
                        storage = storage,
                        settings = settings,
                        onSettingsChange = { updated ->
                            settings = updated
                            storage.saveSettings(updated)
                        },
                        onSpeak = { text ->
                            if (settings.voiceEnabled) speakArabic(text)
                        }
                    )
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val iqResult = tts?.setLanguage(Locale("ar", "IQ"))
            if (iqResult == TextToSpeech.LANG_MISSING_DATA || iqResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                val saResult = tts?.setLanguage(Locale("ar", "SA"))
                if (saResult == TextToSpeech.LANG_MISSING_DATA || saResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale("ar"))
                }
            }
            tts?.setSpeechRate(0.98f)
            ttsReady = true
        }
    }

    private fun speakArabic(text: String) {
        if (!ttsReady || text.isBlank()) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "rannati_tts")
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun RannatiApp(
    storage: StorageManager,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    val friends = remember { mutableStateListOf<Friend>().apply { addAll(storage.loadFriends()) } }
    val history = remember { mutableStateListOf<CallRecord>().apply { addAll(storage.loadHistory()) } }

    var selectedFriendId by remember { mutableStateOf(friends.firstOrNull()?.id ?: "") }
    var callMode by remember { mutableStateOf(CallMode.FREE_LINK) }
    var instruction by remember { mutableStateOf("") }
    var friendReplyText by remember { mutableStateOf("") }
    var whisperText by remember { mutableStateOf("") }

    var isCallActive by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var activeSessionId by remember { mutableStateOf("") }
    var activeCallLink by remember { mutableStateOf("") }
    var activeSource by remember { mutableStateOf("") }
    var activeIsLiveAi by remember { mutableStateOf(false) }
    var activeTwilioStatus by remember { mutableStateOf<String?>(null) }
    var latestAgentMessage by remember { mutableStateOf("") }
    val liveMessages = remember { mutableStateListOf<ChatMessage>() }
    val activeWhispers = remember { mutableStateListOf<String>() }

    var summaryRecord by remember { mutableStateOf<CallRecord?>(null) }
    var showAddFriendDialog by remember { mutableStateOf(false) }

    val selectedFriend = friends.firstOrNull { it.id == selectedFriendId } ?: friends.firstOrNull()

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data ?: return@rememberLauncherForActivityResult
            readPickedContact(context, contactUri)?.let { (name, rawPhone) ->
                val normalized = normalizeIraqiPhone(rawPhone)
                val existing = friends.firstOrNull { it.phone == normalized }
                if (existing != null) {
                    selectedFriendId = existing.id
                    Toast.makeText(context, "تم اختيار ${existing.name}", Toast.LENGTH_SHORT).show()
                } else {
                    val created = Friend(
                        id = "c_${System.currentTimeMillis()}",
                        name = name,
                        phone = normalized,
                        relation = "صديق",
                        tone = "عراقي دارج ودي وطبيعي",
                        notes = "تم الاستيراد من جهات الاتصال"
                    )
                    friends.add(0, created)
                    storage.saveFriends(friends.toList())
                    selectedFriendId = created.id
                    Toast.makeText(context, "تمت إضافة $name ($normalized)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                instruction = spoken
            }
        }
    }

    fun pickRealContact() {
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        runCatching { contactPickerLauncher.launch(intent) }
            .onFailure {
                Toast.makeText(context, "تعذر فتح جهات الاتصال", Toast.LENGTH_SHORT).show()
            }
    }

    fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "گول للوكيل شنو تريد يوصل لصديقك...")
        }
        runCatching { voiceLauncher.launch(intent) }
            .onFailure {
                Toast.makeText(context, "جهازك لا يدعم الإملاء الصوتي حالياً", Toast.LENGTH_SHORT).show()
            }
    }

    fun startSmartCall() {
        val friend = selectedFriend ?: return
        val cmd = instruction.trim()
        if (cmd.isEmpty()) {
            Toast.makeText(context, "اكتب أو أمْلِ الأمر للوكيل أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            isBusy = true
            liveMessages.clear()
            activeWhispers.clear()
            val result = AiService.startCall(friend, cmd, callMode, settings)
            activeSessionId = result.sessionId
            activeCallLink = result.callLink
            activeSource = result.source
            activeIsLiveAi = result.isLiveAi
            activeTwilioStatus = result.twilioStatus
            latestAgentMessage = result.openingLine
            isCallActive = true
            liveMessages.add(ChatMessage(MessageRole.AGENT, result.openingLine))
            onSpeak(result.openingLine)
            isBusy = false
        }
    }

    fun sendFriendReply(customText: String? = null) {
        val friend = selectedFriend ?: return
        val replyInput = (customText ?: friendReplyText).trim()
        if (replyInput.isEmpty() || !isCallActive) return
        friendReplyText = ""
        liveMessages.add(ChatMessage(MessageRole.FRIEND, replyInput))
        scope.launch {
            isBusy = true
            val (agentReply, isLive) = AiService.generateReply(
                sessionId = activeSessionId,
                friend = friend,
                instruction = instruction.trim(),
                friendText = replyInput,
                history = liveMessages.toList(),
                whispers = activeWhispers.toList(),
                settings = settings
            )
            activeIsLiveAi = isLive
            latestAgentMessage = agentReply
            liveMessages.add(ChatMessage(MessageRole.AGENT, agentReply))
            onSpeak(agentReply)
            isBusy = false
        }
    }

    fun sendWhisper() {
        val note = whisperText.trim()
        if (note.isEmpty() || !isCallActive) return
        whisperText = ""
        activeWhispers.add(note)
        liveMessages.add(ChatMessage(MessageRole.WHISPER, note))
        scope.launch { AiService.pushWhisper(activeSessionId, note, settings) }
        Toast.makeText(context, "وصل الهمس الخفي للوكيل", Toast.LENGTH_SHORT).show()
    }

    fun endAndSummarize() {
        val friend = selectedFriend ?: return
        if (liveMessages.isEmpty()) return
        val friendText = liveMessages.filter { it.role == MessageRole.FRIEND }.joinToString(" ") { it.text }
        val status = when {
            Regex("تمام|موافق|نعم|أكيد|ممتاز|جاي|ماشي|اوك").containsMatchIn(friendText) -> "موافق ومؤكد"
            Regex("آسف|مشغول|باجر|باچر|ما أكدر|ما اگدر|لا").containsMatchIn(friendText) -> "اعتذار / موعد بديل"
            else -> "قيد المتابعة"
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd • HH:mm", Locale.getDefault()).format(Date())
        val record = CallRecord(
            id = activeSessionId.ifBlank { System.currentTimeMillis().toString() },
            friendName = friend.name,
            friendPhone = friend.phone,
            instruction = instruction.trim(),
            modeLabel = callMode.label,
            status = status,
            timestamp = stamp,
            whispersCount = activeWhispers.size,
            transcript = liveMessages.toList()
        )
        history.add(0, record)
        storage.saveHistory(history.toList())
        isCallActive = false
        summaryRecord = record
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                val items = listOf(
                    Triple(0, "المكالمة", Icons.Rounded.PhoneInTalk),
                    Triple(1, "الأصدقاء", Icons.Rounded.Group),
                    Triple(2, "السجل", Icons.Rounded.History),
                    Triple(3, "الإعدادات", Icons.Rounded.Settings)
                )
                items.forEach { (idx, label, icon) ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showAddFriendDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "إضافة صديق")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> CallScreen(
                    friends = friends,
                    selectedFriend = selectedFriend,
                    callMode = callMode,
                    settings = settings,
                    instruction = instruction,
                    friendReplyText = friendReplyText,
                    whisperText = whisperText,
                    isCallActive = isCallActive,
                    isBusy = isBusy,
                    activeCallLink = activeCallLink,
                    activeSource = activeSource,
                    activeIsLiveAi = activeIsLiveAi,
                    activeTwilioStatus = activeTwilioStatus,
                    messages = liveMessages,
                    onSelectFriend = { selectedFriendId = it.id },
                    onPickContact = { pickRealContact() },
                    onOpenSettings = { selectedTab = 3 },
                    onModeChange = { callMode = it },
                    onInstructionChange = { instruction = it },
                    onFriendReplyChange = { friendReplyText = it },
                    onWhisperChange = { whisperText = it },
                    onToggleVoice = {
                        onSettingsChange(settings.copy(voiceEnabled = !settings.voiceEnabled))
                    },
                    onVoiceDictate = { launchVoiceInput() },
                    onStartCall = { startSmartCall() },
                    onSendFriendReply = { sendFriendReply(it) },
                    onSendWhisper = { sendWhisper() },
                    onEndCall = { endAndSummarize() },
                    onShareWhatsApp = {
                        selectedFriend?.let { f ->
                            val msg = buildString {
                                append(latestAgentMessage.ifBlank { instruction.trim() })
                                if (activeCallLink.isNotBlank()) {
                                    append("\n\nللمكالمة الصوتية المباشرة: $activeCallLink")
                                }
                            }
                            openWhatsApp(context, f.phone, msg)
                        }
                    },
                    onCopyMessage = {
                        copyText(context, latestAgentMessage.ifBlank { activeCallLink })
                        Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
                    },
                    onDirectDial = {
                        selectedFriend?.let { f ->
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${f.phone}"))
                            context.startActivity(dial)
                        }
                    }
                )

                1 -> FriendsScreen(
                    friends = friends,
                    onPickContact = { pickRealContact() },
                    onDelete = { friend ->
                        friends.remove(friend)
                        storage.saveFriends(friends.toList())
                        if (selectedFriendId == friend.id) {
                            selectedFriendId = friends.firstOrNull()?.id ?: ""
                        }
                    },
                    onCallNow = { friend ->
                        selectedFriendId = friend.id
                        selectedTab = 0
                    }
                )

                2 -> HistoryScreen(
                    records = history,
                    onClear = {
                        history.clear()
                        storage.saveHistory(emptyList())
                    }
                )

                3 -> SettingsScreen(
                    settings = settings,
                    onSave = { updated ->
                        onSettingsChange(updated)
                        Toast.makeText(context, "تم حفظ الإعدادات بنجاح", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    if (showAddFriendDialog) {
        AddFriendDialog(
            onDismiss = { showAddFriendDialog = false },
            onAdd = { newFriend ->
                friends.add(0, newFriend)
                storage.saveFriends(friends.toList())
                selectedFriendId = newFriend.id
                showAddFriendDialog = false
            }
        )
    }

    summaryRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { summaryRecord = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("الخلاصة التنفيذية", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryRow("الصديق", "${rec.friendName} (${rec.friendPhone})")
                    SummaryRow("النتيجة", rec.status)
                    SummaryRow("الوضع", rec.modeLabel)
                    SummaryRow("الهمسات الخفية", "${rec.whispersCount}")
                    SummaryRow("الأمر", rec.instruction)
                }
            },
            confirmButton = {
                Button(onClick = { summaryRecord = null }) { Text("تمام") }
            }
        )
    }
}

@Composable
private fun CallScreen(
    friends: List<Friend>,
    selectedFriend: Friend?,
    callMode: CallMode,
    settings: AppSettings,
    instruction: String,
    friendReplyText: String,
    whisperText: String,
    isCallActive: Boolean,
    isBusy: Boolean,
    activeCallLink: String,
    activeSource: String,
    activeIsLiveAi: Boolean,
    activeTwilioStatus: String?,
    messages: List<ChatMessage>,
    onSelectFriend: (Friend) -> Unit,
    onPickContact: () -> Unit,
    onOpenSettings: () -> Unit,
    onModeChange: (CallMode) -> Unit,
    onInstructionChange: (String) -> Unit,
    onFriendReplyChange: (String) -> Unit,
    onWhisperChange: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onVoiceDictate: () -> Unit,
    onStartCall: () -> Unit,
    onSendFriendReply: (String?) -> Unit,
    onSendWhisper: () -> Unit,
    onEndCall: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onCopyMessage: () -> Unit,
    onDirectDial: () -> Unit
) {
    val hasGemini = settings.geminiApiKey.isNotBlank() || settings.backendUrl.isNotBlank()
    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Header Card
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .scale(if (isCallActive) pulseScale else 1f)
                                    .clip(CircleShape)
                                    .background(if (hasGemini) EmeraldPrimary else MaterialTheme.colorScheme.tertiary)
                            )
                            Text(
                                text = when {
                                    isCallActive -> activeSource
                                    hasGemini -> "Gemini العراقي جاهز"
                                    else -> "بحاجة لمفتاح Gemini للتفعيل الحقيقي"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasGemini) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "رَنّتي الذكية v2",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "لهجة عراقية دارجة دقيقة • واتساب + Twilio + جهات الاتصال",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = onToggleVoice,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(
                            imageVector = if (settings.voiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = "تبديل الصوت",
                            tint = if (settings.voiceEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Activation banner if Gemini not connected yet
        if (!hasGemini) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSettings() }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("التفعيل الحقيقي يحتاج مفتاح Gemini مجاني", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(
                            "اضغط هنا لإضافة مفتاحك المجاني حتى يحچي الوكيل باللهجة العراقية الدارجة الحقيقية بدقة عالية.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Calling Mode Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CallMode.entries.forEach { mode ->
                val selected = callMode == mode
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onModeChange(mode) },
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = mode.label,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Real Friend DNA Selector + Contacts Picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "اختر الصديق (أرقام حقيقية)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onPickContact, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("من جهات الاتصال", fontSize = 12.sp)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                friends.forEach { friend ->
                    val active = friend.id == selectedFriend?.id
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectFriend(friend) },
                        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.2.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(friend.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                friend.phone,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Instruction Composer Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("شنو تريد الوكيل يكول؟", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    TextButton(onClick = onVoiceDictate, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إملاء صوتي", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = instruction,
                    onValueChange = onInstructionChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = {
                        Text(
                            "مثال: گله إذا يفرغ اليوم بالـ 8 بالليل نطلع نكعد بالمقهى، وخل يگلي الأكيد.",
                            fontSize = 12.sp
                        )
                    }
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PresetChip("موعد طلعة") {
                        onInstructionChange("اسأله إذا يفرغ اليوم الساعة 8 بالليل نطلع نكعد بالكوفي، وأكدلي الموعد بدقة.")
                    }
                    PresetChip("تذكير لطيف") {
                        onInstructionChange("ذكره بلطافة بموضوع الملف اللي اتفقنا عليه البارحة واسأله شوكت يرسله.")
                    }
                    PresetChip("تهنئة عراقية") {
                        onInstructionChange("باركله على الإنجاز الجديد باسمي واسأله شوكت نحتفل سوية.")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartCall,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (callMode == CallMode.TWILIO) "اتصال Twilio حقيقي" else "تجهيز الرسالة / المكالمة",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    if (isCallActive) {
                        OutlinedButton(
                            onClick = onEndCall,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        ) {
                            Icon(
                                Icons.Rounded.CallEnd,
                                contentDescription = "إنهاء",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("إنهاء", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Live Call Section
        AnimatedVisibility(visible = messages.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                if (activeIsLiveAi) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (activeIsLiveAi) EmeraldPrimary else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                if (activeIsLiveAi) "رد حقيقي من Gemini (عراقي)" else "وضع تجريبي محلي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Row {
                            IconButton(onClick = onCopyMessage, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = onDirectDial, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.PhoneInTalk, contentDescription = "اتصال هاتفي", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    activeTwilioStatus?.let { statusMsg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = statusMsg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        messages.forEach { msg ->
                            MessageBubble(msg, selectedFriend?.name ?: "الصديق")
                        }
                    }

                    // Primary Real Action: Send directly to Friend's WhatsApp
                    Button(
                        onClick = onShareWhatsApp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF16A34A),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "إرسال كلام الوكيل مباشرة لواتساب ${selectedFriend?.name?.substringBefore(" ") ?: ""}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    if (activeCallLink.isNotBlank()) {
                        Text(
                            text = "رابط المكالمة الصوتية الحية: $activeCallLink",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Whisper Mode Bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            OutlinedTextField(
                                value = whisperText,
                                onValueChange = onWhisperChange,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text("همس خفي للوكيل...", fontSize = 11.sp) },
                                shape = RoundedCornerShape(10.dp)
                            )
                            IconButton(onClick = onSendWhisper, enabled = isCallActive) {
                                Icon(Icons.Rounded.Send, contentDescription = "همس", tint = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }

                    // Friend Reply Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = friendReplyText,
                            onValueChange = onFriendReplyChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text("اكتب رد صديقك لتوليد الرد العراقي التالي...", fontSize = 12.sp) }
                        )
                        Button(
                            onClick = { onSendFriendReply(null) },
                            enabled = isCallActive && !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text("رد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetChip("تمام وأنا جاي") { onSendFriendReply("تمام الساعة 8 ممتاز وأنا جاي!") }
                        PresetChip("مشغول اليوم") { onSendFriendReply("آسف اليوم مشغول، نكدر نخليها باجر؟") }
                        PresetChip("أتأكد وأردلك") { onSendFriendReply("تمام بس خليني أتأكد بعد ساعة وأردلكم خبر.") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendsScreen(
    friends: List<Friend>,
    onPickContact: () -> Unit,
    onDelete: (Friend) -> Unit,
    onCallNow: (Friend) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("قائمة الأصدقاء (Friend DNA)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "استورد أرقام أصدقائك الحقيقية من الهاتف أو أضفها يدوياً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onPickContact,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("استيراد رقم حقيقي من جهات الاتصال", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        items(friends, key = { it.id }) { friend ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = friend.name.take(1),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 18.sp
                                )
                            }
                            Column {
                                Text(friend.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(friend.phone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { onDelete(friend) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BadgePill(friend.relation)
                        BadgePill(friend.tone)
                    }

                    if (friend.notes.isNotBlank()) {
                        Text(
                            text = "ملاحظة: ${friend.notes}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = { onCallNow(friend) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ابدأ تواصل ذكي", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    records: List<CallRecord>,
    onClear: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("سجل المكالمات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${records.size} مكالمة محفوظة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (records.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text("مسح الكل", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (records.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        "لا توجد مكالمات مسجلة بعد. ابدأ أول مكالمة ذكية واضغط «إنهاء» لحفظ ملخصها هنا.",
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(records, key = { it.id + it.timestamp }) { rec ->
                var expanded by remember { mutableStateOf(false) }
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable { expanded = !expanded }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.friendName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(rec.timestamp, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            BadgePill(rec.status)
                            Icon(
                                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                        }
                        Text(rec.instruction, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        AnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rec.transcript.forEach { msg ->
                                    MessageBubble(msg, rec.friendName)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    var ownerName by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var geminiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var backendUrl by remember(settings.backendUrl) { mutableStateOf(settings.backendUrl) }
    var voiceEnabled by remember(settings.voiceEnabled) { mutableStateOf(settings.voiceEnabled) }
    var darkTheme by remember(settings.darkTheme) { mutableStateOf(settings.darkTheme) }

    var testingGemini by remember { mutableStateOf(false) }
    var geminiTestResult by remember { mutableStateOf<ConnectionCheckResult?>(null) }
    var testingBackend by remember { mutableStateOf(false) }
    var backendTestResult by remember { mutableStateOf<ConnectionCheckResult?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("التفعيل الحقيقي والإعدادات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("اسمك (اللي يعرّف به الوكيل نفسه)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("مفتاح Gemini API (مجاني — للهجة العراقية الحقيقية)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            testingGemini = true
                            geminiTestResult = AiService.testGeminiKey(geminiKey)
                            testingGemini = false
                        }
                    },
                    enabled = !testingGemini,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (testingGemini) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("اختبار مفتاح Gemini العراقي الآن", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                geminiTestResult?.let { res ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (res.ok) EmeraldPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = res.message,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            fontSize = 12.sp,
                            color = if (res.ok) EmeraldPrimary else MaterialTheme.colorScheme.error
                        )
                    }
                }

                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text("رابط خادم Twilio / المكالمة المباشرة (اختياري)") },
                    placeholder = { Text("https://your-tunnel.trycloudflare.com", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                if (backendUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                testingBackend = true
                                backendTestResult = AiService.testBackendUrl(backendUrl)
                                testingBackend = false
                            }
                        },
                        enabled = !testingBackend,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (testingBackend) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("اختبار اتصال الخادم و Twilio", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    backendTestResult?.let { res ->
                        Text(
                            text = res.message,
                            fontSize = 12.sp,
                            color = if (res.ok) EmeraldPrimary else MaterialTheme.colorScheme.error
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("النطق الصوتي العربي (TTS)", fontSize = 14.sp)
                    Switch(checked = voiceEnabled, onCheckedChange = { voiceEnabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الوضع الليلي الأنيق", fontSize = 14.sp)
                    Switch(checked = darkTheme, onCheckedChange = { darkTheme = it })
                }

                Button(
                    onClick = {
                        onSave(
                            AppSettings(
                                ownerName = ownerName.trim().ifBlank { "أحمد" },
                                geminiApiKey = geminiKey.trim(),
                                backendUrl = backendUrl.trim(),
                                voiceEnabled = voiceEnabled,
                                darkTheme = darkTheme
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("حفظ الإعدادات", fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("معلومة صادقة ومهمة عن المكالمات:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "• واتساب لا يسمح بعمل مكالمات صوتية آلية بالذكاء الاصطناعي من حساب شخصي، لكن التطبيق يولّد الرسالة باللهجة العراقية ويرسلها مباشرة لمحادثة صديقك الحقيقية بضغطة واحدة.\n" +
                        "• لا يوجد رقم هاتف مجاني حقيقي يتصل بكل أرقام العراق بلا قيود؛ Twilio Trial يعطيك رقماً أمريكياً تجريبياً مجانياً للأرقام الموثقة فقط.\n" +
                        "• أضف مفتاح Gemini المجاني من (aistudio.google.com/apikey) ثم اضغط «اختبار» لتفعيل اللهجة العراقية الحقيقية.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage, friendName: String) {
    when (msg.role) {
        MessageRole.AGENT -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("وكيلك الذكي", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(2.dp))
                    Text(msg.text, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
        MessageRole.FRIEND -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(friendName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(2.dp))
                    Text(msg.text, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
        MessageRole.WHISPER -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "همس خفي (مخفي عن الصديق): ${msg.text}",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
private fun AddFriendDialog(
    onDismiss: () -> Unit,
    onAdd: (Friend) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("صديق") }
    var tone by remember { mutableStateOf("عراقي دارج ودي وطبيعي") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("إضافة رقم حقيقي", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, singleLine = true)
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("الرقم (077... أو +964...)") },
                    singleLine = true
                )
                OutlinedTextField(value = relation, onValueChange = { relation = it }, label = { Text("العلاقة") }, singleLine = true)
                OutlinedTextField(value = tone, onValueChange = { tone = it }, label = { Text("النبرة والأسلوب") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظة ذكية عنه") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && phone.isNotBlank()) {
                        onAdd(
                            Friend(
                                id = "f_${System.currentTimeMillis()}",
                                name = name.trim(),
                                phone = normalizeIraqiPhone(phone),
                                relation = relation.trim().ifBlank { "صديق" },
                                tone = tone.trim().ifBlank { "عراقي دارج ودي" },
                                notes = notes.trim()
                            )
                        )
                    }
                }
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable { onClick() },
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BadgePill(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$label:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        Text(value, fontSize = 12.sp)
    }
}

private fun readPickedContact(context: Context, uri: Uri): Pair<String, String>? {
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )
    return runCatching {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0)?.trim().orEmpty().ifBlank { "صديق" }
                val phone = cursor.getString(1)?.trim().orEmpty()
                if (phone.isNotBlank()) name to phone else null
            } else null
        }
    }.getOrNull()
}

private fun normalizeIraqiPhone(raw: String): String {
    val digits = raw.replace(Regex("[^0-9+]"), "")
    return when {
        digits.startsWith("+") -> digits
        digits.startsWith("00") -> "+${digits.drop(2)}"
        digits.startsWith("964") -> "+$digits"
        digits.startsWith("07") && digits.length >= 10 -> "+964${digits.drop(1)}"
        else -> digits
    }
}

private fun openWhatsApp(context: Context, phone: String, message: String) {
    val cleanPhone = normalizeIraqiPhone(phone).replace("+", "").replace(" ", "")
    val encoded = URLEncoder.encode(message, "UTF-8")
    val url = "https://wa.me/$cleanPhone?text=$encoded"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, "تطبيق واتساب غير متاح، تم نسخ الرسالة", Toast.LENGTH_SHORT).show()
            copyText(context, message)
        }
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("RannatiAI", text))
}
