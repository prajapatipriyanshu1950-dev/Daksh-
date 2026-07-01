package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.MessageEntity
import com.example.ui.components.MarkdownText
import com.example.ui.components.TextToSpeechHelper
import com.example.ui.components.glassModifier
import com.example.ui.components.neonGlowModifier
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import com.example.ui.viewmodel.ChatViewModel
import java.io.File
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    ttsHelper: TextToSpeechHelper,
    onToggleDrawer: () -> Unit,
    darkTheme: Boolean = true
) {
    val context = LocalContext.current
    val currentConvId by viewModel.currentConversationId.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val streamingText by viewModel.streamingMessage.collectAsState()
    val isTtsEnabled by viewModel.ttsEnabled.collectAsState()

    var textInput by remember { mutableStateOf("") }
    var selectedImageFile by remember { mutableStateOf<File?>(null) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()

    // Trigger Speech to Text Launcher
    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                textInput = spokenText
            }
        }
    }

    // Photo picker launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            selectedImageFile = getFileFromUri(context, uri)
        }
    }

    // Auto-scroll list when new messages or streaming chunks arrive
    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty() || !streamingText.isNullOrBlank()) {
            listState.animateScrollToItem(
                index = if (!streamingText.isNullOrBlank()) messages.size else messages.size - 1
            )
        }
    }

    // Vocalize responses automatically if TTS is enabled globally
    LaunchedEffect(messages.size) {
        if (isTtsEnabled && messages.isNotEmpty() && messages.last().role == "model") {
            ttsHelper.speak(messages.last().content)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // App Header Bar
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_daksh_logo),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column {
                        Text(
                            text = "DAKSH",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            color = if (darkTheme) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isLoading) "processing query..." else "online",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isLoading) NeonCyan else (if (darkTheme) Color.Green else Color(0xFF00AA00))
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onToggleDrawer) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Menu drawer",
                        tint = if (darkTheme) Color.White else Color.Black
                    )
                }
            },
            actions = {
                if (isLoading) {
                    IconButton(onClick = { viewModel.stopStreaming() }) {
                        Icon(
                            imageVector = Icons.Default.StopCircle,
                            contentDescription = "Stop stream",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            )
        )

        Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

        // Chat Container Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (currentConvId == null) {
                // Majestic Onboarding UI Dashboard
                OnboardingDashboard(
                    darkTheme = darkTheme,
                    onSampleSelected = { promptText ->
                        viewModel.createNewChat(promptText.take(18) + "...")
                        // Post brief delay, trigger message sending to ensure DB registers active ID
                        viewModel.sendMessage(promptText)
                    }
                )
            } else {
                // Messages Flow List
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages) { msg ->
                        MessageBubble(
                            message = msg,
                            darkTheme = darkTheme,
                            onPlayTts = { ttsHelper.speak(msg.content) }
                        )
                    }

                    // Active Streaming Answer Element
                    if (!streamingText.isNullOrBlank()) {
                        item {
                            StreamingBubble(
                                text = streamingText!!,
                                darkTheme = darkTheme
                            )
                        }
                    }

                    // Visual Loading Shimmer Dot Row
                    if (isLoading && streamingText.isNullOrBlank()) {
                        item {
                            ThinkingDotAnimation(darkTheme = darkTheme)
                        }
                    }
                }
            }
        }

        Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

        // Active Bottom Input controls
        if (currentConvId != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Selected multimodal image preview thumbnail
                AnimatedVisibility(
                    visible = selectedImageUri != null,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .wrapContentSize()
                            .glassModifier(RoundedCornerShape(12.dp), darkTheme = darkTheme)
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = selectedImageUri,
                            contentDescription = "Selected user image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                selectedImageUri = null
                                selectedImageFile = null
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear selected image",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Input layout row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Image Upload Button
                    IconButton(
                        onClick = {
                            imagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .glassModifier(CircleShape, borderWidth = 1.dp, darkTheme = darkTheme)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Select device image",
                            tint = if (darkTheme) NeonCyan else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Text Field input
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text("Ask Daksh anything...", fontSize = 14.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .glassModifier(RoundedCornerShape(24.dp), darkTheme = darkTheme)
                            .testTag("chat_input_text"),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (darkTheme) NeonCyan else MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        singleLine = false,
                        maxLines = 4,
                        trailingIcon = {
                            // Speech voice input trigger
                            IconButton(
                                onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Instruct Daksh...")
                                    }
                                    try {
                                        speechRecognizerLauncher.launch(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Microphone input error", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "Voice input voice-to-text",
                                    tint = if (darkTheme) NeonCyan else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    )

                    // Send Action Button
                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank() || selectedImageFile != null) {
                                viewModel.sendMessage(textInput, selectedImageFile)
                                textInput = ""
                                selectedImageUri = null
                                selectedImageFile = null
                            }
                        },
                        enabled = textInput.isNotBlank() || selectedImageFile != null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (textInput.isNotBlank() || selectedImageFile != null) {
                                    if (darkTheme) NeonViolet else MaterialTheme.colorScheme.primary
                                } else {
                                    if (darkTheme) Color(0xFF1F2231) else Color(0xFFE2E6F0)
                                }
                            )
                            .testTag("submit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send prompt query",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OnboardingDashboard(
    darkTheme: Boolean,
    onSampleSelected: (String) -> Unit
) {
    val samplePrompts = listOf(
        "Design an ultra-premium cyberpunk workspace layout in detail.",
        "Write an optimized Kotlin coroutine stream mapping handler.",
        "Create an immersive sci-fi micro-story in 3 paragraphs.",
        "Explain quantum cryptography protocols in simple words."
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Glowing brand halo visual
        Box(
            modifier = Modifier
                .size(90.dp)
                .neonGlowModifier(NeonCyan, 35f)
                .clip(CircleShape)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_daksh_logo),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Welcome to Daksh",
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            color = if (darkTheme) Color.White else Color.Black,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Your elite cybernetic companion powered by the neural layers of Gemini.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "STARTING TEMPLATES",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            color = if (darkTheme) NeonCyan else NeonViolet,
            modifier = Modifier.align(Alignment.Start)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Grid listing prompt chips
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            samplePrompts.forEach { prompt ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassModifier(RoundedCornerShape(14.dp), darkTheme = darkTheme)
                        .clickable { onSampleSelected(prompt) },
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = prompt,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            lineHeight = 18.sp
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowForward,
                            contentDescription = null,
                            tint = if (darkTheme) NeonCyan else NeonViolet,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: MessageEntity,
    darkTheme: Boolean,
    onPlayTts: () -> Unit
) {
    val isUser = message.role == "user"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            // AI logo avatar
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_daksh_logo),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            // Container for user or model bubbles
            Box(
                modifier = if (isUser) {
                    Modifier
                        .clip(RoundedCornerShape(16.dp, 16.dp, 2.dp, 16.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(NeonViolet, DeepIndigo)
                            )
                        )
                        .padding(12.dp)
                } else {
                    Modifier
                        .glassModifier(RoundedCornerShape(16.dp, 16.dp, 16.dp, 2.dp), borderWidth = 1.dp, darkTheme = darkTheme)
                        .padding(12.dp)
                }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Selected user image within the bubble
                    if (!message.imagePath.isNullOrBlank()) {
                        val imgFile = File(message.imagePath)
                        if (imgFile.exists()) {
                            AsyncImage(
                                model = imgFile,
                                contentDescription = "User submitted image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }

                    if (isUser) {
                        Text(
                            text = message.content,
                            color = Color.White,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    } else {
                        MarkdownText(
                            text = message.content,
                            darkTheme = darkTheme
                        )
                    }
                }
            }

            // Individual TTS speaker triggers for AI answers
            if (!isUser) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onPlayTts,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = "Vocalize",
                            tint = if (darkTheme) NeonCyan.copy(alpha = 0.6f) else NeonViolet.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StreamingBubble(
    text: String,
    darkTheme: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(end = 8.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_daksh_logo),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .glassModifier(RoundedCornerShape(16.dp, 16.dp, 16.dp, 2.dp), borderWidth = 1.dp, darkTheme = darkTheme)
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MarkdownText(
                    text = text,
                    darkTheme = darkTheme,
                    modifier = Modifier.weight(1f, fill = false)
                )

                // Typing blinking block cursor
                val transition = rememberInfiniteTransition(label = "cursor")
                val alphaAnim by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(400, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "cursor_opacity"
                )

                Box(
                    modifier = Modifier
                        .size(width = 8.dp, height = 15.dp)
                        .alpha(alphaAnim)
                        .background(if (darkTheme) NeonCyan else NeonViolet)
                )
            }
        }
    }
}

@Composable
fun ThinkingDotAnimation(darkTheme: Boolean) {
    val dots = listOf(
        remember { Animatable(0.2f) },
        remember { Animatable(0.2f) },
        remember { Animatable(0.2f) }
    )

    dots.forEachIndexed { idx, anim ->
        LaunchedEffect(anim) {
            // Stagger animation timing of each dot to form a wave
            delay(idx * 200L)
            anim.animateTo(
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, easing = EaseInOutSine),
                    repeatMode = RepeatMode.Reverse
                )
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .glassModifier(RoundedCornerShape(12.dp), darkTheme = darkTheme)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                dots.forEach { anim ->
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(anim.value)
                            .clip(CircleShape)
                            .background(if (darkTheme) NeonCyan else NeonViolet)
                    )
                }
            }
        }
    }
}

// Helper to extract File paths from content Uri picker events
fun getFileFromUri(context: Context, uri: Uri): File? {
    try {
        val resolver = context.contentResolver
        val mimeMap = android.webkit.MimeTypeMap.getSingleton()
        val ext = mimeMap.getExtensionFromMimeType(resolver.getType(uri)) ?: "jpg"
        val tempFile = File.createTempFile("selected_media", ".$ext", context.cacheDir)
        resolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return tempFile
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return null
}
