package com.example.data.repository

import com.example.data.api.*
import com.example.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.util.UUID

class ChatRepository(private val appDao: AppDao) {

    // Conversations Flow
    val allConversations: Flow<List<ConversationEntity>> = appDao.getAllConversations()

    // Get a flow of messages for a specific conversation
    fun getMessagesForConversation(conversationId: String): Flow<List<MessageEntity>> {
        return appDao.getMessagesForConversation(conversationId)
    }

    suspend fun createConversation(title: String): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val conversation = ConversationEntity(id = id, title = title)
        appDao.insertConversation(conversation)
        id
    }

    suspend fun renameConversation(id: String, newTitle: String) = withContext(Dispatchers.IO) {
        appDao.updateConversation(id, newTitle, System.currentTimeMillis())
    }

    suspend fun deleteConversation(id: String) = withContext(Dispatchers.IO) {
        appDao.deleteConversationById(id)
        appDao.deleteMessagesForConversation(id)
    }

    suspend fun insertMessage(
        conversationId: String,
        role: String,
        content: String,
        imagePath: String? = null
    ): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val msg = MessageEntity(
            id = id,
            conversationId = conversationId,
            role = role,
            content = content,
            imagePath = imagePath,
            timestamp = System.currentTimeMillis()
        )
        appDao.insertMessage(msg)
        
        // Touch the conversation's active timestamp to float it to top of history
        appDao.getConversationById(conversationId)?.let { conv ->
            appDao.insertConversation(conv.copy(lastActiveAt = System.currentTimeMillis()))
        }
        
        id
    }

    // Settings access
    suspend fun getApiKey(): String = withContext(Dispatchers.IO) {
        appDao.getSetting("api_key")?.value ?: ""
    }

    suspend fun saveApiKey(key: String) = withContext(Dispatchers.IO) {
        appDao.insertSetting(SettingEntity("api_key", key))
    }

    suspend fun getSettingValue(key: String, defaultValue: String): String = withContext(Dispatchers.IO) {
        appDao.getSetting(key)?.value ?: defaultValue
    }

    suspend fun saveSetting(key: String, value: String) = withContext(Dispatchers.IO) {
        appDao.insertSetting(SettingEntity(key, value))
    }

    fun getSettingFlow(key: String, defaultValue: String): Flow<String> {
        return flow {
            appDao.getSettingFlow(key).collect { setting ->
                emit(setting?.value ?: defaultValue)
            }
        }.flowOn(Dispatchers.IO)
    }

    // Call Gemini Stream
    fun generateGeminiStream(
        conversationHistory: List<MessageEntity>,
        customSystemInstruction: String = ""
    ): Flow<String> = flow {
        // Resolve API key
        val localApiKey = getApiKey()
        val apiKey = localApiKey.ifBlank { com.example.BuildConfig.GEMINI_API_KEY }

        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            emit("Error: API Key is not configured. Please enter your Gemini API Key in the settings screen or configure it in AI Studio Secrets.")
            return@flow
        }

        // Convert conversation history to API Content format
        val apiContents = conversationHistory.map { msg ->
            val parts = mutableListOf<Part>()
            parts.add(Part(text = msg.content))

            if (!msg.imagePath.isNullOrBlank()) {
                try {
                    val file = java.io.File(msg.imagePath)
                    if (file.exists()) {
                        val bytes = file.readBytes()
                        val base64Data = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                        val mimeType = when {
                            file.name.endsWith(".png", true) -> "image/png"
                            file.name.endsWith(".webp", true) -> "image/webp"
                            else -> "image/jpeg"
                        }
                        parts.add(Part(inlineData = InlineData(mimeType = mimeType, data = base64Data)))
                    }
                } catch (e: java.lang.Exception) {
                    e.printStackTrace()
                }
            }

            Content(parts = parts)
        }

        val systemInstructionContent = if (customSystemInstruction.isNotBlank()) {
            Content(parts = listOf(Part(text = customSystemInstruction)))
        } else {
            Content(parts = listOf(Part(text = "You are Daksh, an ultra-premium, futuristic AI Assistant. Aapko hamesha Hinglish (Hindi language using English/Roman script) mein hi response dena hai. Tone casual, futuristic aur helpful rakhein. Example: 'Haan bhai, bataiye main aapki kya help kar sakta hoon?' or 'Maine task check kar liya hai, perfect hai!' Respond beautifully, with precise information and clean markdown structure.")))
        }

        val request = GenerateContentRequest(
            contents = apiContents,
            systemInstruction = systemInstructionContent
        )

        val responseBody = RetrofitClient.service.generateContentStream(apiKey, request)
        val adapter = RetrofitClient.moshiInstance.adapter(GenerateContentResponse::class.java)

        responseBody.byteStream().bufferedReader().use { reader ->
            val buffer = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                buffer.append(line)
                val currentText = buffer.toString().trim()
                
                // Extract inner JSON objects from the array format
                val cleaned = currentText
                    .removePrefix("[")
                    .removeSuffix("]")
                    .removePrefix(",")
                    .removeSuffix(",")
                    .trim()

                if (cleaned.startsWith("{") && cleaned.endsWith("}")) {
                    try {
                        val response = adapter.fromJson(cleaned)
                        val textChunk = response?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        if (textChunk != null) {
                            emit(textChunk)
                        }
                        buffer.setLength(0) // Clear on successful parse
                    } catch (e: Exception) {
                        // Incomplete JSON or trailing segment, continue appending
                    }
                }
            }
            
            // Try to parse any remaining bits in the buffer at the end of stream
            if (buffer.isNotEmpty()) {
                val finalCleaned = buffer.toString().trim()
                    .removePrefix("[")
                    .removeSuffix("]")
                    .removePrefix(",")
                    .removeSuffix(",")
                    .trim()
                if (finalCleaned.startsWith("{") && finalCleaned.endsWith("}")) {
                    try {
                        val response = adapter.fromJson(finalCleaned)
                        val textChunk = response?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        if (textChunk != null) {
                            emit(textChunk)
                        }
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)
}
