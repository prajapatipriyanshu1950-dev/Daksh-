package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user" or "model"
    val content: String,
    val imagePath: String? = null, // Path to loaded image if any
    val timestamp: Long = System.currentTimeMillis()
)
