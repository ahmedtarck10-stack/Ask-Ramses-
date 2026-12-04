package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatSession
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class FirestoreChatRepository(
    private val db: FirebaseFirestore?
) {
    companion object {
        private const val TAG = "FirestoreChatRepo"

        @Volatile
        private var instance: FirestoreChatRepository? = null

        fun getInstance(context: Context): FirestoreChatRepository {
            return instance ?: synchronized(this) {
                val appCtx = context.applicationContext ?: context
                val firestore = runCatching {
                    if (!com.example.firebase.ensureFirebaseInitialized(appCtx)) {
                        null
                    } else {
                        val dbIdRes = appCtx.resources.getIdentifier(
                            "firestore_database_id",
                            "string",
                            appCtx.packageName
                        )
                        val dbId = if (dbIdRes != 0) appCtx.getString(dbIdRes).trim() else ""
                        if (dbId.isNotBlank()) {
                            FirebaseFirestore.getInstance(dbId)
                        } else {
                            FirebaseFirestore.getInstance()
                        }
                    }
                }.onFailure {
                    Log.w(TAG, "Cloud Firestore unavailable for chat sync: ${it.message}")
                }.getOrNull()
                instance ?: FirestoreChatRepository(firestore).also { instance = it }
            }
        }
    }

    suspend fun syncUserProfile(user: FirebaseUser) {
        val firestore = db ?: return
        val path = "users/${user.uid}"
        try {
            val userDoc = firestore.collection("users").document(user.uid)
            val existingSnap = userDoc.get().await()
            val data = mutableMapOf<String, Any>(
                "uid" to user.uid,
                "displayName" to (user.displayName ?: "زائر ملكي").take(100),
                "lastActiveAt" to FieldValue.serverTimestamp()
            )
            if (!existingSnap.exists() || existingSnap.getTimestamp("createdAt") == null) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            user.email?.takeIf { it.isNotBlank() }?.let { data["email"] = it.take(254) }
            user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let { data["photoUrl"] = it.take(1024) }

            userDoc.set(data, SetOptions.merge()).await()
            Log.d(TAG, "User profile synced to Firestore: ${user.uid}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun saveSession(session: ChatSession, userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions/${session.id}"
        try {
            val sessionDoc = firestore.collection("users").document(userId)
                .collection("sessions").document(session.id)

            val existingSnap = sessionDoc.get().await()
            val data = mutableMapOf<String, Any>(
                "id" to session.id,
                "userId" to userId,
                "title" to session.title.ifBlank { "محادثة مع رمسيس" }.take(200),
                "isPinned" to session.isPinned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingSnap.exists() || existingSnap.getTimestamp("createdAt") == null) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }

            sessionDoc.set(data, SetOptions.merge()).await()
            Log.d(TAG, "Session synced to Firestore: ${session.id}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    /**
     * Upserts session title and updatedAt without overwriting existing createdAt.
     * Safe even if the user signed in mid-session before the session document existed in Firestore.
     */
    suspend fun upsertSessionMetadata(sessionId: String, title: String, userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions/$sessionId"
        try {
            val sessionDoc = firestore.collection("users").document(userId)
                .collection("sessions").document(sessionId)

            val existingSnap = sessionDoc.get().await()
            val data = mutableMapOf<String, Any>(
                "id" to sessionId,
                "userId" to userId,
                "title" to title.ifBlank { "محادثة مع رمسيس" }.take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingSnap.exists() || existingSnap.getTimestamp("createdAt") == null) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            sessionDoc.set(data, SetOptions.merge()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun renameSession(sessionId: String, newTitle: String, userId: String) {
        upsertSessionMetadata(sessionId = sessionId, title = newTitle, userId = userId)
    }

    suspend fun setSessionPinned(sessionId: String, title: String, isPinned: Boolean, userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions/$sessionId"
        try {
            val sessionDoc = firestore.collection("users").document(userId)
                .collection("sessions").document(sessionId)
            val existingSnap = sessionDoc.get().await()
            val data = mutableMapOf<String, Any>(
                "id" to sessionId,
                "userId" to userId,
                "title" to title.ifBlank { "محادثة مع رمسيس" }.take(200),
                "isPinned" to isPinned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingSnap.exists() || existingSnap.getTimestamp("createdAt") == null) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            sessionDoc.set(data, SetOptions.merge()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun deleteSession(sessionId: String, userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions/$sessionId"
        try {
            val sessionDoc = firestore.collection("users").document(userId)
                .collection("sessions").document(sessionId)

            // Delete subcollection messages first so no orphaned message documents remain
            val messagesSnap = sessionDoc.collection("messages").get().await()
            for (slice in messagesSnap.documents.chunked(400)) {
                val batch = firestore.batch()
                slice.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }

            sessionDoc.delete().await()
            Log.d(TAG, "Session and messages deleted from Firestore: $sessionId")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    suspend fun clearAllSessions(userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions"
        try {
            val sessionsSnap = firestore.collection("users").document(userId)
                .collection("sessions")
                .get()
                .await()
            for (doc in sessionsSnap.documents) {
                deleteSession(doc.id, userId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    suspend fun deleteMessage(sessionId: String, messageId: String, userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions/$sessionId/messages/$messageId"
        try {
            firestore.collection("users").document(userId)
                .collection("sessions").document(sessionId)
                .collection("messages").document(messageId)
                .delete()
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    suspend fun saveMessage(message: ChatMessageEntity, userId: String) {
        val firestore = db ?: return
        val path = "users/$userId/sessions/${message.sessionId}/messages/${message.id}"
        try {
            val messageDoc = firestore.collection("users").document(userId)
                .collection("sessions").document(message.sessionId)
                .collection("messages").document(message.id)

            val data = mapOf(
                "id" to message.id,
                "sessionId" to message.sessionId,
                "userId" to userId,
                "sender" to message.sender,
                "text" to message.text.take(20000),
                "timestamp" to FieldValue.serverTimestamp(),
                "isVoiceResponse" to message.isVoiceResponse,
                "isError" to message.isError
            )

            messageDoc.set(data).await()
            Log.d(TAG, "Message synced to Firestore: ${message.id}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    /**
     * Fetches all chat sessions belonging to this authenticated Google user from Firestore.
     */
    suspend fun fetchAllSessions(userId: String): List<ChatSession> {
        val firestore = db ?: return emptyList()
        val path = "users/$userId/sessions"
        return try {
            val snapshot = firestore.collection("users").document(userId)
                .collection("sessions")
                .get()
                .await()

            snapshot.documents.mapNotNull { doc ->
                val id = doc.getString("id") ?: doc.id
                val title = doc.getString("title") ?: "محادثة مع رمسيس"
                val createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                val updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: createdAt
                val isPinned = doc.getBoolean("isPinned") ?: false
                ChatSession(
                    id = id,
                    title = title,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    isPinned = isPinned
                )
            }.sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAt })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    /**
     * Fetches all messages within a given session belonging to this authenticated user.
     */
    suspend fun fetchSessionMessages(userId: String, sessionId: String): List<ChatMessageEntity> {
        val firestore = db ?: return emptyList()
        val path = "users/$userId/sessions/$sessionId/messages"
        return try {
            val snapshot = firestore.collection("users").document(userId)
                .collection("sessions").document(sessionId)
                .collection("messages")
                .get()
                .await()

            snapshot.documents.mapNotNull { doc ->
                val id = doc.getString("id") ?: doc.id
                val sid = doc.getString("sessionId") ?: sessionId
                val sender = doc.getString("sender") ?: "RAMSES"
                val text = doc.getString("text") ?: ""
                val timestamp = doc.getTimestamp("timestamp")?.toDate()?.time ?: System.currentTimeMillis()
                val isVoiceResponse = doc.getBoolean("isVoiceResponse") ?: false
                val isError = doc.getBoolean("isError") ?: false

                ChatMessageEntity(
                    id = id,
                    sessionId = sid,
                    sender = sender,
                    text = text,
                    timestamp = timestamp,
                    isVoiceResponse = isVoiceResponse,
                    isError = isError
                )
            }.sortedBy { it.timestamp }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    /**
     * Restores the complete chat history of a signed-in Google user from Firestore into local Room cache.
     * When switching or signing back into their Google account, their history is restored.
     */
    suspend fun restoreUserChatHistoryFromCloud(userId: String, chatDao: com.example.data.db.ChatDao): Int {
        if (db == null) return 0
        val cloudSessions = fetchAllSessions(userId)
        if (cloudSessions.isEmpty()) {
            Log.d(TAG, "No cloud sessions found for Google user: $userId")
            return 0
        }

        // Clean slate for the new account's restored history
        chatDao.clearAllMessages()
        chatDao.clearAllSessions()

        var totalMessagesRestored = 0
        for (session in cloudSessions) {
            chatDao.insertSession(session)
            val messages = fetchSessionMessages(userId, session.id)
            for (msg in messages) {
                chatDao.insertMessage(msg)
                totalMessagesRestored++
            }
        }
        Log.d(TAG, "Successfully restored ${cloudSessions.size} sessions and $totalMessagesRestored messages from Google Account Firestore for: $userId")
        return cloudSessions.size
    }

    /**
     * Backs up existing local Room chats into this Google user's Firestore cloud storage.
     */
    suspend fun backupLocalChatsToCloud(userId: String, chatDao: com.example.data.db.ChatDao) {
        if (db == null) return
        try {
            val localSessions = chatDao.getAllSessionsList()
            for (session in localSessions) {
                saveSession(session, userId)
                val messages = chatDao.getMessagesForSessionList(session.id)
                for (msg in messages) {
                    saveMessage(msg, userId)
                }
            }
            Log.d(TAG, "Backed up ${localSessions.size} local sessions to Firestore for Google user: $userId")
        } catch (e: Exception) {
            Log.w(TAG, "Could not back up local sessions to Firestore: ${e.message}")
        }
    }
}

