package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "chat_sessions")
data class ChatSession(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String = "محادثة جديدة",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val sender: String, // "USER" or "RAMSES"
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isVoiceResponse: Boolean = false,
    val isError: Boolean = false,
    val groundingSourcesJson: String = "",
    val imageBase64: String? = null,
    val responderPersona: String = ""
)

@Entity(tableName = "saved_bookmarks")
data class SavedBookmarkEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val messageId: String,
    val text: String,
    val responderPersona: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val category: String = ""
)

data class ChatSessionSummary(
    val sessionId: String,
    val messageCount: Int,
    val lastMessageText: String?,
    val lastMessageSender: String?,
    val lastMessageTimestamp: Long?
)

data class RoomMessageSearchHit(
    val sessionId: String,
    val messageId: String,
    val sender: String,
    val text: String,
    val timestamp: Long
)
