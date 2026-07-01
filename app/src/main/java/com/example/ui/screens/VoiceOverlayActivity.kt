package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppDatabase
import com.example.data.repository.ChatRepository
import com.example.service.AutomationTask
import com.example.service.DakshAutomationService
import com.example.ui.components.TextToSpeechHelper
import com.example.ui.theme.DakshTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import java.util.UUID
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

class VoiceOverlayActivity : ComponentActivity() {

    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var ttsHelper: TextToSpeechHelper
    private lateinit var repository: ChatRepository
    private val activityScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Voice recognition states
    private val recognizedText = MutableStateFlow("Suno... Main sun raha hoon!")
    private val isListening = MutableStateFlow(true)
    private val activeCommandMode = MutableStateFlow<String?>(null) // e.g. "YouTube", "WhatsApp", "Media"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize helpers
        ttsHelper = TextToSpeechHelper(this)
        val database = AppDatabase.getDatabase(application)
        repository = ChatRepository(database.appDao())

        // Initialize SpeechRecognizer
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                recognizedText.value = "Suno... Main sun raha hoon!"
                isListening.value = true
            }

            override fun onBeginningOfSpeech() {
                recognizedText.value = "Listening carefully..."
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Can be used for live wave updates
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListening.value = false
                recognizedText.value = "Processing query..."
            }

            override fun onError(error: Int) {
                isListening.value = false
                recognizedText.value = "Sorry, voice samajh nahi aayi. Dubara try karo."
                ttsHelper.speak("Sorry, mujhe sunne mein dikkat hui. Ek baar fir se boliye.")
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val voiceQuery = matches?.firstOrNull()
                if (!voiceQuery.isNullOrBlank()) {
                    recognizedText.value = voiceQuery
                    processVoiceCommand(voiceQuery)
                } else {
                    recognizedText.value = "Nahi suna. Kuch boliye!"
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        startListening()

        setContent {
            val queryText by recognizedText.collectAsState()
            val listening by isListening.collectAsState()
            val cmdMode by activeCommandMode.collectAsState()

            DakshTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.75f))
                        .clickable { finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    // Botton Sheet Translucent Style Voice Panel
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .clickable(enabled = false) {}, // Stop close click propagation
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F111E).copy(alpha = 0.95f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Upper Close Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cmdMode ?: "DAKSH VOICE OS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp,
                                    color = NeonCyan
                                )
                                IconButton(onClick = { finish() }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close overlay",
                                        tint = Color.White.copy(alpha = 0.6f)
                                    )
                                }
                            }

                            // Pulsing voice circle
                            VoicePulsingCircle(isListening = listening)

                            // Transcript text display
                            Text(
                                text = "\"$queryText\"",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )

                            // Informative Hinglish guidelines label
                            Text(
                                text = "Boliye: 'Play lo-fi on YouTube' ya 'Send message to Mom' ya 'Pause music'...",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.5f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Speech recognition failed to start", Toast.LENGTH_SHORT).show()
        }
    }

    private fun processVoiceCommand(query: String) {
        val normalized = query.lowercase()

        // 1. YouTube Automation
        if (normalized.contains("youtube") && (normalized.contains("play") || normalized.contains("search"))) {
            activeCommandMode.value = "YOUTUBE SYSTEM AUTOMATION"
            // Extract query keyword
            val videoQuery = when {
                normalized.contains("play") -> normalized.substringAfter("play").replace("on youtube", "").trim()
                normalized.contains("search") -> normalized.substringAfter("search").replace("on youtube", "").trim()
                else -> "lo-fi music"
            }
            
            activityScope.launch {
                val hinglishResponse = "Theek hai! Main YouTube open karke '$videoQuery' play kar raha hoon."
                ttsHelper.speak(hinglishResponse)
                recognizedText.value = hinglishResponse
                delay(2000)
                
                // Dispatch automation command
                DakshAutomationService.taskQueue.emit(AutomationTask.YouTubeSearchAndPlay(videoQuery))
                finish()
            }
            return
        }

        // 2. WhatsApp Automation
        if (normalized.contains("whatsapp") || normalized.contains("message") || normalized.contains("send")) {
            activeCommandMode.value = "WHATSAPP SYSTEM AUTOMATION"
            // Simple parsing to detect contact and text
            // e.g. "Send message to Mom saying I am late"
            var contact = "Mom"
            var message = "Aapko automate kiya hai!"

            if (normalized.contains("to")) {
                val afterTo = normalized.substringAfter("to")
                contact = afterTo.substringBefore("saying").substringBefore("message").trim()
            }
            if (normalized.contains("saying")) {
                message = normalized.substringAfter("saying").trim()
            } else if (normalized.contains("message")) {
                message = normalized.substringAfter("message").trim()
            }

            val finalContact = contact.capitalize()
            val finalMessage = message

            activityScope.launch {
                val hinglishResponse = "Ji bilkul! WhatsApp par $finalContact ko message bhej raha hoon: '$finalMessage'."
                ttsHelper.speak(hinglishResponse)
                recognizedText.value = hinglishResponse
                delay(2500)

                // Dispatch automation command
                DakshAutomationService.taskQueue.emit(AutomationTask.WhatsAppSendMessage(finalContact, finalMessage))
                finish()
            }
            return
        }

        // 3. Global Media Control
        val isMediaCmd = normalized.contains("pause") || normalized.contains("play") || 
                         normalized.contains("skip") || normalized.contains("next") || 
                         normalized.contains("previous") || normalized.contains("forward") || 
                         normalized.contains("rewind")

        if (isMediaCmd) {
            activeCommandMode.value = "MEDIA CONTROLLER"
            val action = when {
                normalized.contains("pause") -> "pause"
                normalized.contains("play") -> "play"
                normalized.contains("skip") || normalized.contains("next") -> "next"
                normalized.contains("previous") || normalized.contains("back") -> "previous"
                normalized.contains("forward") -> "forward"
                normalized.contains("rewind") -> "rewind"
                else -> "play"
            }

            activityScope.launch {
                val response = "Media $action action process kar diya hai!"
                ttsHelper.speak(response)
                recognizedText.value = response
                
                DakshAutomationService.taskQueue.emit(AutomationTask.GlobalMediaAction(action))
                delay(1200)
                finish()
            }
            return
        }

        // 4. Default: Standard LLM Query executed in Hinglish
        activeCommandMode.value = "DAKSH NEURAL BOT"
        activityScope.launch {
            recognizedText.value = "Daksh neural brain se connect kar raha hoon..."
            
            // Get standard API response, instructing the prompt to respond in Hinglish
            try {
                val apiKey = repository.getApiKey()
                if (apiKey.isBlank()) {
                    val response = "Aapne Settings mein API key enter nahi ki hai. Pehle API key save kariye!"
                    ttsHelper.speak(response)
                    recognizedText.value = response
                    delay(3000)
                    finish()
                    return@launch
                }

                val streamingFlow = repository.generateGeminiStream(
                    conversationHistory = listOf(
                        com.example.data.local.MessageEntity(
                            id = UUID.randomUUID().toString(),
                            conversationId = "voice_temp",
                            role = "user",
                            content = "$query (Remember: ALWAYS respond back to me in Hinglish Roman Script format!)",
                            timestamp = System.currentTimeMillis()
                        )
                    ),
                    customSystemInstruction = "Aap Daksh voice assistant hain. Aapko humesha Hinglish (Hindi text in English alphabet script) mein hi response dena hai. Keep responses under 2 sentences so they are perfect for voice output."
                )

                val fullText = StringBuilder()
                streamingFlow.collect { chunk ->
                    fullText.append(chunk)
                    recognizedText.value = fullText.toString()
                }

                val finalResponse = fullText.toString().trim()
                if (finalResponse.isNotEmpty()) {
                    ttsHelper.speak(finalResponse)
                    // Wait for voice playback to finish or at least start comfortably
                    delay(5000)
                }
            } catch (e: Exception) {
                val errText = "Error occurred: ${e.localizedMessage ?: "Network issue"}"
                recognizedText.value = errText
                ttsHelper.speak("Kuch problem aayi network mein, please baad mein try karein.")
                delay(2000)
            } finally {
                finish()
            }
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        speechRecognizer?.destroy()
        ttsHelper.shutdown()
        super.onDestroy()
    }
}

@Composable
fun VoicePulsingCircle(isListening: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scaleAnim by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = if (isListening) 1.3f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val alphaAnim by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = if (isListening) 0.5f else 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .size(120.dp),
        contentAlignment = Alignment.Center
    ) {
        // Glowing Pulse rings
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(alphaAnim)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(NeonCyan, Color.Transparent),
                    )
                )
        )

        Box(
            modifier = Modifier
                .size(70.dp * scaleAnim)
                .alpha(alphaAnim + 0.1f)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(NeonViolet, NeonCyan)
                    )
                )
        )

        // Mic Button
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = Color(0xFF0F111E),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
