package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: ChatRepository

    // Conversation lists
    val conversations: StateFlow<List<ConversationEntity>>

    // Selected conversation ID
    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId.asStateFlow()

    // Current conversation messages
    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    // Loading & Streaming states
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Current streaming response token chunk
    private val _streamingMessage = MutableStateFlow<String?>(null)
    val streamingMessage: StateFlow<String?> = _streamingMessage.asStateFlow()

    // Search query
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Settings
    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _systemInstruction = MutableStateFlow("")
    val systemInstruction: StateFlow<String> = _systemInstruction.asStateFlow()

    private val _darkModeEnabled = MutableStateFlow(true) // Default dark mode
    val darkModeEnabled: StateFlow<Boolean> = _darkModeEnabled.asStateFlow()

    private val _ttsEnabled = MutableStateFlow(false)
    val ttsEnabled: StateFlow<Boolean> = _ttsEnabled.asStateFlow()

    private var messagesJob: Job? = null
    private var streamingJob: Job? = null

    init {
        val database = AppDatabase.getDatabase(application)
        repository = ChatRepository(database.appDao())

        // Wire up conversations flow
        conversations = repository.allConversations
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        // Observe current conversation id and update messages list
        viewModelScope.launch {
            _currentConversationId.collect { id ->
                messagesJob?.cancel()
                if (id != null) {
                    messagesJob = viewModelScope.launch {
                        repository.getMessagesForConversation(id).collect { list ->
                            _messages.value = list
                        }
                    }
                } else {
                    _messages.value = emptyList()
                }
            }
        }

        // Load settings
        viewModelScope.launch {
            _apiKey.value = repository.getApiKey()
            _systemInstruction.value = repository.getSettingValue("system_instruction", "")
            _darkModeEnabled.value = repository.getSettingValue("dark_mode", "true").toBoolean()
            _ttsEnabled.value = repository.getSettingValue("tts_enabled", "false").toBoolean()
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectConversation(id: String?) {
        _currentConversationId.value = id
    }

    fun createNewChat(title: String) {
        viewModelScope.launch {
            val id = repository.createConversation(title)
            _currentConversationId.value = id
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(id, newTitle)
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            repository.deleteConversation(id)
            if (_currentConversationId.value == id) {
                _currentConversationId.value = null
            }
        }
    }

    fun saveApiKey(key: String) {
        viewModelScope.launch {
            repository.saveApiKey(key)
            _apiKey.value = key
        }
    }

    fun saveSystemInstruction(text: String) {
        viewModelScope.launch {
            repository.saveSetting("system_instruction", text)
            _systemInstruction.value = text
        }
    }

    fun saveDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.saveSetting("dark_mode", enabled.toString())
            _darkModeEnabled.value = enabled
        }
    }

    fun saveTtsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.saveSetting("tts_enabled", enabled.toString())
            _ttsEnabled.value = enabled
        }
    }

    fun sendMessage(text: String, selectedImageFile: File? = null) {
        val convId = _currentConversationId.value ?: return
        if (text.isBlank() && selectedImageFile == null) return

        viewModelScope.launch {
            _isLoading.value = true

            // Copy selected image to app's private files if present
            var savedImagePath: String? = null
            if (selectedImageFile != null && selectedImageFile.exists()) {
                try {
                    val targetDir = File(getApplication<Application>().filesDir, "chat_images")
                    if (!targetDir.exists()) targetDir.mkdirs()
                    val targetFile = File(targetDir, "img_${System.currentTimeMillis()}.${selectedImageFile.extension}")
                    selectedImageFile.copyTo(targetFile, overwrite = true)
                    savedImagePath = targetFile.absolutePath
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Save user message to database
            repository.insertMessage(
                conversationId = convId,
                role = "user",
                content = text,
                imagePath = savedImagePath
            )

            // Prepare history for API call
            val currentHistory = _messages.value.toMutableList()
            // If the message hasn't loaded into _messages yet, make sure we append it for immediate context
            if (currentHistory.isEmpty() || currentHistory.last().content != text) {
                currentHistory.add(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "user",
                        content = text,
                        imagePath = savedImagePath,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }

            _streamingMessage.value = ""

            // Stream response from repository
            streamingJob = viewModelScope.launch {
                val fullResponseBuilder = StringBuilder()
                try {
                    repository.generateGeminiStream(
                        conversationHistory = currentHistory,
                        customSystemInstruction = _systemInstruction.value
                    ).collect { chunk ->
                        fullResponseBuilder.append(chunk)
                        _streamingMessage.value = fullResponseBuilder.toString()
                    }

                    // Save the complete streamed message
                    val finalResponse = fullResponseBuilder.toString().trim()
                    if (finalResponse.isNotEmpty()) {
                        repository.insertMessage(
                            conversationId = convId,
                            role = "model",
                            content = finalResponse
                        )
                    } else {
                        repository.insertMessage(
                            conversationId = convId,
                            role = "model",
                            content = "I'm sorry, I couldn't generate a response."
                        )
                    }
                } catch (e: Exception) {
                    val errorMessage = "Error: ${e.localizedMessage ?: "Unknown error occurred"}"
                    _streamingMessage.value = errorMessage
                    repository.insertMessage(
                        conversationId = convId,
                        role = "model",
                        content = errorMessage
                    )
                } finally {
                    _streamingMessage.value = null
                    _isLoading.value = false
                }
            }
        }
    }

    fun stopStreaming() {
        streamingJob?.cancel()
        _streamingMessage.value = null
        _isLoading.value = false
    }
}
