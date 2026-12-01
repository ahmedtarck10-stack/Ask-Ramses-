package com.example.data.repository

import com.example.data.db.ChatDao
import com.example.data.model.ChatMessage
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatSession
import com.example.data.model.ChatSessionSummary
import com.example.data.model.GroundingSource
import com.example.data.model.MessageSender
import com.example.data.model.RoomMessageSearchHit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Room-backed Repository abstracting persistent local chat sessions,
 * chronological message streams, session summaries, and full-text history search.
 */
class ChatHistoryRepository(
    private val chatDao: ChatDao
) {
    val allSessions: Flow<List<ChatSession>> = chatDao.getAllSessions()

    val sessionSummaries: Flow<Map<String, ChatSessionSummary>> = chatDao.getAllSessionSummaries()
        .map { list -> list.associateBy { it.sessionId } }

    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessage>> {
        return chatDao.getMessagesForSession(sessionId).map { entities ->
            entities.map { it.toDomainModel() }.distinctBy { it.id }
        }
    }

    suspend fun getMessagesForSessionOnce(sessionId: String): List<ChatMessage> {
        return chatDao.getMessagesForSessionList(sessionId)
            .map { it.toDomainModel() }
            .distinctBy { it.id }
    }

    fun searchMessagesByQuery(query: String): Flow<Map<String, RoomMessageSearchHit>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return flowOf(emptyMap())
        return chatDao.searchMessagesContent(trimmed).map { hits ->
            val bySession = LinkedHashMap<String, RoomMessageSearchHit>()
            for (hit in hits) {
                if (!bySession.containsKey(hit.sessionId)) {
                    bySession[hit.sessionId] = hit
                }
            }
            bySession
        }
    }

    suspend fun getAllSessionsList(): List<ChatSession> = chatDao.getAllSessionsList()

    suspend fun getSessionById(sessionId: String): ChatSession? = chatDao.getSessionById(sessionId)

    suspend fun getMessageCountForSession(sessionId: String): Int = chatDao.getMessageCountForSession(sessionId)

    suspend fun getMostRecentNonEmptySession(): ChatSession? = chatDao.getMostRecentNonEmptySession()

    suspend fun insertSession(session: ChatSession) = chatDao.insertSession(session)

    suspend fun ensureSessionExists(session: ChatSession) = chatDao.insertSessionIfAbsent(session)

    suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAt: Long) {
        chatDao.updateSessionTitleAndTimestamp(sessionId, title, updatedAt)
    }

    suspend fun updateSessionTimestamp(sessionId: String, updatedAt: Long) {
        chatDao.updateSessionTimestamp(sessionId, updatedAt)
    }

    suspend fun renameSession(sessionId: String, title: String) = chatDao.renameSession(sessionId, title)

    suspend fun setSessionPinned(sessionId: String, isPinned: Boolean) {
        chatDao.setSessionPinned(sessionId, isPinned)
    }

    suspend fun deleteSessionAndMessages(sessionId: String) {
        chatDao.deleteSession(sessionId)
        chatDao.deleteMessagesForSession(sessionId)
    }

    suspend fun insertMessage(message: ChatMessageEntity) = chatDao.insertMessage(message)

    suspend fun deleteMessage(messageId: String) = chatDao.deleteMessage(messageId)

    suspend fun clearAllHistory() {
        chatDao.clearAllMessages()
        chatDao.clearAllSessions()
    }

    private fun ChatMessageEntity.toDomainModel(): ChatMessage {
        return ChatMessage(
            id = id,
            sender = if (sender == "USER") MessageSender.USER else MessageSender.RAMSES,
            text = text,
            timestamp = timestamp,
            imageBase64 = imageBase64,
            groundingSources = GroundingSource.fromJsonString(groundingSourcesJson),
            isVoiceResponse = isVoiceResponse,
            isError = isError,
            responderPersona = responderPersona
        )
    }
}
