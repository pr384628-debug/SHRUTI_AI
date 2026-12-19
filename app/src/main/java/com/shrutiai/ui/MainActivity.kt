package com.shrutiai.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingListen = false

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingListen) { pendingListen = false; startSpeechRecognition() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            ShrutiApp(
                onSpeak = { speak(it) },
                onListen = { requestAndListen() }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.getDefault()
    }

    private fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shruti_tts")
    }

    private fun requestAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) startSpeechRecognition()
        else { pendingListen = true; micPermission.launch(Manifest.permission.RECORD_AUDIO) }
    }

    private fun startSpeechRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Shruti")
        }
        try { speechLauncher.launch(intent) } catch (_: Exception) { speak("Speech recognition is not available.") }
    }

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                lifecycleScope.launch {
                    val key = getSharedPreferences("shruti_settings", MODE_PRIVATE).getString("gemini_api_key", "") ?: ""
                    val response = if (key.isBlank()) ShrutiBrain.reply(spoken) else GeminiService.reply(key, spoken)
                    speak(response)
                    voiceText = spoken
                    voiceReply = response
                }
            }
        }
    }

    companion object {
        var voiceText by mutableStateOf("")
        var voiceReply by mutableStateOf("")
    }

    override fun onDestroy() {
        tts?.stop(); tts?.shutdown(); tts = null
        super.onDestroy()
    }
}

data class ChatMessage(val text: String, val fromShruti: Boolean)

object ShrutiBrain {
    fun reply(input: String): String {
        val s = input.trim().lowercase(Locale.ROOT)
        return when {
            s.contains("hey shruti") || s == "shruti" -> "Yes, Boss!"
            s.contains("hello") || s.contains("hi") || s.contains("नमस्ते") -> "Hello, Boss! I am Shruti AI."
            s.contains("time") || s.contains("समय") -> "You can check the current time on your device."
            s.contains("who are you") || s.contains("तुम कौन") -> "I am Shruti AI, your Android assistant."
            else -> "I heard: $input. AI service integration will be added in a later phase."
        }
    }
}

@Composable
fun ShrutiApp(onSpeak: (String) -> Unit, onListen: () -> Unit) {
    val bg = Color(0xFF07111F)
    val cyan = Color(0xFF43D9FF)
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("shruti_settings", android.content.Context.MODE_PRIVATE) }
    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf(ChatMessage("Hello, Boss! I am SHRUTI AI. How can I help?", true))) }
    val voiceText = MainActivity.voiceText
    val voiceReply = MainActivity.voiceReply

    LaunchedEffect(voiceText, voiceReply) {
        if (voiceText.isNotBlank() && messages.lastOrNull()?.text != voiceReply) {
            messages = messages + ChatMessage(voiceText, false) + ChatMessage(voiceReply, true)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = cyan, background = bg, surface = Color(0xFF101F32),
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(Modifier.fillMaxSize().background(bg).padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SHRUTI AI", color = cyan, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("ANDROID INTELLIGENCE • V1", color = Color.LightGray, fontSize = 11.sp)
                }
                Text("● ONLINE", color = Color(0xFF70F0A0), fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = apiKey, onValueChange = { apiKey = it; prefs.edit().putString("gemini_api_key", it).apply() },
                modifier = Modifier.fillMaxWidth(), label = { Text("Gemini API key (saved on device)") },
                placeholder = { Text("Paste API key") }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF10243A)),
                shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("S", color = cyan, fontSize = 64.sp, fontWeight = FontWeight.Black)
                    Text("Your AI assistant", color = Color.White, fontSize = 16.sp)
                    Text("Voice • Chat • Smart tools", color = Color.LightGray, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onListen) { Text("🎙  Speak to Shruti") }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("CONVERSATION", color = cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement =
                        if (msg.fromShruti) Arrangement.Start else Arrangement.End) {
                        Surface(color = if (msg.fromShruti) Color(0xFF142B43) else Color(0xFF075B79),
                            shape = RoundedCornerShape(14.dp)) {
                            Text(msg.text, Modifier.padding(12.dp), color = Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f), placeholder = { Text("Message Shruti…") },
                    singleLine = true)
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty()) {
                        messages = messages + ChatMessage(text, false)
                        input = ""
                        loading = true
                        scope.launch {
                            try {
                                val reply = if (apiKey.isBlank()) ShrutiBrain.reply(text) else GeminiService.reply(apiKey, text)
                                messages = messages + ChatMessage(reply, true)
                                onSpeak(reply)
                            } finally {
                                loading = false
                            }
                        }
                    }
                }, enabled = input.isNotBlank()) { Text("Send") }
            }
            if (loading) { Text("SHRUTI is thinking…", color = cyan, fontSize = 12.sp) }
            Text("PHASE 2 • Gemini AI • No Firebase", color = Color.Gray,
                fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
