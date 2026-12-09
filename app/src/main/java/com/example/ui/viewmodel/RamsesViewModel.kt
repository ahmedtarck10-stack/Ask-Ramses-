package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.GeminiApiClient
import com.example.data.api.GitHubSelfDevClient
import com.example.data.db.AppDatabase
import android.net.Uri
import com.example.data.model.AppLanguage
import com.example.data.model.AppSelfDevConfig
import com.example.data.model.AuthProvider
import com.example.data.model.AvatarRigConfig
import com.example.data.model.ChatMessage
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatSession
import com.example.data.model.ChatSessionSummary
import com.example.data.model.CloudRagBook
import com.example.data.model.CloudRagChunk
import com.example.data.model.CloudRagFolder
import com.example.data.model.CloudRagSyncState
import com.example.data.model.DevStudioStatus
import com.example.data.model.FileSearchPipelineState
import com.example.data.model.GlassThemeMode
import com.example.data.model.GroundingSource
import com.example.data.model.LinkedSearchInstance
import com.example.data.model.MessageSender
import com.example.data.model.PdfBookUploadRequest
import com.example.data.model.PharaonicQuizBank
import com.example.data.model.PharaonicQuizQuestion
import com.example.data.model.RagDocument
import com.example.data.model.RoomMessageSearchHit
import com.example.data.model.SavedBookmarkEntity
import com.example.data.model.SceneEnvironmentTheme
import com.example.data.model.SearchInstanceConfig
import com.example.data.model.SearchLinkType
import com.example.data.model.SelfDevAnalysisResult
import com.example.data.model.UserProfile
import com.example.data.model.VoiceCallState
import com.example.data.model.VoiceGender
import com.example.data.repository.ChatHistoryRepository
import com.example.data.repository.FirestoreChatRepository
import com.example.data.repository.FirestoreRagRepository
import com.example.firebase.FirebaseAuthManager
import com.example.firebase.OAuthAuthorizationOutcome
import com.example.security.SecureKeyStoreHelper
import com.example.service.GeminiLiveWebSocketClient
import com.example.service.PdfToCloudRagConverter
import com.example.service.RamsesFileSearchOrchestrator
import com.example.service.SpeechRecognizerHelper
import com.example.service.TextToSpeechHelper
import com.example.service.VerifiedImageFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import android.util.Base64
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

data class InAppNotificationBanner(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val isAccentGold: Boolean = true
)

class RamsesViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
    private val db = AppDatabase.getInstance(application)
    private val chatDao = db.chatDao()
    private val chatHistoryRepo = ChatHistoryRepository(chatDao)
    private val ragDao = db.ragDao()
    private val bookmarkDao = db.bookmarkDao()
    private val geminiClient = GeminiApiClient()
    private val githubClient = GitHubSelfDevClient()
    val fileSearchOrchestrator = RamsesFileSearchOrchestrator(
        appContext = application.applicationContext,
        ragDao = ragDao,
        prefs = prefs
    )

    private val authManager by lazy {
        com.example.firebase.ensureFirebaseInitialized(application)
        FirebaseAuthManager.getInstance(application)
    }
    private val firestoreRepo by lazy {
        com.example.firebase.ensureFirebaseInitialized(application)
        FirestoreChatRepository.getInstance(application)
    }
    private val cloudRagRepo by lazy {
        com.example.firebase.ensureFirebaseInitialized(application)
        FirestoreRagRepository(application)
    }
    private val pdfCloudConverter by lazy {
        PdfToCloudRagConverter(
            appContext = application.applicationContext,
            ragRepository = cloudRagRepo,
            oauthTokenProvider = { _customGeminiApiKey.value }
        )
    }
    private val verifiedImageFetcher by lazy {
        VerifiedImageFetcher(application.applicationContext)
    }

    val ttsHelper = TextToSpeechHelper(application)
    val speechHelper = SpeechRecognizerHelper(application)
    val geminiLiveClient = GeminiLiveWebSocketClient(application.applicationContext)

    // Language setting (Arabic / English)
    private val _appLanguage = MutableStateFlow(
        if (prefs.getString("app_language", "AR") == "EN") AppLanguage.ENGLISH else AppLanguage.ARABIC
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    // Voice gender setting (Male / Female) for Gemini Live & Speech
    private val _voiceGender = MutableStateFlow(
        VoiceGender.fromStorageKey(prefs.getString("preferred_voice_gender", VoiceGender.MALE.storageKey))
    )
    val voiceGender: StateFlow<VoiceGender> = _voiceGender.asStateFlow()

    // Notification preferences & Dynamic Island in-app notification banner
    private val _notificationsEnabled = MutableStateFlow(
        prefs.getBoolean("notifications_enabled", true)
    )
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _dailyWisdomEnabled = MutableStateFlow(
        prefs.getBoolean("daily_wisdom_enabled", false)
    )
    val dailyWisdomEnabled: StateFlow<Boolean> = _dailyWisdomEnabled.asStateFlow()

    private val _inAppNotification = MutableStateFlow<InAppNotificationBanner?>(null)
    val inAppNotification: StateFlow<InAppNotificationBanner?> = _inAppNotification.asStateFlow()

    // Apple Liquid Glass Theme Mode (Dark Pharaonic vs Crystal Light) & 3D Scene Environment Lighting
    private val _glassThemeMode = MutableStateFlow(
        GlassThemeMode.fromStorageKey(prefs.getString("glass_theme_mode", GlassThemeMode.DARK_PHARAONIC.storageKey))
    )
    val glassThemeMode: StateFlow<GlassThemeMode> = _glassThemeMode.asStateFlow()

    private val _sceneEnvironmentTheme = MutableStateFlow(
        SceneEnvironmentTheme.fromStorageKey(prefs.getString("scene_environment_theme", SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN.storageKey))
    )
    val sceneEnvironmentTheme: StateFlow<SceneEnvironmentTheme> = _sceneEnvironmentTheme.asStateFlow()

    @Volatile
    private var isAppInForeground: Boolean = true

    // Current Chat Session
    private val _currentSessionId = MutableStateFlow(
        prefs.getString("current_session_id", null) ?: UUID.randomUUID().toString()
    )
    val currentSessionId: StateFlow<String> = _currentSessionId.asStateFlow()

    // Sessions List (Pinned first, then updatedAt DESC)
    val sessions: StateFlow<List<ChatSession>> = chatHistoryRepo.allSessions
        .catch { e ->
            Log.e("RamsesVM", "Room getAllSessions error: ${e.message}", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Per-session Room metadata summary (message count + last message preview)
    val sessionSummaries: StateFlow<Map<String, ChatSessionSummary>> = chatHistoryRepo.sessionSummaries
        .catch { e ->
            Log.e("RamsesVM", "Room getAllSessionSummaries error: ${e.message}", e)
            emit(emptyMap())
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    // Royal Bookmarks ("المحفوظات الملكية")
    val bookmarks: StateFlow<List<SavedBookmarkEntity>> = bookmarkDao.getAllBookmarks()
        .catch { e ->
            Log.e("RamsesVM", "Room getAllBookmarks error: ${e.message}", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Messages for Current Session
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    // RAG Documents List (Eagerly loaded so sendMessage & Gemini Live have 0ms access)
    val ragDocuments: StateFlow<List<RagDocument>> = ragDao.getAllDocuments()
        .catch { e ->
            Log.e("RamsesVM", "Room getAllDocuments error: ${e.message}", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Vertex AI / Gemini File Search & Google Cloud Storage 5-PDF Pipeline State
    val fileSearchPipelineState: StateFlow<FileSearchPipelineState> = fileSearchOrchestrator.pipelineState
    val linkedSearchInstance: StateFlow<LinkedSearchInstance?> = fileSearchOrchestrator.linkedInstance
    val searchInstanceConfig: StateFlow<SearchInstanceConfig> = fileSearchOrchestrator.searchConfig

    // Cloud Firebase Small-Folder RAG State (5 Pre-Indexed Books + Up to 1,000+ Cloud PDF Books)
    private val _cloudRagBooks = MutableStateFlow<List<CloudRagBook>>(emptyList())
    val cloudRagBooks: StateFlow<List<CloudRagBook>> = _cloudRagBooks.asStateFlow()

    private val _cloudRagFolders = MutableStateFlow<List<CloudRagFolder>>(emptyList())
    val cloudRagFolders: StateFlow<List<CloudRagFolder>> = _cloudRagFolders.asStateFlow()

    private val _cloudRagSyncState = MutableStateFlow<CloudRagSyncState>(CloudRagSyncState.Idle)
    val cloudRagSyncState: StateFlow<CloudRagSyncState> = _cloudRagSyncState.asStateFlow()

    // 3D Avatar Rig & Custom .GLB Model Config
    private val _avatarRigConfig = MutableStateFlow(
        AvatarRigConfig.fromJsonString(prefs.getString("avatar_rig_config_json", null))
    )
    val avatarRigConfig: StateFlow<AvatarRigConfig> = _avatarRigConfig.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSearchGroundingEnabled = MutableStateFlow(true)
    val isSearchGroundingEnabled: StateFlow<Boolean> = _isSearchGroundingEnabled.asStateFlow()

    private val _selectedImageBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedImageBitmap: StateFlow<Bitmap?> = _selectedImageBitmap.asStateFlow()

    private val _customGeminiApiKey = MutableStateFlow("")
    val customGeminiApiKey: StateFlow<String> = _customGeminiApiKey.asStateFlow()

    val oauthAccessToken: StateFlow<String?> by lazy { authManager.oauthAccessToken }

    private val _pendingGuestPrompt = MutableStateFlow<String?>(null)
    val pendingGuestPrompt: StateFlow<String?> = _pendingGuestPrompt.asStateFlow()

    // In-App Self-Development & Token Studio State (Play-Policy compliant live overrides + GitHub CI push)
    private val _appSelfDevConfig = MutableStateFlow(
        AppSelfDevConfig.fromJsonString(prefs.getString("app_self_dev_config_json", null))
    )
    val appSelfDevConfig: StateFlow<AppSelfDevConfig> = _appSelfDevConfig.asStateFlow()

    private val _savedGithubToken = MutableStateFlow("")
    val savedGithubToken: StateFlow<String> = _savedGithubToken.asStateFlow()

    private val _devStudioStatus = MutableStateFlow<DevStudioStatus>(DevStudioStatus.Idle)
    val devStudioStatus: StateFlow<DevStudioStatus> = _devStudioStatus.asStateFlow()

    // Voice Call (Real Gemini Live WebSocket + Fallback) State
    private val _isGeminiLiveActive = MutableStateFlow(false)
    val isGeminiLiveActive: StateFlow<Boolean> = _isGeminiLiveActive.asStateFlow()

    private val _usingFallbackLocalVoice = MutableStateFlow(false)

    private val _voiceCallState = MutableStateFlow(VoiceCallState.IDLE)
    val voiceCallState: StateFlow<VoiceCallState> = _voiceCallState.asStateFlow()

    private val _currentVoiceTranscript = MutableStateFlow("")
    val currentVoiceTranscript: StateFlow<String> = _currentVoiceTranscript.asStateFlow()

    private val _liveModelSpeechTranscript = MutableStateFlow("")
    val liveModelSpeechTranscript: StateFlow<String> = _liveModelSpeechTranscript.asStateFlow()

    val liveConnectionStatus: StateFlow<GeminiLiveWebSocketClient.LiveConnectionStatus> =
        geminiLiveClient.connectionStatus
    val isLiveMicMuted: StateFlow<Boolean> = geminiLiveClient.isMicMuted
    val isLiveSpeakerMuted: StateFlow<Boolean> = geminiLiveClient.isSpeakerMuted

    private val _isLiveSpeechPaused = MutableStateFlow(false)
    val isLiveSpeechPaused: StateFlow<Boolean> = _isLiveSpeechPaused.asStateFlow()

    // Unified RMS dB combining real Gemini Live 24kHz PCM audio RMS + SpeechRecognizer RMS
    val combinedRmsDb: StateFlow<Float> = combine(
        geminiLiveClient.liveRmsDb,
        speechHelper.rmsDb,
        _isGeminiLiveActive,
        _usingFallbackLocalVoice
    ) { wsRms, localRms, liveActive, isLocalFallback ->
        if (liveActive && !isLocalFallback) wsRms else localRms
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)

    // Voice typing mode (Mic button in input bar)
    private val _isVoiceTyping = MutableStateFlow(false)
    val isVoiceTyping: StateFlow<Boolean> = _isVoiceTyping.asStateFlow()

    // 3D Avatar Split View mode (synchronized with selected Gem: RAMSES -> 3D Split, GEMINI_DEFAULT -> Full Chat)
    private val _is3DViewMode = MutableStateFlow(
        (prefs.getString("selected_gem", "RAMSES") ?: "RAMSES") == "RAMSES"
    )
    val is3DViewMode: StateFlow<Boolean> = _is3DViewMode.asStateFlow()

    // Auto-speak responses in 3D Avatar mode so Ramses speaks with lipsync and body movement
    private val _isAutoSpeakEnabled = MutableStateFlow(true)
    val isAutoSpeakEnabled: StateFlow<Boolean> = _isAutoSpeakEnabled.asStateFlow()

    // Explicit UI toggle allowing users to request an AI-generated image reply
    private val _isImageGenerationMode = MutableStateFlow(false)
    val isImageGenerationMode: StateFlow<Boolean> = _isImageGenerationMode.asStateFlow()

    // Plus-menu Deep Research mode ("بحث عميق") combining user/cloud RAG + live Internet citations
    private val _isDeepResearchMode = MutableStateFlow(false)
    val isDeepResearchMode: StateFlow<Boolean> = _isDeepResearchMode.asStateFlow()

    // Tracks which message bubble (or bookmark utterance) is currently speaking for toggle-stop
    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()
    @Volatile
    private var _lastSpokenText: String? = null

    val isSpeaking: StateFlow<Boolean> = combine(
        ttsHelper.isSpeaking,
        _voiceCallState,
        _isGeminiLiveActive
    ) { ttsSpeaking, callState, liveActive ->
        ttsSpeaking || (liveActive && callState == VoiceCallState.SPEAKING)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Decoupled in-memory live streaming message for 60/120 FPS buttery smooth rendering
    private val _streamingMessage = MutableStateFlow<ChatMessage?>(null)
    val streamingMessage: StateFlow<ChatMessage?> = _streamingMessage.asStateFlow()

    private fun resolveEffectiveUserProfile(): UserProfile {
        val firebaseUser = authManager.currentUser.value
        val customAvatarPath = prefs.getString("custom_user_avatar_path", null)
            ?.takeIf { it.isNotBlank() && File(it).exists() }
        val customDisplayName = prefs.getString("custom_user_display_name", null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val googlePhotoUrl = firebaseUser?.photoUrl?.toString()
            ?: firebaseUser?.providerData?.firstNotNullOfOrNull { it.photoUrl?.toString() }
        val effectiveAvatar = customAvatarPath ?: googlePhotoUrl

        return if (firebaseUser != null) {
            UserProfile(
                email = firebaseUser.email,
                displayName = customDisplayName
                    ?: firebaseUser.displayName
                    ?: prefs.getString("user_display_name", "مستخدم مسجل")
                    ?: "مستخدم مسجل",
                provider = AuthProvider.GOOGLE,
                isSignedIn = true,
                avatarUrl = effectiveAvatar
            )
        } else if (customAvatarPath != null || customDisplayName != null) {
            UserProfile(
                email = null,
                displayName = customDisplayName
                    ?: if (_appLanguage.value == AppLanguage.ARABIC) "زائر ملكي" else "Royal Guest",
                provider = AuthProvider.GUEST,
                isSignedIn = false,
                avatarUrl = effectiveAvatar
            )
        } else {
            UserProfile(
                email = null,
                displayName = if (_appLanguage.value == AppLanguage.ARABIC) "زائر ملكي" else "Royal Guest",
                provider = AuthProvider.GUEST,
                isSignedIn = false,
                avatarUrl = null
            )
        }
    }

    // User authentication & local/API profile state
    private val _userProfile = MutableStateFlow(
        UserProfile(
            email = null,
            displayName = if (prefs.getString("app_language", "AR") == "EN") "Royal Guest" else "زائر ملكي",
            provider = AuthProvider.GUEST,
            isSignedIn = false
        )
    )
    val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

    // Selected Gemini Model (preserve supported Gemini 4.x / 3.x models; upgrade legacy prefs)
    private val _selectedModel = MutableStateFlow(
        prefs.getString("selected_gemini_model", "gemini-3.1-flash-lite").let { saved ->
            if (saved.isNullOrBlank() || (!saved.startsWith("gemini-3") && !saved.startsWith("gemini-4"))) {
                "gemini-3.1-flash-lite"
            } else {
                saved
            }
        }
    )
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    // Selected Gem Persona: "RAMSES", "GEMINI_DEFAULT", "CODE", "WRITER"
    private val _selectedGem = MutableStateFlow(
        prefs.getString("selected_gem", "RAMSES") ?: "RAMSES"
    )
    val selectedGem: StateFlow<String> = _selectedGem.asStateFlow()

    // Chat History Cloud Sync State (Saved to Google Account / Firestore)
    private val _isSyncingChatHistory = MutableStateFlow(false)
    val isSyncingChatHistory: StateFlow<Boolean> = _isSyncingChatHistory.asStateFlow()
    private var lastActiveUserId: String? = null
    @Volatile
    private var hasExplicitSessionSelection: Boolean = false

    private var startupIoJob: Job? = null
    private var authObserverJob: Job? = null
    private var messageCollectorJob: Job? = null
    private var currentMessageJob: Job? = null
    private var cloudBooksListenerJob: Job? = null
    private var cloudFoldersListenerJob: Job? = null
    private var inAppNotificationJob: Job? = null

    init {
        // Load guest's encrypted personal Google AI Studio API key (each guest gets 1.5M free tokens on their own account)
        _customGeminiApiKey.value = SecureKeyStoreHelper.readEncryptedPref(
            prefs = prefs,
            encryptedKey = "custom_gemini_key_enc",
            legacyPlainKey = "custom_gemini_key"
        ).trim()
        _savedGithubToken.value = SecureKeyStoreHelper.readEncryptedPref(
            prefs = prefs,
            encryptedKey = "enc_github_pat_v1",
            legacyPlainKey = "legacy_github_pat"
        )
        _userProfile.value = resolveEffectiveUserProfile()
        _isSearchGroundingEnabled.value = prefs.getBoolean("search_grounding_v2", true)
        ttsHelper.setVoiceGender(_voiceGender.value)
        GeminiApiClient.preferredModel = _selectedModel.value
        runCatching {
            com.example.service.RamsesNotificationManager.ensureChannelsCreated(application.applicationContext)
            if (_notificationsEnabled.value && _dailyWisdomEnabled.value) {
                com.example.service.RamsesNotificationManager.scheduleDailyWisdomAlarm(application.applicationContext, true)
            }
        }

        startupIoJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                cloudRagRepo.warmUpLocalIndexes()
                val bundled = cloudRagRepo.loadAllLocalAndCalibratedBundles()
                if (_cloudRagBooks.value.isEmpty() && bundled.isNotEmpty()) {
                    _cloudRagBooks.value = bundled.map { it.book }
                    _cloudRagFolders.value = bundled.flatMap { it.folders }
                }
                runCatching { cloudRagRepo.writeLocalBackupSnapshot() }
                seedDefaultRagDocuments()
                if (hasExplicitSessionSelection) return@launch
                val savedPrefSessionId = prefs.getString("current_session_id", null)
                val savedHasMessages = !savedPrefSessionId.isNullOrBlank() &&
                    chatHistoryRepo.getSessionById(savedPrefSessionId) != null &&
                    chatHistoryRepo.getMessageCountForSession(savedPrefSessionId) > 0
                val resolvedStartupSessionId = when {
                    savedHasMessages -> savedPrefSessionId!!
                    else -> {
                        chatHistoryRepo.getMostRecentNonEmptySession()?.id
                            ?: if (!savedPrefSessionId.isNullOrBlank() &&
                                chatHistoryRepo.getSessionById(savedPrefSessionId) != null
                            ) {
                                savedPrefSessionId
                            } else {
                                chatHistoryRepo.getAllSessionsList().firstOrNull()?.id ?: _currentSessionId.value
                            }
                    }
                }
                if (hasExplicitSessionSelection) return@launch
                if (_currentSessionId.value != resolvedStartupSessionId) {
                    _currentSessionId.value = resolvedStartupSessionId
                }
                ensureCurrentSessionExists(resolvedStartupSessionId)
                val startupHistory = chatHistoryRepo.getMessagesForSessionOnce(resolvedStartupSessionId)
                if (hasExplicitSessionSelection) return@launch
                if (_currentSessionId.value == resolvedStartupSessionId && startupHistory.isNotEmpty()) {
                    _messages.value = startupHistory
                }
                observeMessagesForSession(resolvedStartupSessionId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e("RamsesVM", "Startup IO initialization error: ${t.message}", t)
            }
        }

        authObserverJob = viewModelScope.launch {
            authManager.currentUser.collect { user ->
                try {
                    if (user != null) {
                        val resolvedName = user.displayName ?: "مستخدم مسجل"
                        prefs.edit()
                            .putString("user_display_name", resolvedName)
                            .putString("user_provider", "GOOGLE")
                            .remove("user_is_signed_in")
                            .apply()
                        _userProfile.value = resolveEffectiveUserProfile()
                        firestoreRepo.syncUserProfile(user)
                        startCloudRagListeners()
                        syncFiveBooksToCloudFirebase()

                        // Cloud Chat History Service: Auto-sync and restore user's past chats from their Google Account
                        val newUid = user.uid
                        if (lastActiveUserId != newUid) {
                            lastActiveUserId = newUid
                            syncAndRestoreUserChatHistory(newUid)
                        }
                    } else {
                        stopCloudRagListenersAndUseBundledSeed()
                        _userProfile.value = resolveEffectiveUserProfile()
                    }
                    syncOAuthStateToWidgets()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w("RamsesVM", "Auth state observer handled error safely: ${t.message}", t)
                }
            }
        }

        viewModelScope.launch {
            _customGeminiApiKey.collect {
                syncOAuthStateToWidgets()
            }
        }

        // Observe Real Gemini Live WebSocket states
        viewModelScope.launch {
            geminiLiveClient.voiceState.collect { wsVoiceState ->
                if (_isGeminiLiveActive.value && !_usingFallbackLocalVoice.value) {
                    _voiceCallState.value = wsVoiceState
                }
            }
        }

        viewModelScope.launch {
            geminiLiveClient.liveUserTranscript.collect { transcript ->
                if (_isGeminiLiveActive.value && !_usingFallbackLocalVoice.value && transcript.isNotBlank()) {
                    _currentVoiceTranscript.value = transcript
                }
            }
        }

        viewModelScope.launch {
            geminiLiveClient.liveModelTranscript.collect { modelSpeech ->
                if (_isGeminiLiveActive.value && !_usingFallbackLocalVoice.value) {
                    _liveModelSpeechTranscript.value = modelSpeech
                }
            }
        }

        geminiLiveClient.onTurnCompleted = { userSpoken, modelSpoken ->
            val sid = _currentSessionId.value
            viewModelScope.launch(Dispatchers.IO) {
                val uid = authManager.currentUser.value?.uid
                val now = System.currentTimeMillis()
                val titleSnippet = userSpoken.ifBlank { modelSpoken }.take(40)
                if (titleSnippet.isNotBlank()) {
                    val existingSession = chatHistoryRepo.getSessionById(sid)
                    if (existingSession == null) {
                        val created = ChatSession(
                            id = sid,
                            title = titleSnippet,
                            createdAt = now,
                            updatedAt = now
                        )
                        chatHistoryRepo.insertSession(created)
                        if (uid != null) {
                            firestoreRepo.upsertSessionMetadata(sid, titleSnippet, uid)
                        }
                    } else if (isDefaultSessionTitle(existingSession.title)) {
                        chatHistoryRepo.updateSessionTitleAndTimestamp(sid, titleSnippet, now)
                        if (uid != null) {
                            firestoreRepo.upsertSessionMetadata(sid, titleSnippet, uid)
                        }
                    } else {
                        chatHistoryRepo.updateSessionTimestamp(sid, now)
                        if (uid != null) {
                            firestoreRepo.upsertSessionMetadata(sid, existingSession.title, uid)
                        }
                    }
                }
                if (userSpoken.isNotBlank()) {
                    val uEntity = ChatMessageEntity(
                        sessionId = sid,
                        sender = "USER",
                        text = userSpoken,
                        timestamp = now,
                        isVoiceResponse = true
                    )
                    chatHistoryRepo.insertMessage(uEntity)
                    if (uid != null) firestoreRepo.saveMessage(uEntity, uid)
                }
                if (modelSpoken.isNotBlank()) {
                    val mEntity = ChatMessageEntity(
                        sessionId = sid,
                        sender = "RAMSES",
                        text = modelSpoken,
                        timestamp = now + 5L,
                        isVoiceResponse = true
                    )
                    chatHistoryRepo.insertMessage(mEntity)
                    if (uid != null) firestoreRepo.saveMessage(mEntity, uid)
                }
            }
        }

        geminiLiveClient.onFallbackRequired = { reason ->
            Log.w("RamsesVM", "Switching to local voice fallback: $reason")
            if (_isGeminiLiveActive.value) {
                viewModelScope.launch {
                    startLocalFallbackVoiceLoop()
                }
            }
        }

        // Wire TTS state to local fallback Voice Call state & clear speaking message marker on finish
        viewModelScope.launch {
            ttsHelper.isSpeaking.collect { speaking ->
                if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && speaking) {
                    _voiceCallState.value = VoiceCallState.SPEAKING
                }
                if (!speaking && !(_isGeminiLiveActive.value && _voiceCallState.value == VoiceCallState.SPEAKING)) {
                    _speakingMessageId.value = null
                    _lastSpokenText = null
                }
            }
        }

        // Wire Speech recognition callbacks (used for chat Mic button + offline fallback)
        speechHelper.onSpeechCompleted = { text ->
            if (_isVoiceTyping.value) {
                _isVoiceTyping.value = false
                if (text.isNotBlank()) {
                    sendMessage(text)
                }
            } else if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value) {
                _currentVoiceTranscript.value = text
                sendMessage(text, isVoice = true)
            }
        }

        speechHelper.onPartialSpeech = { partial ->
            if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && partial.isNotBlank()) {
                _currentVoiceTranscript.value = partial
            }
        }

        speechHelper.onEndOfSpeechDetected = {
            if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && _voiceCallState.value == VoiceCallState.LISTENING) {
                _voiceCallState.value = VoiceCallState.THINKING
            }
        }

        speechHelper.onErrorOccurred = { errorMsg, errorCode ->
            Log.d("RamsesVM", "Speech error: $errorMsg (code $errorCode)")
            if (_isVoiceTyping.value) {
                _isVoiceTyping.value = false
            }
            val isRecoverable = errorCode == android.speech.SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                errorCode == android.speech.SpeechRecognizer.ERROR_NETWORK ||
                errorCode == android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                errorCode == android.speech.SpeechRecognizer.ERROR_AUDIO ||
                errorCode == android.speech.SpeechRecognizer.ERROR_SERVER ||
                errorCode == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                errorCode == android.speech.SpeechRecognizer.ERROR_CLIENT ||
                errorCode == 11 // ERROR_SERVER_DISCONNECTED

            if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value) {
                if (isRecoverable && !isLiveMicMuted.value && !_isLiveSpeechPaused.value) {
                    val retryDelayMs = if (
                        errorCode == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        errorCode == android.speech.SpeechRecognizer.ERROR_CLIENT
                    ) 850L else 550L
                    viewModelScope.launch {
                        delay(retryDelayMs)
                        if (
                            _isGeminiLiveActive.value &&
                            _usingFallbackLocalVoice.value &&
                            !isLiveMicMuted.value &&
                            !_isLiveSpeechPaused.value &&
                            _voiceCallState.value != VoiceCallState.SPEAKING &&
                            _voiceCallState.value != VoiceCallState.THINKING &&
                            !ttsHelper.isSpeaking.value
                        ) {
                            _voiceCallState.value = VoiceCallState.LISTENING
                            val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
                            speechHelper.startListening(langTag)
                        }
                    }
                } else {
                    _voiceCallState.value = VoiceCallState.IDLE
                }
            }
        }
    }

    fun saveAvatarRigConfig(config: AvatarRigConfig) {
        _avatarRigConfig.value = config
        prefs.edit().putString("avatar_rig_config_json", config.toJsonString()).apply()
    }

    fun setLanguage(lang: AppLanguage) {
        _appLanguage.value = lang
        prefs.edit().putString("app_language", if (lang == AppLanguage.ENGLISH) "EN" else "AR").apply()
        if (_isGeminiLiveActive.value) {
            if (!_usingFallbackLocalVoice.value) {
                // Reconnect live session seamlessly with new language system instruction
                startGeminiLiveCall()
            } else if (_voiceCallState.value == VoiceCallState.LISTENING) {
                val langCode = if (lang == AppLanguage.ENGLISH) "en-US" else "ar-EG"
                speechHelper.startListening(langCode)
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_appLanguage.value == AppLanguage.ARABIC) AppLanguage.ENGLISH else AppLanguage.ARABIC
        setLanguage(next)
        com.example.widget.RamsesWidgetProvider.refreshAllAppWidgets(getApplication())
    }

    fun setVoiceGender(gender: VoiceGender) {
        if (_voiceGender.value == gender) return
        _voiceGender.value = gender
        prefs.edit().putString("preferred_voice_gender", gender.storageKey).apply()
        ttsHelper.setVoiceGender(gender)
        runCatching { ttsHelper.stop() }
        if (_isGeminiLiveActive.value) {
            if (!_usingFallbackLocalVoice.value) {
                startGeminiLiveCall()
            } else {
                startLocalFallbackVoiceLoop()
            }
        }
    }

    fun toggleVoiceGender() {
        val next = if (_voiceGender.value == VoiceGender.MALE) VoiceGender.FEMALE else VoiceGender.MALE
        setVoiceGender(next)
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        prefs.edit().putBoolean("notifications_enabled", enabled).apply()
        val ctx = getApplication<Application>().applicationContext
        if (enabled) {
            com.example.service.RamsesNotificationManager.ensureChannelsCreated(ctx)
            if (_dailyWisdomEnabled.value) {
                com.example.service.RamsesNotificationManager.scheduleDailyWisdomAlarm(ctx, true)
            }
        } else {
            com.example.service.RamsesNotificationManager.scheduleDailyWisdomAlarm(ctx, false)
        }
    }

    fun setDailyWisdomEnabled(enabled: Boolean) {
        _dailyWisdomEnabled.value = enabled
        prefs.edit().putBoolean("daily_wisdom_enabled", enabled).apply()
        val ctx = getApplication<Application>().applicationContext
        if (enabled && !_notificationsEnabled.value) {
            setNotificationsEnabled(true)
        } else {
            com.example.service.RamsesNotificationManager.scheduleDailyWisdomAlarm(
                ctx,
                enabled && _notificationsEnabled.value
            )
        }
    }

    private fun showInAppBanner(banner: InAppNotificationBanner) {
        inAppNotificationJob?.cancel()
        _inAppNotification.value = banner
        inAppNotificationJob = viewModelScope.launch {
            delay(4200L)
            if (_inAppNotification.value?.id == banner.id) {
                _inAppNotification.value = null
            }
        }
    }

    fun sendTestNotification(): Boolean {
        val ctx = getApplication<Application>().applicationContext
        val lang = _appLanguage.value
        val isArabic = lang == AppLanguage.ARABIC
        val systemPosted = com.example.service.RamsesNotificationManager.showTestNotification(ctx, lang)
        showInAppBanner(
            InAppNotificationBanner(
                title = if (isArabic) "🔔 الإشعارات مفعّلة بنجاح" else "🔔 Notifications Active",
                message = if (systemPosted) {
                    if (isArabic) "تم إرسال إشعار تجريبي إلى شريط الإشعارات بنجاح." else "A test notification was sent to your system tray."
                } else {
                    if (isArabic) "تم عرض التنبيه داخل التطبيق • فعّل إذن الإشعارات لوصولها بالخلفية." else "In-app alert shown • Grant system notification permission for background alerts."
                },
                isAccentGold = true
            )
        )
        return systemPosted
    }

    fun dismissInAppNotification() {
        inAppNotificationJob?.cancel()
        _inAppNotification.value = null
    }

    fun setGlassThemeMode(mode: GlassThemeMode) {
        if (_glassThemeMode.value == mode) return
        _glassThemeMode.value = mode
        prefs.edit().putString("glass_theme_mode", mode.storageKey).apply()
    }

    fun toggleGlassThemeMode() {
        val next = if (_glassThemeMode.value == GlassThemeMode.DARK_PHARAONIC) {
            GlassThemeMode.CRYSTAL_LIGHT
        } else {
            GlassThemeMode.DARK_PHARAONIC
        }
        setGlassThemeMode(next)
    }

    fun setSceneEnvironmentTheme(theme: SceneEnvironmentTheme) {
        if (_sceneEnvironmentTheme.value == theme) return
        _sceneEnvironmentTheme.value = theme
        prefs.edit().putString("scene_environment_theme", theme.storageKey).apply()
    }

    fun cycleSceneEnvironmentTheme() {
        val all = SceneEnvironmentTheme.entries
        val nextIdx = (all.indexOf(_sceneEnvironmentTheme.value) + 1) % all.size
        setSceneEnvironmentTheme(all[nextIdx])
    }

    fun toggleBookmark(message: ChatMessage) {
        if (message.text.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = bookmarkDao.getBookmarkByMessageId(message.id)
                val isArabic = _appLanguage.value == AppLanguage.ARABIC
                if (existing != null) {
                    bookmarkDao.deleteBookmarkByMessageId(message.id)
                    showInAppBanner(
                        InAppNotificationBanner(
                            title = if (isArabic) "تمت الإزالة من المحفوظات" else "Removed from Bookmarks",
                            message = if (isArabic) "أزيلت المعلومة من المحفوظات الملكية." else "Removed from Royal Bookmarks.",
                            isAccentGold = false
                        )
                    )
                } else {
                    val category = if (message.responderPersona == "GEMINI_DEFAULT" || message.responderPersona == "CODE") {
                        if (isArabic) "رد Gemini" else "Gemini Insight"
                    } else {
                        if (isArabic) "حكمة وتاريخ رمسيس" else "Ramses Wisdom"
                    }
                    bookmarkDao.insertBookmark(
                        SavedBookmarkEntity(
                            messageId = message.id,
                            text = message.text,
                            responderPersona = message.responderPersona,
                            timestamp = System.currentTimeMillis(),
                            category = category
                        )
                    )
                    showInAppBanner(
                        InAppNotificationBanner(
                            title = if (isArabic) "🔖 حُفظت في المحفوظات الملكية" else "🔖 Saved to Royal Bookmarks",
                            message = message.text.take(80),
                            isAccentGold = true
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w("RamsesVM", "Bookmark toggle error: ${e.message}")
            }
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { bookmarkDao.deleteBookmarkById(bookmarkId) }
        }
    }

    fun generateAiQuizQuestions(
        onComplete: (List<PharaonicQuizQuestion>, String?) -> Unit
    ) {
        val isArabic = _appLanguage.value == AppLanguage.ARABIC
        viewModelScope.launch {
            try {
                val prompt = """
                    Generate 5 multiple-choice Egyptology & King Rameses II quiz questions in STRICT JSON array format (no markdown, no explanation outside JSON).
                    Each object must have keys:
                    "categoryAr", "categoryEn", "questionAr", "questionEn", "optionsAr" (4 strings), "optionsEn" (4 strings), "correctIndex" (0..3), "explanationAr", "explanationEn".
                """.trimIndent()
                val res = geminiClient.streamRamsesResponse(
                    prompt = prompt,
                    history = emptyList(),
                    imageBitmap = null,
                    enableSearchGrounding = false,
                    isVoiceCall = false,
                    customApiKey = _customGeminiApiKey.value,
                    ragContext = emptyList(),
                    appLanguage = _appLanguage.value,
                    gemPersona = "GEMINI_DEFAULT",
                    onUnauthorized = {},
                    onChunk = {}
                )
                if (res.isError || res.text.isBlank()) {
                    onComplete(
                        emptyList(),
                        if (isArabic) "تعذر توليد أسئلة بالذكاء الاصطناعي حالياً — استمتع ببنك الأسئلة الملكي." else "Couldn't fetch AI questions right now — enjoy the curated royal bank."
                    )
                } else {
                    val parsed = PharaonicQuizBank.parseGeminiQuestionsJson(res.text)
                    if (parsed.isEmpty()) {
                        onComplete(
                            emptyList(),
                            if (isArabic) "تعذر قراءة الأسئلة المولّدة — تم الإبقاء على الأسئلة الملكية." else "Could not parse AI questions — keeping curated questions."
                        )
                    } else {
                        onComplete(parsed, null)
                    }
                }
            } catch (e: Exception) {
                onComplete(
                    emptyList(),
                    e.localizedMessage ?: (if (isArabic) "خطأ في الاتصال" else "Connection error")
                )
            }
        }
    }

    private fun isDefaultSessionTitle(title: String?): Boolean {
        val t = title?.trim().orEmpty()
        return t.isEmpty() ||
            t == "محادثة جديدة" ||
            t == "محادثة مع رمسيس" ||
            t == "Chat with Rameses" ||
            t == "Chat with Ramses"
    }

    private suspend fun ensureCurrentSessionExists(sessionId: String) {
        val existing = chatHistoryRepo.getSessionById(sessionId)
        if (existing == null) {
            val sessionTitle = if (_appLanguage.value == AppLanguage.ARABIC) "محادثة مع رمسيس" else "Chat with Rameses"
            val session = ChatSession(
                id = sessionId,
                title = sessionTitle,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            chatHistoryRepo.insertSession(session)
            val uid = authManager.currentUser.value?.uid
            if (uid != null) {
                firestoreRepo.saveSession(session, uid)
            }
        }
        prefs.edit().putString("current_session_id", sessionId).apply()
    }

    private fun observeMessagesForSession(sessionId: String) {
        messageCollectorJob?.cancel()
        messageCollectorJob = viewModelScope.launch {
            chatHistoryRepo.observeMessagesForSession(sessionId)
                .catch { e ->
                    Log.e("RamsesVM", "Room getMessagesForSession error: ${e.message}", e)
                    emit(emptyList())
                }
                .collect { mapped ->
                    val currentStreamId = _streamingMessage.value?.id
                    if (currentStreamId != null && mapped.any { "streaming_${it.id}" == currentStreamId || it.id == currentStreamId }) {
                        _streamingMessage.value = null
                    }
                    _messages.value = mapped
                }
        }
    }

    fun searchChatHistory(query: String): Flow<Map<String, RoomMessageSearchHit>> {
        return chatHistoryRepo.searchMessagesByQuery(query)
            .catch { e ->
                Log.w("RamsesVM", "Room history search error: ${e.message}")
                emit(emptyMap())
            }
    }

    fun loadSessionMessagesPreview(sessionId: String, onLoaded: (List<ChatMessage>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = runCatching { chatHistoryRepo.getMessagesForSessionOnce(sessionId) }
                .getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                onLoaded(list)
            }
        }
    }

    private suspend fun seedDefaultRagDocuments() {
        val existing = ragDao.getActiveDocuments()
        if (existing.isEmpty()) {
            val doc1 = RagDocument(
                title = "معاهدة السلام المصرية الحيثية (أول معاهدة سلام في التاريخ)",
                content = "أُبرمت في عهد الملك رمسيس الثاني مع الملك الحيثي خاتوسيلي الثالث بعد معركة قادش عام 1259 ق.م، ونصت على إنهاء الحرب وإقامة حلف دفاعي مشترك وتبادل الأسرى ونُقشت باللغتين المصرية الهيروغليفية والأكادية المسمارية.",
                category = "تاريخ ومعاهدات"
            )
            val doc2 = RagDocument(
                title = "معبد أبو سمبل وتعامد الشمس",
                content = "شيده الملك رمسيس في النوبة، ويتميز بظاهرة فلكية وهندسية فريدة حيث تتعامد أشعة الشمس على وجه تمثال الملك داخل قدس الأقداس مرتين كل عام (يوم تتويجه 22 فبراير ويوم ميلاده 22 أكتوبر).",
                category = "عمارة وهندسة"
            )
            val doc3 = RagDocument(
                title = "المدينة العاصمة بر-رعمسيس",
                content = "أنشأها رمسيس في شرق الدلتا وجعلها مقراً للحكم والجيش، وازدهرت بحدائقها وقصورها ومصانع الأسلحة كمركز استراتيجي للتحكم في الطرق التجارية والعسكرية نحو بلاد الشام.",
                category = "مدن وتخطيط"
            )
            ragDao.insertDocument(doc1)
            ragDao.insertDocument(doc2)
            ragDao.insertDocument(doc3)
        }
    }

    // --- RAG Document Management ---
    fun addRagDocument(title: String, content: String, category: String = "عام") {
        viewModelScope.launch(Dispatchers.IO) {
            val newDoc = RagDocument(
                title = title,
                content = content,
                category = category,
                isEnabled = true
            )
            ragDao.insertDocument(newDoc)
        }
    }

    fun toggleRagDocument(document: RagDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            ragDao.updateDocument(document.copy(isEnabled = !document.isEnabled))
        }
    }

    fun deleteRagDocument(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            ragDao.deleteDocument(id)
        }
    }

    /**
     * Uploads up to 5 PDF books to Google Cloud Storage (`gs://...`) and links them
     * to the configured Vertex AI / Gemini File Search instance.
     */
    fun uploadPdfBooksToCloudAndLink(
        uris: List<Uri>,
        enforceExactFive: Boolean = false,
        onFinished: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = fileSearchOrchestrator.uploadUrisAndLinkToSearch(
                uris = uris,
                customApiKey = _customGeminiApiKey.value,
                enforceExactFive = enforceExactFive
            )
            result.fold(
                onSuccess = { instance ->
                    val msg = if (_appLanguage.value == AppLanguage.ARABIC) {
                        "تم رفع وربط ${instance.books.size} كتب PDF بنجاح بـ ${instance.storeResourceName}"
                    } else {
                        "Uploaded & linked ${instance.books.size} PDF books to ${instance.storeResourceName}"
                    }
                    onFinished(true, msg)
                },
                onFailure = { err ->
                    onFinished(false, err.localizedMessage ?: "PDF Cloud Storage / File Search error")
                }
            )
        }
    }

    /**
     * Programmatic entry point to upload the 5 PDF book requests to Google Cloud Storage
     * and link them to the Search instance.
     */
    fun uploadFivePdfBooksAndLink(
        requests: List<PdfBookUploadRequest>,
        gcpAccessToken: String? = null,
        onFinished: (Result<LinkedSearchInstance>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = fileSearchOrchestrator.uploadRequestsAndLinkToSearch(
                requests = requests,
                customApiKey = _customGeminiApiKey.value,
                gcpAccessToken = gcpAccessToken,
                enforceExactFive = true
            )
            onFinished(res)
        }
    }

    fun updateSearchInstanceConfig(config: SearchInstanceConfig) {
        fileSearchOrchestrator.updateSearchInstanceConfig(config)
    }

    // --- Cloud Firebase Small-Folder RAG (Bundled Books + Calibrated Cache + In-App PDF Converter) ---
    private fun startCloudRagListeners() {
        cloudBooksListenerJob?.cancel()
        cloudFoldersListenerJob?.cancel()

        cloudBooksListenerJob = viewModelScope.launch(Dispatchers.IO) {
            cloudRagRepo.observeAccessibleBooks()
                .catch { e ->
                    Log.w("RamsesVM", "Cloud RAG books listener error: ${e.message}", e)
                }
                .collect { cloudBooks ->
                    val localById = cloudRagRepo.loadAllLocalAndCalibratedBundles()
                        .associate { it.book.bookId to it.book }
                    val merged = (localById + cloudBooks.associateBy { it.bookId }).values.toList()
                    _cloudRagBooks.value = merged
                }
        }

        cloudFoldersListenerJob = viewModelScope.launch(Dispatchers.IO) {
            cloudRagRepo.observeAccessibleFolders()
                .catch { e ->
                    Log.w("RamsesVM", "Cloud RAG folders listener error: ${e.message}", e)
                }
                .collect { cloudFolders ->
                    val localFoldersById = cloudRagRepo.loadAllLocalAndCalibratedBundles()
                        .flatMap { it.folders }
                        .associateBy { it.folderId }
                    val merged = (localFoldersById + cloudFolders.associateBy { it.folderId }).values.toList()
                    _cloudRagFolders.value = merged
                }
        }
    }

    private fun stopCloudRagListenersAndUseBundledSeed() {
        cloudBooksListenerJob?.cancel()
        cloudBooksListenerJob = null
        cloudFoldersListenerJob?.cancel()
        cloudFoldersListenerJob = null

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allLocal = cloudRagRepo.loadAllLocalAndCalibratedBundles()
                val books = allLocal.map { it.book }
                val folders = allLocal.flatMap { it.folders }
                val totalChunks = allLocal.sumOf { it.chunks.size }
                _cloudRagBooks.value = books
                _cloudRagFolders.value = folders
                _cloudRagSyncState.value = CloudRagSyncState.Ready(
                    syncedBooksCount = books.size,
                    syncedFoldersCount = folders.size,
                    syncedChunksCount = totalChunks,
                    isCloudConnected = false,
                    statusMessage = "الكتب الـ ${books.size} مفهرسة محلياً (${folders.size} مجلداً صغيراً) • سجّل الدخول بـ Google للمعايرة السحابية"
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w("RamsesVM", "Failed loading local RAG seed safely: ${t.message}")
            }
        }
    }

    fun syncFiveBooksToCloudFirebase() {
        if (authManager.currentUser.value == null) {
            _cloudRagSyncState.value = CloudRagSyncState.Error(
                "يرجى تسجيل الدخول بحساب Google أولاً لمعايرة ومزامنة الكتب مع Firebase Store."
            )
            return
        }
        viewModelScope.launch {
            val expectedBooksCount = _cloudRagBooks.value.size.coerceAtLeast(1)
            _cloudRagSyncState.value = CloudRagSyncState.Syncing(
                progressMessage = "جارٍ معايرة النسخة القديمة والجديدة وسحب الكتب الجديدة من Firebase Store...",
                currentStep = 1,
                totalSteps = expectedBooksCount
            )
            val result = cloudRagRepo.calibrateWithFirebaseStore { msg, step, total ->
                _cloudRagSyncState.value = CloudRagSyncState.Syncing(
                    progressMessage = msg,
                    currentStep = step,
                    totalSteps = total
                )
            }
            result.fold(
                onSuccess = { report ->
                    val allLocal = withContext(Dispatchers.IO) {
                        cloudRagRepo.loadAllLocalAndCalibratedBundles()
                    }
                    val mergedBooks = (allLocal.associate { it.book.bookId to it.book } +
                        _cloudRagBooks.value.associateBy { it.bookId }).values.toList()
                    val mergedFolders = (allLocal.flatMap { it.folders }.associateBy { it.folderId } +
                        _cloudRagFolders.value.associateBy { it.folderId }).values.toList()
                    _cloudRagBooks.value = mergedBooks
                    _cloudRagFolders.value = mergedFolders
                    _cloudRagSyncState.value = CloudRagSyncState.Ready(
                        syncedBooksCount = report.totalBooksAfterCount,
                        syncedFoldersCount = report.totalFoldersAfterCount,
                        syncedChunksCount = report.totalChunksAfterCount,
                        isCloudConnected = true,
                        statusMessage = report.statusSummary
                    )
                },
                onFailure = { err ->
                    _cloudRagSyncState.value = CloudRagSyncState.Error(
                        err.localizedMessage ?: "تعذرت المعايرة مع سحابة Firebase Store"
                    )
                }
            )
        }
    }

    fun convertAndUploadPdfsToCloudFirebase(
        uris: List<Uri>,
        onFinished: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (uris.isEmpty()) return
        val signedIn = authManager.currentUser.value != null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = pdfCloudConverter.convertAndIndexPdfUris(
                    uris = uris,
                    isSignedIn = signedIn
                ) { msg, step, total ->
                    _cloudRagSyncState.value = CloudRagSyncState.Syncing(
                        progressMessage = msg,
                        currentStep = step,
                        totalSteps = total
                    )
                }
                result.fold(
                    onSuccess = { outcome ->
                        val allLocal = cloudRagRepo.loadAllLocalAndCalibratedBundles()
                        val mergedBooks = (_cloudRagBooks.value.associateBy { it.bookId } +
                            allLocal.associate { it.book.bookId to it.book }).values.toList()
                        val mergedFolders = (_cloudRagFolders.value.associateBy { it.folderId } +
                            allLocal.flatMap { it.folders }.associateBy { it.folderId }).values.toList()
                        _cloudRagBooks.value = mergedBooks
                        _cloudRagFolders.value = mergedFolders

                        val successMsg = if (outcome.syncedToCloudCount > 0 && outcome.savedLocallyOnlyCount == 0) {
                            "تم تحويل ${outcome.totalConverted} كتاب PDF داخل التطبيق إلى مجلدات صغيرة ونسخ RAG (${outcome.totalFoldersCreated} مجلد • ${outcome.totalChunksCreated} فقرة) ورفعها إلى Firebase Store!"
                        } else if (outcome.syncedToCloudCount > 0) {
                            "تم تحويل ${outcome.totalConverted} كتاب PDF إلى نسخ RAG (${outcome.syncedToCloudCount} على السحابة و${outcome.savedLocallyOnlyCount} محلياً)."
                        } else {
                            "تم تحويل وفهرسة ${outcome.totalConverted} كتاب PDF داخل التطبيق إلى نسخة RAG محلية (${outcome.totalFoldersCreated} مجلد • ${outcome.totalChunksCreated} فقرة) جاهزة للتصدير والاستخدام!"
                        }
                        _cloudRagSyncState.value = CloudRagSyncState.Ready(
                            syncedBooksCount = mergedBooks.size,
                            syncedFoldersCount = mergedFolders.size,
                            syncedChunksCount = mergedBooks.sumOf { it.chunkCount },
                            isCloudConnected = signedIn && outcome.syncedToCloudCount > 0,
                            statusMessage = successMsg
                        )
                        if (_notificationsEnabled.value) {
                            val ctx = getApplication<Application>().applicationContext
                            val notifTitle = if (_appLanguage.value == AppLanguage.ARABIC) {
                                "📚 تم تحويل الـ PDF إلى نسخة RAG"
                            } else {
                                "📚 PDF Converted to RAG"
                            }
                            com.example.service.RamsesNotificationManager.showCloudSyncNotification(
                                context = ctx,
                                title = notifTitle,
                                body = successMsg
                            )
                            showInAppBanner(
                                InAppNotificationBanner(
                                    title = notifTitle,
                                    message = successMsg,
                                    isAccentGold = false
                                )
                            )
                        }
                        withContext(Dispatchers.Main) {
                            onFinished(true, successMsg)
                        }
                    },
                    onFailure = { err ->
                        val errMsg = err.localizedMessage ?: "تعذر تحويل ملف الـ PDF إلى نسخة RAG"
                        _cloudRagSyncState.value = CloudRagSyncState.Error(errMsg)
                        withContext(Dispatchers.Main) {
                            onFinished(false, errMsg)
                        }
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e("RamsesVM", "Crash-guarded PDF-to-RAG failure", t)
                val errMsg = if (t is OutOfMemoryError) {
                    "حجم ملف الـ PDF ضخم على الذاكرة؛ حاول تقسيم الملف أو المحاولة بملف أصغر."
                } else {
                    t.localizedMessage ?: "حدث خطأ غير متوقع أثناء تحويل ملف الـ PDF إلى نسخة RAG"
                }
                _cloudRagSyncState.value = CloudRagSyncState.Error(errMsg)
                withContext(Dispatchers.Main) {
                    onFinished(false, errMsg)
                }
            }
        }
    }

    fun loadChunksForFolderPreview(
        folderId: String,
        onResult: (List<CloudRagChunk>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val finalChunks = cloudRagRepo.getChunksForFolderLocalOrCloud(folderId)
            withContext(Dispatchers.Main) {
                onResult(finalChunks)
            }
        }
    }

    fun setCloudBookShared(
        bookId: String,
        isShared: Boolean,
        onFinished: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = cloudRagRepo.setBookShared(bookId, isShared)
            res.fold(
                onSuccess = {
                    onFinished(true, if (isShared) "تم تفعيل مشاركة الكتاب." else "تم إيقاف مشاركة الكتاب.")
                },
                onFailure = { err ->
                    onFinished(false, err.localizedMessage ?: "تعذر تحديث صلاحيات المشاركة.")
                }
            )
        }
    }

    fun deleteCloudBook(
        bookId: String,
        onFinished: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val res = cloudRagRepo.deleteBookBundle(bookId)
            res.fold(
                onSuccess = {
                    val allLocal = withContext(Dispatchers.IO) {
                        cloudRagRepo.loadAllLocalAndCalibratedBundles()
                    }
                    _cloudRagBooks.value = allLocal.map { it.book }
                    _cloudRagFolders.value = allLocal.flatMap { it.folders }
                    onFinished(true, "تم حذف الكتاب ومجلداته وفقراته بنجاح.")
                },
                onFailure = { err -> onFinished(false, err.localizedMessage ?: "تعذر حذف الكتاب.") }
            )
        }
    }

    // --- Session Management ---
    fun startNewSession() {
        hasExplicitSessionSelection = true
        currentMessageJob?.cancel()
        _streamingMessage.value = null
        _isLoading.value = false
        _messages.value = emptyList()
        val newId = UUID.randomUUID().toString()
        _currentSessionId.value = newId
        prefs.edit().putString("current_session_id", newId).apply()
        observeMessagesForSession(newId)
        viewModelScope.launch(Dispatchers.IO) {
            ensureCurrentSessionExists(newId)
        }
    }

    fun selectSession(sessionId: String) {
        hasExplicitSessionSelection = true
        if (_currentSessionId.value == sessionId) return
        currentMessageJob?.cancel()
        _streamingMessage.value = null
        _isLoading.value = false
        _messages.value = emptyList()
        _currentSessionId.value = sessionId
        prefs.edit().putString("current_session_id", sessionId).apply()
        observeMessagesForSession(sessionId)
        viewModelScope.launch(Dispatchers.IO) {
            val preloaded = runCatching { chatHistoryRepo.getMessagesForSessionOnce(sessionId) }
                .getOrDefault(emptyList())
            if (_currentSessionId.value == sessionId && preloaded.isNotEmpty() && _messages.value.isEmpty()) {
                _messages.value = preloaded
            }
        }
    }

    fun switchSession(sessionId: String) = selectSession(sessionId)

    fun renameSession(sessionId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                chatHistoryRepo.renameSession(sessionId, newTitle.trim())
                val uid = authManager.currentUser.value?.uid
                if (uid != null) {
                    firestoreRepo.renameSession(sessionId, newTitle.trim(), uid)
                }
            } catch (e: Exception) {
                Log.e("RamsesVM", "Failed to rename session", e)
            }
        }
    }

    fun togglePinSession(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = chatHistoryRepo.getSessionById(sessionId) ?: return@launch
                val nextPinned = !existing.isPinned
                chatHistoryRepo.setSessionPinned(sessionId, nextPinned)
                val uid = authManager.currentUser.value?.uid
                if (uid != null) {
                    firestoreRepo.setSessionPinned(sessionId, existing.title, nextPinned, uid)
                }
            } catch (e: Exception) {
                Log.e("RamsesVM", "Failed to toggle session pin", e)
            }
        }
    }

    fun deleteSession(sessionId: String) {
        if (_currentSessionId.value == sessionId) {
            currentMessageJob?.cancel()
            _streamingMessage.value = null
            _isLoading.value = false
        }
        viewModelScope.launch(Dispatchers.IO) {
            chatHistoryRepo.deleteSessionAndMessages(sessionId)
            val uid = authManager.currentUser.value?.uid
            if (uid != null) {
                firestoreRepo.deleteSession(sessionId, uid)
            }
            if (_currentSessionId.value == sessionId) {
                startNewSession()
            }
        }
    }

    fun clearAllConversations() {
        hasExplicitSessionSelection = true
        currentMessageJob?.cancel()
        _streamingMessage.value = null
        _isLoading.value = false
        viewModelScope.launch(Dispatchers.IO) {
            chatHistoryRepo.clearAllHistory()
            val uid = authManager.currentUser.value?.uid
            if (uid != null) {
                firestoreRepo.clearAllSessions(uid)
            }
            startNewSession()
        }
    }

    fun deleteMessage(messageId: String) {
        val sid = _currentSessionId.value
        viewModelScope.launch(Dispatchers.IO) {
            chatHistoryRepo.deleteMessage(messageId)
            val uid = authManager.currentUser.value?.uid
            if (uid != null) {
                firestoreRepo.deleteMessage(sid, messageId, uid)
            }
        }
    }

    fun selectModel(modelName: String) {
        _selectedModel.value = modelName
        GeminiApiClient.preferredModel = modelName
        prefs.edit().putString("selected_gemini_model", modelName).apply()
        com.example.widget.RamsesWidgetProvider.refreshAllAppWidgets(getApplication())
    }

    fun selectGem(gemId: String) {
        stopSpeaking()
        stopVoiceTyping()
        _selectedGem.value = gemId
        prefs.edit().putString("selected_gem", gemId).apply()
        val target3D = (gemId == "RAMSES")
        if (_is3DViewMode.value != target3D) {
            _is3DViewMode.value = target3D
        }
        startNewSession()
        com.example.widget.RamsesWidgetProvider.refreshAllAppWidgets(getApplication())
    }

    private fun encodeBitmapForChatBubble(bitmap: Bitmap?, maxDim: Int = 720): String? {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        return try {
            val soft = if (
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                bitmap.config == Bitmap.Config.HARDWARE
            ) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            } else {
                bitmap
            }
            val scaled = if (soft.width > maxDim || soft.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / soft.width.toFloat(), maxDim.toFloat() / soft.height.toFloat())
                Bitmap.createScaledBitmap(
                    soft,
                    (soft.width * ratio).toInt().coerceAtLeast(1),
                    (soft.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                soft
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (t: Throwable) {
            Log.w("RamsesVM", "Failed encoding attached image for bubble: ${t.message}")
            null
        }
    }

    private fun isSeededEgyptologyDoc(doc: RagDocument): Boolean {
        return doc.title.startsWith("معاهدة السلام المصرية الحيثية") ||
            doc.title.startsWith("معبد أبو سمبل وتعامد الشمس") ||
            doc.title.startsWith("المدينة العاصمة بر-رعمسيس")
    }

    // --- Ultra-Fast Sub-Second Message Streaming ---
    fun sendMessage(promptText: String, isVoice: Boolean = false) {
        val trimmed = promptText.trim()
        val image = _selectedImageBitmap.value
        if (trimmed.isEmpty() && image == null) return

        // If real Gemini Live WebSocket is active and this is a voice/live prompt, route directly over WebSocket!
        if (isVoice && _isGeminiLiveActive.value && !_usingFallbackLocalVoice.value) {
            geminiLiveClient.sendTextMessage(trimmed)
            return
        }

        currentMessageJob?.cancel()

        val sessionId = _currentSessionId.value
        val userText = trimmed.ifEmpty {
            if (_appLanguage.value == AppLanguage.ARABIC) "حلّل هذه الصورة بدقة وتفصيل" else "Analyze this image accurately and in detail"
        }

        val queryDomain = GeminiApiClient.classifyQueryDomain(
            prompt = userText,
            selectedGem = _selectedGem.value,
            hasImage = image != null
        )
        val effectivePersona = when (queryDomain) {
            GeminiApiClient.Companion.QueryDomain.HISTORICAL_RAMSES -> "RAMSES"
            GeminiApiClient.Companion.QueryDomain.TECHNICAL_MODERN -> "CODE"
            GeminiApiClient.Companion.QueryDomain.GENERAL_GEMINI ->
                if (_selectedGem.value == "WRITER") "WRITER" else "GEMINI_DEFAULT"
        }

        val wantsImageReply = !isVoice && (
            _isImageGenerationMode.value ||
                GeminiApiClient.isImageGenerationRequest(userText, hasAttachedImage = image != null)
            )
        _isImageGenerationMode.value = false

        val isDeepResearch = !isVoice && !wantsImageReply && _isDeepResearchMode.value
        _isDeepResearchMode.value = false

        val encodedUserImage = encodeBitmapForChatBubble(image)

        val now = System.currentTimeMillis()
        val historySnapshot = _messages.value
        val activeRagDocs = ragDocuments.value.filter { doc ->
            doc.isEnabled && (
                isDeepResearch ||
                    queryDomain == GeminiApiClient.Companion.QueryDomain.HISTORICAL_RAMSES ||
                    !isSeededEgyptologyDoc(doc)
                )
        }
        val uid = authManager.currentUser.value?.uid

        _selectedImageBitmap.value = null
        _isLoading.value = true
        if (isVoice) {
            _voiceCallState.value = VoiceCallState.THINKING
        }

        // Optimistically display user message immediately (with imageBase64 above analysis!) + prepare streaming bubble
        val userEntity = ChatMessageEntity(
            sessionId = sessionId,
            sender = "USER",
            text = userText,
            timestamp = now,
            imageBase64 = encodedUserImage
        )
        _messages.value = historySnapshot + ChatMessage(
            id = userEntity.id,
            sender = MessageSender.USER,
            text = userText,
            timestamp = now,
            imageBase64 = encodedUserImage
        )

        val tempRamsesId = UUID.randomUUID().toString()
        _streamingMessage.value = ChatMessage(
            id = "streaming_$tempRamsesId",
            sender = MessageSender.RAMSES,
            text = "",
            timestamp = now + 1L,
            isVoiceResponse = isVoice,
            isError = false,
            responderPersona = effectivePersona
        )

        // Persist user message & session metadata in background without delaying HTTP SSE stream!
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existingSession = chatHistoryRepo.getSessionById(sessionId)
                val resolvedTitle = if (isDefaultSessionTitle(existingSession?.title)) {
                    userText.take(40)
                } else {
                    existingSession?.title ?: userText.take(40)
                }
                if (existingSession == null) {
                    chatHistoryRepo.insertSession(
                        ChatSession(
                            id = sessionId,
                            title = resolvedTitle,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                } else if (isDefaultSessionTitle(existingSession.title)) {
                    chatHistoryRepo.updateSessionTitleAndTimestamp(
                        sessionId = sessionId,
                        title = resolvedTitle,
                        updatedAt = now
                    )
                } else {
                    chatHistoryRepo.updateSessionTimestamp(
                        sessionId = sessionId,
                        updatedAt = now
                    )
                }
                chatHistoryRepo.insertMessage(userEntity)
                prefs.edit().putString("current_session_id", sessionId).apply()
                if (uid != null) {
                    firestoreRepo.upsertSessionMetadata(
                        sessionId = sessionId,
                        title = resolvedTitle,
                        userId = uid
                    )
                    firestoreRepo.saveMessage(userEntity, uid)
                }
            } catch (e: Exception) {
                Log.w("RamsesVM", "Background user message persistence notice: ${e.message}")
            }
        }

        currentMessageJob = viewModelScope.launch {
            try {
                if (wantsImageReply) {
                    val isArabic = _appLanguage.value == AppLanguage.ARABIC
                    _streamingMessage.value = _streamingMessage.value?.copy(
                        text = if (isArabic) {
                            "🔍 جارٍ البحث عن صورة موثقة من المراجع والإنترنت..."
                        } else {
                            "🔍 Searching references & verified web sources for an image..."
                        }
                    )

                    val matchedPassagesForImg = cloudRagRepo.retrieveRelevantPassages(
                        query = userText,
                        cachedCloudFolders = _cloudRagFolders.value,
                        topFoldersLimit = 4,
                        topChunksLimit = 4
                    ).filter { it.score >= 2.0 }

                    val verifiedReply = verifiedImageFetcher.fetchVerifiedImageReply(
                        prompt = userText,
                        matchedPassages = matchedPassagesForImg,
                        ragDocuments = activeRagDocs,
                        appLanguage = _appLanguage.value
                    )

                    val verifiedBase64 = encodeBitmapForChatBubble(verifiedReply.bitmap, maxDim = 1024)
                    val finalText = GeminiApiClient.stripHiddenControlTokens(verifiedReply.captionText).trim()
                    val sourcesJson = GroundingSource.toJsonString(verifiedReply.groundingSources)
                    val finalEntity = ChatMessageEntity(
                        id = tempRamsesId,
                        sessionId = sessionId,
                        sender = "RAMSES",
                        text = finalText,
                        timestamp = System.currentTimeMillis(),
                        imageBase64 = verifiedBase64,
                        isVoiceResponse = false,
                        isError = false,
                        groundingSourcesJson = sourcesJson,
                        responderPersona = effectivePersona
                    )

                    _streamingMessage.value = null
                    _isLoading.value = false

                    viewModelScope.launch(Dispatchers.IO) {
                        try {
                            chatHistoryRepo.insertMessage(finalEntity)
                            chatHistoryRepo.updateSessionTimestamp(sessionId, finalEntity.timestamp)
                            if (uid != null) {
                                firestoreRepo.saveMessage(finalEntity, uid)
                            }
                        } catch (e: Exception) {
                            Log.w("RamsesVM", "Background verified image message persistence notice: ${e.message}")
                        }
                    }

                    if (_notificationsEnabled.value && !isAppInForeground && finalText.isNotBlank()) {
                        com.example.service.RamsesNotificationManager.showResponseReadyNotification(
                            context = getApplication<Application>().applicationContext,
                            previewText = finalText,
                            isArabic = isArabic,
                            persona = effectivePersona
                        )
                    }

                    if (_is3DViewMode.value && _isAutoSpeakEnabled.value && finalText.isNotBlank()) {
                        speakMessage(finalText.take(400), messageId = tempRamsesId)
                    }
                    return@launch
                }

                var currentLiveChunk = ""
                var lastUiEmitMs = 0L

                val onStreamChunk: suspend (String) -> Unit = { chunk ->
                    currentLiveChunk = chunk
                    val elapsed = SystemClock.uptimeMillis() - lastUiEmitMs
                    if (elapsed >= 16L || lastUiEmitMs == 0L) {
                        lastUiEmitMs = SystemClock.uptimeMillis()
                        _streamingMessage.value = _streamingMessage.value?.copy(text = chunk)
                    }
                }

                val devConfig = _appSelfDevConfig.value.normalized()
                val isArabicLang = _appLanguage.value == AppLanguage.ARABIC
                if (isDeepResearch) {
                    _streamingMessage.value = _streamingMessage.value?.copy(
                        text = if (isArabicLang) {
                            "🔬 ١/٤ التخطيط لمحاور البحث العميق وتفكيك العناصر..."
                        } else {
                            "🔬 1/4 Planning Deep Research axes and breaking down sub-questions..."
                        }
                    )
                }

                // Stage 1 & 2 Small-Folder -> Cited-Chunk Retrieval
                val isStatueAngleQuery = com.example.data.api.EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(userText)
                val isInstantConversational = com.example.data.api.EverydayKnowledgeHelper.isGreetingOrSmallTalkQuery(userText) ||
                    com.example.data.api.EverydayKnowledgeHelper.isDateTimeQuery(userText)
                val retrievedPassages = if (!isDeepResearch && (
                        isInstantConversational ||
                            queryDomain == GeminiApiClient.Companion.QueryDomain.TECHNICAL_MODERN ||
                            (image != null && queryDomain != GeminiApiClient.Companion.QueryDomain.HISTORICAL_RAMSES)
                        )
                ) {
                    emptyList()
                } else if (isDeepResearch) {
                    _streamingMessage.value = _streamingMessage.value?.copy(
                        text = if (isArabicLang) {
                            "📚 ٢/٤ مسح مكتبة الكتب والمجلدات المفهرسة (أولوية الكتب ${devConfig.deepResearchBookWeightPercent}%)..."
                        } else {
                            "📚 2/4 Scanning indexed book library (${devConfig.deepResearchBookWeightPercent}% book-first priority)..."
                        }
                    )
                    val bookHits = cloudRagRepo.retrieveDeepResearchBookPassages(
                        query = userText,
                        cachedCloudFolders = _cloudRagFolders.value,
                        maxPassages = devConfig.deepResearchMaxChunks,
                        perBookCap = 5
                    )
                    val distinctBookCount = bookHits.map { it.chunk.bookId.ifBlank { it.chunk.bookTitle } }.distinct().size
                    _streamingMessage.value = _streamingMessage.value?.copy(
                        text = if (isArabicLang) {
                            "📚 ٣/٤ تم جمع ${bookHits.size} فقرة من $distinctBookCount كتاباً • جارٍ الدمج والتوليف الأكاديمي وتدقيق المصادر..."
                        } else {
                            "📚 3/4 Collected ${bookHits.size} passages across $distinctBookCount books • Synthesizing academic analysis..."
                        }
                    )
                    bookHits
                } else if (isVoice && queryDomain != GeminiApiClient.Companion.QueryDomain.HISTORICAL_RAMSES) {
                    emptyList()
                } else {
                    cloudRagRepo.retrieveRelevantPassages(
                        query = userText,
                        cachedCloudFolders = _cloudRagFolders.value,
                        topFoldersLimit = if (isVoice) 3 else 5,
                        topChunksLimit = when {
                            isVoice -> 2
                            isStatueAngleQuery -> 2
                            else -> 4
                        }
                    ).filter { it.score >= 3.2 }
                }

                val cloudRetrievedDocs = retrievedPassages.map { passage ->
                    RagDocument(
                        id = "cloud_chunk_${passage.chunk.chunkId}",
                        title = passage.toCitationTitle(),
                        content = passage.chunk.content,
                        category = "الصفحة: ${passage.chunk.formattedPageNumber()}",
                        isEnabled = true,
                        gcsUri = passage.toCitationUri()
                    )
                }
                val combinedRagDocs = cloudRetrievedDocs + activeRagDocs
                val cloudCitations = retrievedPassages.map { passage ->
                    GroundingSource(
                        title = passage.toCitationTitle(),
                        uri = passage.toCitationUri()
                    )
                }

                // Ensure resumed Room conversation history is always supplied to AI even right after session switch
                val effectiveHistory = if (historySnapshot.isNotEmpty()) {
                    historySnapshot
                } else {
                    withContext(Dispatchers.IO) {
                        runCatching { chatHistoryRepo.getMessagesForSessionOnce(sessionId) }
                            .getOrDefault(emptyList())
                            .filterNot { it.id == userEntity.id }
                    }
                }
                // Filter history so prior Pharaonic roleplay turns don't pollute pure coding/Blender answers
                val filteredHistory = if (queryDomain == GeminiApiClient.Companion.QueryDomain.TECHNICAL_MODERN && !isDeepResearch) {
                    effectiveHistory.filter { it.sender == MessageSender.USER || it.responderPersona != "RAMSES" }
                } else {
                    effectiveHistory
                }

                val effectiveSearchGrounding = _isSearchGroundingEnabled.value || isDeepResearch
                val tempOverride = devConfig.responseTemperature.takeIf { kotlin.math.abs(it - 0.72f) > 0.02f }

                val activePersonalKey = _customGeminiApiKey.value.trim()
                if (activePersonalKey.isBlank()) {
                    _pendingGuestPrompt.value = userText
                } else {
                    _pendingGuestPrompt.value = null
                }
                val result = geminiClient.streamRamsesResponse(
                    prompt = userText,
                    history = filteredHistory,
                    imageBitmap = image,
                    enableSearchGrounding = effectiveSearchGrounding,
                    isVoiceCall = isVoice,
                    customApiKey = activePersonalKey,
                    ragContext = combinedRagDocs,
                    appLanguage = _appLanguage.value,
                    gemPersona = effectivePersona,
                    isDeepResearch = isDeepResearch,
                    deepResearchBookWeightPercent = devConfig.deepResearchBookWeightPercent,
                    customDevDirective = devConfig.customSystemPromptAppend,
                    customTemperatureOverride = tempOverride,
                    onUnauthorized = {},
                    onChunk = onStreamChunk
                )

                val mergedGroundingSources = (cloudCitations + result.groundingSources)
                    .distinctBy { "${it.title}|${it.uri}" }

                val finalText = GeminiApiClient.stripHiddenControlTokens(
                    if (result.text.isNotBlank()) result.text else currentLiveChunk
                ).trim()
                val finalEntity = ChatMessageEntity(
                    id = tempRamsesId,
                    sessionId = sessionId,
                    sender = "RAMSES",
                    text = finalText,
                    timestamp = System.currentTimeMillis(),
                    isVoiceResponse = isVoice,
                    isError = result.isError,
                    groundingSourcesJson = GroundingSource.toJsonString(mergedGroundingSources),
                    responderPersona = effectivePersona
                )

                _streamingMessage.value = null
                _isLoading.value = false

                // Persist final AI message in background
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        chatHistoryRepo.insertMessage(finalEntity)
                        chatHistoryRepo.updateSessionTimestamp(sessionId, finalEntity.timestamp)
                        if (uid != null) {
                            firestoreRepo.saveMessage(finalEntity, uid)
                        }
                    } catch (e: Exception) {
                        Log.w("RamsesVM", "Background AI message persistence notice: ${e.message}")
                    }
                }

                if (_notificationsEnabled.value && !isAppInForeground && finalText.isNotBlank() && !result.isError) {
                    com.example.service.RamsesNotificationManager.showResponseReadyNotification(
                        context = getApplication<Application>().applicationContext,
                        previewText = finalText,
                        isArabic = _appLanguage.value == AppLanguage.ARABIC,
                        persona = effectivePersona
                    )
                }

                if (isVoice) {
                    speechHelper.stopListening()
                    _liveModelSpeechTranscript.value = finalText
                    val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
                    if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && !isLiveSpeakerMuted.value && !_isLiveSpeechPaused.value) {
                        _voiceCallState.value = VoiceCallState.SPEAKING
                        ttsHelper.speak(finalText, languageCode = null) {
                            viewModelScope.launch {
                                // Wait for loudspeaker reverb to decay before reopening SpeechRecognizer
                                delay(450)
                                if (
                                    _isGeminiLiveActive.value &&
                                    _usingFallbackLocalVoice.value &&
                                    !isLiveMicMuted.value &&
                                    !_isLiveSpeechPaused.value &&
                                    !ttsHelper.isSpeaking.value
                                ) {
                                    _voiceCallState.value = VoiceCallState.LISTENING
                                    speechHelper.startListening(langTag)
                                } else if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && _voiceCallState.value == VoiceCallState.SPEAKING) {
                                    _voiceCallState.value = VoiceCallState.IDLE
                                }
                            }
                        }
                    } else if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && !isLiveMicMuted.value && !_isLiveSpeechPaused.value) {
                        _voiceCallState.value = VoiceCallState.LISTENING
                        speechHelper.startListening(langTag)
                    } else if (_isGeminiLiveActive.value) {
                        _voiceCallState.value = VoiceCallState.IDLE
                    }
                } else if (_is3DViewMode.value && _isAutoSpeakEnabled.value && finalText.isNotBlank() && !result.isError) {
                    speakMessage(finalText.take(3500), messageId = tempRamsesId)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    _streamingMessage.value = null
                    _isLoading.value = false
                    throw e
                }
                Log.e("RamsesVM", "Message generation error", e)
                _streamingMessage.value = null
                _isLoading.value = false

                val isArabic = _appLanguage.value == AppLanguage.ARABIC
                val safeDetail = SecureKeyStoreHelper.redactSecret(e.localizedMessage, _customGeminiApiKey.value)
                val errorMsg = if (isArabic) {
                    "حدث خطأ أثناء معالجة الطلب: ${safeDetail.ifBlank { "خطأ غير متوقع في الاتصال" }}"
                } else {
                    "An error occurred while processing your request: ${safeDetail.ifBlank { "Unexpected connection error" }}"
                }
                val errorEntity = ChatMessageEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    sender = "RAMSES",
                    text = errorMsg,
                    timestamp = System.currentTimeMillis(),
                    isVoiceResponse = isVoice,
                    isError = true
                )
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        chatHistoryRepo.insertMessage(errorEntity)
                    } catch (_: Exception) {}
                }
                if (isVoice) {
                    _liveModelSpeechTranscript.value = errorMsg
                    val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
                    if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && !isLiveSpeakerMuted.value && !_isLiveSpeechPaused.value) {
                        _voiceCallState.value = VoiceCallState.SPEAKING
                        ttsHelper.speak(errorMsg.take(200), languageCode = langTag) {
                            viewModelScope.launch {
                                delay(450)
                                if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && !_isLiveSpeechPaused.value) {
                                    _voiceCallState.value = VoiceCallState.LISTENING
                                    speechHelper.startListening(langTag)
                                }
                            }
                        }
                    } else if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && !_isLiveSpeechPaused.value) {
                        _voiceCallState.value = VoiceCallState.LISTENING
                        speechHelper.startListening(langTag)
                    } else {
                        _voiceCallState.value = VoiceCallState.IDLE
                    }
                }
            }
        }
    }

    fun toggle3DViewMode() {
        _is3DViewMode.value = !_is3DViewMode.value
    }

    fun set3DViewMode(enabled: Boolean) {
        _is3DViewMode.value = enabled
    }

    fun toggleAutoSpeak() {
        val next = !_isAutoSpeakEnabled.value
        _isAutoSpeakEnabled.value = next
        if (!next && (isSpeaking.value || ttsHelper.isSpeaking.value)) {
            stopSpeaking()
        }
    }

    fun toggleImageGenerationMode() {
        _isImageGenerationMode.value = !_isImageGenerationMode.value
    }

    fun setImageGenerationMode(enabled: Boolean) {
        _isImageGenerationMode.value = enabled
    }

    fun toggleDeepResearchMode() {
        _isDeepResearchMode.value = !_isDeepResearchMode.value
    }

    fun setDeepResearchMode(enabled: Boolean) {
        _isDeepResearchMode.value = enabled
    }

    // --- Voice Typing (Mic Button in Chat) ---
    fun startVoiceTyping() {
        if (!_isVoiceTyping.value) {
            _isVoiceTyping.value = true
            ttsHelper.stop()
            val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
            speechHelper.startListening(langTag)
        }
    }

    fun stopVoiceTyping() {
        if (_isVoiceTyping.value) {
            _isVoiceTyping.value = false
            speechHelper.stopListening()
        }
    }

    // --- Real Full-Duplex Gemini Live Voice Call ---
    fun startGeminiLiveCall() {
        _isGeminiLiveActive.value = true
        _isLiveSpeechPaused.value = false
        _currentVoiceTranscript.value = ""
        _liveModelSpeechTranscript.value = ""
        runCatching { ttsHelper.stop() }
        runCatching { speechHelper.stopListening() }

        try {
            val cloudBookSummaries = _cloudRagBooks.value.take(10).map { book ->
                RagDocument(
                    id = "live_book_${book.bookId}",
                    title = "${book.title} (${book.author})",
                    content = "${book.eraCategory} — ${book.summary}",
                    category = "مكتبة الكتب المفهرسة (${book.pageCount} ص)",
                    isEnabled = true
                )
            }
            val combinedLiveDocs = ragDocuments.value.filter { it.isEnabled } + cloudBookSummaries

            val wsStarted = geminiLiveClient.startSession(
                customApiKey = _customGeminiApiKey.value,
                appLanguage = _appLanguage.value,
                gemPersona = _selectedGem.value,
                ragDocs = combinedLiveDocs,
                voiceGender = _voiceGender.value
            )

            if (wsStarted) {
                _usingFallbackLocalVoice.value = false
                _voiceCallState.value = VoiceCallState.THINKING
            } else {
                startLocalFallbackVoiceLoop()
            }
        } catch (t: Throwable) {
            Log.e("RamsesVM", "Gemini Live start notice, using safe local voice loop: ${t.message}")
            startLocalFallbackVoiceLoop()
        }
    }

    private fun startLocalFallbackVoiceLoop() {
        _usingFallbackLocalVoice.value = true
        speechHelper.stopListening()
        _voiceCallState.value = VoiceCallState.SPEAKING
        val isEnglish = _appLanguage.value == AppLanguage.ENGLISH
        val isGeminiGem = _selectedGem.value == "GEMINI_DEFAULT"
        val isFemale = _voiceGender.value == VoiceGender.FEMALE
        ttsHelper.setVoiceGender(_voiceGender.value)
        val greeting = when {
            isGeminiGem && isEnglish -> "Welcome to Gemini Live! Go ahead, I am listening."
            isGeminiGem && isFemale -> "أهلاً بك في Gemini Live! تفضّل بالتحدث، أنا مستعدة وأستمع إليك."
            isGeminiGem -> "أهلاً بك في Gemini Live! تفضّل بالتحدث، أنا أستمع إليك."
            isEnglish && isFemale -> "Greetings! Welcome to the Royal Rameses Court. Speak freely, I am listening."
            isEnglish -> "Greetings, I am King Rameses II. Speak freely, I am listening."
            isFemale -> "مرحباً بك في رحاب الملك رمسيس الثاني، تفضّل بالحديث وأنا أستمع إليك الآن."
            else -> "مرحباً بك، أنا الملك رمسيس الثاني أستمع إليك الآن."
        }
        val langTag = if (isEnglish) "en-US" else "ar-EG"
        _liveModelSpeechTranscript.value = greeting

        val transitionedToListen = java.util.concurrent.atomic.AtomicBoolean(false)
        fun beginListeningSafely() {
            if (!transitionedToListen.compareAndSet(false, true)) return
            viewModelScope.launch {
                delay(450)
                if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value) {
                    _voiceCallState.value = VoiceCallState.LISTENING
                    speechHelper.startListening(langTag)
                }
            }
        }

        if (isLiveSpeakerMuted.value) {
            if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value) {
                beginListeningSafely()
            }
            return
        }

        ttsHelper.speak(greeting, languageCode = langTag) {
            beginListeningSafely()
        }

        // Safety watchdog in case device OEM TTS engine lacks voice data or delays initialization
        viewModelScope.launch {
            delay(4500)
            if (_isGeminiLiveActive.value && _usingFallbackLocalVoice.value && !ttsHelper.isSpeakingOrPending()) {
                beginListeningSafely()
            }
        }
    }

    fun endGeminiLiveCall() {
        _isGeminiLiveActive.value = false
        _usingFallbackLocalVoice.value = false
        _isLiveSpeechPaused.value = false
        _voiceCallState.value = VoiceCallState.IDLE
        _liveModelSpeechTranscript.value = ""
        geminiLiveClient.stopSession()
        ttsHelper.stop()
        speechHelper.stopListening()
    }

    fun toggleLiveMicMute() {
        _isLiveSpeechPaused.value = false
        val nowMuted = geminiLiveClient.toggleMicMuted()
        if (_usingFallbackLocalVoice.value && _isGeminiLiveActive.value) {
            if (nowMuted) {
                speechHelper.stopListening()
                if (_voiceCallState.value == VoiceCallState.LISTENING) {
                    _voiceCallState.value = VoiceCallState.IDLE
                }
            } else if (_voiceCallState.value != VoiceCallState.SPEAKING && _voiceCallState.value != VoiceCallState.THINKING) {
                _voiceCallState.value = VoiceCallState.LISTENING
                val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
                speechHelper.startListening(langTag)
            }
        }
    }

    fun toggleLiveSpeakerMute() {
        val nowMuted = geminiLiveClient.toggleSpeakerMuted()
        if (_usingFallbackLocalVoice.value && nowMuted) {
            val wasSpeaking = _voiceCallState.value == VoiceCallState.SPEAKING || ttsHelper.isSpeakingOrPending()
            ttsHelper.stop()
            if (wasSpeaking && _isGeminiLiveActive.value && !isLiveMicMuted.value && !_isLiveSpeechPaused.value) {
                _voiceCallState.value = VoiceCallState.LISTENING
                val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
                speechHelper.startListening(langTag)
            }
        }
    }

    fun startListeningForGeminiLive() {
        _isLiveSpeechPaused.value = false
        geminiLiveClient.setMicMuted(false)
        if (!_usingFallbackLocalVoice.value) {
            geminiLiveClient.interruptModelSpeech()
        } else {
            ttsHelper.stop()
            _voiceCallState.value = VoiceCallState.LISTENING
            val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
            speechHelper.startListening(langTag)
        }
    }

    fun stopListeningForGeminiLive() {
        if (!_usingFallbackLocalVoice.value) {
            geminiLiveClient.setMicMuted(true)
        } else {
            geminiLiveClient.setMicMuted(true)
            speechHelper.stopListening()
            if (_voiceCallState.value == VoiceCallState.LISTENING) {
                _voiceCallState.value = VoiceCallState.IDLE
            }
        }
    }

    fun pauseLiveSpeaking() {
        _isLiveSpeechPaused.value = true
        _speakingMessageId.value = null
        _lastSpokenText = null
        ttsHelper.stop()
        if (_isGeminiLiveActive.value) {
            if (!_usingFallbackLocalVoice.value) {
                geminiLiveClient.pauseModelSpeech()
            } else {
                _voiceCallState.value = VoiceCallState.IDLE
            }
        }
    }

    fun speakOrResumeLiveReply() {
        if (!_isGeminiLiveActive.value) return
        _isLiveSpeechPaused.value = false
        if (!_usingFallbackLocalVoice.value) {
            geminiLiveClient.setSpeakerMuted(false)
        }
        val isEnglish = _appLanguage.value == AppLanguage.ENGLISH
        val langTag = if (isEnglish) "en-US" else "ar-EG"
        val fallbackGreeting = if (_selectedGem.value == "GEMINI_DEFAULT") {
            if (isEnglish) "Welcome, I am Gemini Live. Go ahead and speak." else "أهلاً بك، أنا Gemini أستمع إليك الآن."
        } else {
            if (isEnglish) "Greetings, I am King Ramses II, listening now." else "أهلاً بك، أنا الملك رمسيس الثاني أستمع إليك الآن."
        }
        val reply = _liveModelSpeechTranscript.value.trim()
            .ifBlank { messages.value.lastOrNull { it.sender == MessageSender.RAMSES }?.text?.trim().orEmpty() }
            .ifBlank { fallbackGreeting }

        speechHelper.stopListening()
        val wasMicMutedBefore = isLiveMicMuted.value
        if (!_usingFallbackLocalVoice.value) {
            geminiLiveClient.pauseModelSpeech()
            if (!wasMicMutedBefore) {
                geminiLiveClient.setMicMuted(true)
            }
        }
        _voiceCallState.value = VoiceCallState.SPEAKING
        ttsHelper.setVoiceGender(_voiceGender.value)
        ttsHelper.speak(reply, languageCode = langTag) {
            viewModelScope.launch {
                delay(400)
                if (_isGeminiLiveActive.value && !_isLiveSpeechPaused.value) {
                    if (!_usingFallbackLocalVoice.value) {
                        if (!wasMicMutedBefore) {
                            geminiLiveClient.setMicMuted(false)
                        }
                        _voiceCallState.value = if (geminiLiveClient.isMicMuted.value) VoiceCallState.IDLE else VoiceCallState.LISTENING
                    } else {
                        _voiceCallState.value = VoiceCallState.LISTENING
                        speechHelper.startListening(langTag)
                    }
                }
            }
        }
    }

    fun sendLiveVoicePrompt(promptText: String) {
        _isLiveSpeechPaused.value = false
        if (_isGeminiLiveActive.value && !_usingFallbackLocalVoice.value) {
            geminiLiveClient.sendTextMessage(promptText)
        } else {
            _currentVoiceTranscript.value = promptText
            sendMessage(promptText, isVoice = true)
        }
    }

    // --- Helpers ---
    fun attachImage(bitmap: Bitmap) {
        _selectedImageBitmap.value = bitmap
    }

    fun clearAttachedImage() {
        _selectedImageBitmap.value = null
    }

    fun toggleSearchGrounding() {
        val newVal = !_isSearchGroundingEnabled.value
        _isSearchGroundingEnabled.value = newVal
        prefs.edit()
            .putBoolean("search_grounding_v2", newVal)
            .putBoolean("search_grounding", newVal)
            .apply()
        com.example.widget.RamsesWidgetProvider.refreshAllAppWidgets(getApplication())
    }

    fun exportBooksBackupToUri(
        targetUri: Uri,
        onFinished: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val backupJson = cloudRagRepo.buildLibraryBackupJson()
                val outStream = getApplication<Application>().contentResolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("تعذر فتح ملف النسخة الاحتياطية للكتابة")
                outStream.use { stream ->
                    stream.write(backupJson.toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
                val localSnap = cloudRagRepo.writeLocalBackupSnapshot()
                val snapKb = ((localSnap?.length() ?: backupJson.length.toLong()) / 1024L).coerceAtLeast(1L)
                val booksCount = _cloudRagBooks.value.size
                val foldersCount = _cloudRagFolders.value.size
                withContext(Dispatchers.Main) {
                    onFinished(
                        true,
                        "تم حفظ النسخة الاحتياطية الكاملة بنجاح ($booksCount كتب • $foldersCount مجلد صغير • $snapKb KB)"
                    )
                }
            } catch (e: Exception) {
                Log.e("RamsesViewModel", "Failed to export RAG backup JSON", e)
                withContext(Dispatchers.Main) {
                    onFinished(false, "تعذر تصدير النسخة الاحتياطية: ${e.localizedMessage}")
                }
            }
        }
    }

    fun speakMessage(text: String, messageId: String? = null) {
        speechHelper.stopListening()
        ttsHelper.setVoiceGender(_voiceGender.value)
        _speakingMessageId.value = messageId
        _lastSpokenText = text
        val langTag = if (_appLanguage.value == AppLanguage.ENGLISH) "en-US" else "ar-EG"
        ttsHelper.speak(text, languageCode = langTag) {
            if (messageId == null || _speakingMessageId.value == messageId) {
                _speakingMessageId.value = null
                _lastSpokenText = null
            }
        }
    }

    fun toggleSpeakMessage(messageId: String?, text: String) {
        val activelySpeaking = isSpeaking.value || ttsHelper.isSpeakingOrPending()
        val sameTarget = (
            messageId == null ||
                _speakingMessageId.value == null ||
                _speakingMessageId.value == messageId ||
                _lastSpokenText == text
            )
        if (activelySpeaking && sameTarget) {
            stopSpeaking()
        } else {
            speakMessage(text = text, messageId = messageId)
        }
    }

    fun stopSpeaking() {
        _speakingMessageId.value = null
        _lastSpokenText = null
        ttsHelper.stop()
        if (_isGeminiLiveActive.value && !_usingFallbackLocalVoice.value) {
            geminiLiveClient.interruptModelSpeech()
        }
    }

    fun clearCachedOAuthToken() {
        authManager.clearOAuthAccessTokenAsync()
    }

    fun updateLocalUserProfile(displayName: String, avatarUri: Uri? = null) {
        val trimmedName = displayName.trim()
        if (trimmedName.isNotEmpty()) {
            prefs.edit().putString("custom_user_display_name", trimmedName).apply()
        }
        if (avatarUri == null) {
            _userProfile.value = resolveEffectiveUserProfile()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val destFile = File(app.filesDir, "user_profile_avatar_${System.currentTimeMillis()}.jpg")
                val copied = app.contentResolver.openInputStream(avatarUri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                    true
                } ?: false
                if (copied && destFile.exists() && destFile.length() > 0L) {
                    val prevPath = prefs.getString("custom_user_avatar_path", null)
                    if (!prevPath.isNullOrBlank() && prevPath != destFile.absolutePath) {
                        runCatching { File(prevPath).delete() }
                    }
                    prefs.edit().putString("custom_user_avatar_path", destFile.absolutePath).apply()
                }
            } catch (e: Exception) {
                Log.w("RamsesVM", "Could not save profile avatar photo: ${e.message}")
            }
            withContext(Dispatchers.Main) {
                _userProfile.value = resolveEffectiveUserProfile()
            }
        }
    }

    private fun syncOAuthStateToWidgets() {
        runCatching {
            val hasPersonalKey = _customGeminiApiKey.value.isNotBlank()
            val email = authManager.currentUser.value?.email.orEmpty()
            prefs.edit()
                .putBoolean("widget_oauth_authorized", hasPersonalKey)
                .putString("widget_oauth_email", email)
                .apply()
            com.example.widget.RamsesWidgetProvider.refreshAllAppWidgets(getApplication())
        }
    }

    fun extractGeminiApiKeyFromText(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val aizaMatch = Regex("AIza[0-9A-Za-z_-]{20,}").find(trimmed)
        if (aizaMatch != null) return aizaMatch.value
        val cleaned = trimmed.replace("\\s+".toRegex(), "")
        return if (cleaned.length >= 20 && !cleaned.contains("://")) cleaned else null
    }

    fun saveCustomGeminiApiKey(rawInput: String): Boolean {
        val extracted = extractGeminiApiKeyFromText(rawInput) ?: return false
        _customGeminiApiKey.value = extracted
        SecureKeyStoreHelper.saveEncryptedPref(
            prefs = prefs,
            encryptedKey = "custom_gemini_key_enc",
            legacyPlainKey = "custom_gemini_key",
            plainValue = extracted
        )
        syncOAuthStateToWidgets()
        replayPendingGuestPromptIfAny()
        return true
    }

    fun clearCustomGeminiApiKey() {
        _customGeminiApiKey.value = ""
        prefs.edit()
            .remove("custom_gemini_key_enc")
            .remove("custom_gemini_key")
            .apply()
        syncOAuthStateToWidgets()
    }

    fun syncPrefsFromWidgets() {
        val gem = prefs.getString("selected_gem", _selectedGem.value) ?: _selectedGem.value
        if (gem != _selectedGem.value) {
            _selectedGem.value = gem
            _is3DViewMode.value = (gem == "RAMSES")
        }
        val model = prefs.getString("selected_gemini_model", _selectedModel.value) ?: _selectedModel.value
        if (model != _selectedModel.value) {
            _selectedModel.value = model
            GeminiApiClient.preferredModel = model
        }
        val searchEnabled = prefs.getBoolean("search_grounding_v2", _isSearchGroundingEnabled.value)
        if (searchEnabled != _isSearchGroundingEnabled.value) {
            _isSearchGroundingEnabled.value = searchEnabled
        }
    }

    fun trySilentOAuthRefresh(activity: Activity) {
        // No-op: each guest uses their own personal AI Studio API key stored locally with encryption.
    }

    fun replayPendingGuestPromptIfAny() {
        val pending = _pendingGuestPrompt.value?.trim().orEmpty()
        if (pending.isNotBlank() && _customGeminiApiKey.value.isNotBlank()) {
            _pendingGuestPrompt.value = null
            sendMessage(pending)
        }
    }

    fun launchGoogleSignIn(
        activity: Activity,
        onNeedsResolution: (PendingIntent) -> Unit = {},
        onComplete: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = authManager.signInWithGoogle(activity)
            if (result.isSuccess) {
                val user = result.getOrThrow()
                _userProfile.value = resolveEffectiveUserProfile()
                firestoreRepo.syncUserProfile(user)
                _isLoading.value = false
                syncOAuthStateToWidgets()
                replayPendingGuestPromptIfAny()
                onComplete(true, null)
            } else {
                _isLoading.value = false
                val ex = result.exceptionOrNull()
                val rawMsg = ex?.localizedMessage ?: ex?.message.orEmpty()
                val lower = rawMsg.lowercase()
                val isAr = _appLanguage.value == AppLanguage.ARABIC
                val authErrCode = (ex as? com.google.firebase.auth.FirebaseAuthException)?.errorCode.orEmpty()
                val msg = when {
                    ex is GetCredentialCancellationException || lower.contains("cancel") -> {
                        if (isAr) "تم إلغاء تسجيل الدخول" else "Sign-in cancelled"
                    }
                    ex is androidx.credentials.exceptions.NoCredentialException || lower.contains("no credentials") -> {
                        if (isAr) {
                            "تعذر العثور على حساب Google جاهز أو أن بصمة SHA-1 لهذا الإصدار غير مسجلة في Firebase Console."
                        } else {
                            "No eligible Google account found, or this APK's SHA-1 fingerprint is not registered in Firebase Console."
                        }
                    }
                    ex is androidx.credentials.exceptions.GetCredentialProviderConfigurationException ||
                        ex is androidx.credentials.exceptions.GetCredentialUnsupportedException ||
                        lower.contains("provider") && lower.contains("not found") -> {
                        if (isAr) {
                            "مزود Google Credential Manager غير متاح أو غير مهيأ على هذا الجهاز."
                        } else {
                            "Google Credential Manager provider is unavailable on this device."
                        }
                    }
                    authErrCode == "ERROR_OPERATION_NOT_ALLOWED" -> {
                        if (isAr) {
                            "تسجيل دخول Google غير مفعل في مشروع Firebase Authentication."
                        } else {
                            "Google Sign-In provider is not enabled in Firebase Authentication."
                        }
                    }
                    authErrCode == "ERROR_INVALID_CREDENTIAL" ||
                        lower.contains("developer_error") || lower.contains("whitelisted") || lower.contains("10:") || lower.contains("sha") || lower.contains("client_id") -> {
                        if (isAr) {
                            "بصمة توقيع التطبيق (SHA-1) أو إعدادات عميل Google غير مطابقة لـ Firebase Console."
                        } else {
                            "App signing SHA-1 or OAuth client mismatch in Firebase Console."
                        }
                    }
                    lower.contains("play services") || lower.contains("provider") -> {
                        if (isAr) {
                            "خدمات Google Play غير محدثة أو غير متاحة على الجهاز: $rawMsg"
                        } else {
                            "Google Play Services unavailable or needs update: $rawMsg"
                        }
                    }
                    lower.contains("network") || lower.contains("timeout") -> {
                        if (isAr) "تعذر الاتصال بالإنترنت أثناء تسجيل الدخول عبر Google" else "Network error during Google Sign-In"
                    }
                    rawMsg.isNotBlank() -> rawMsg
                    else -> if (isAr) "فشل تسجيل الدخول عبر Google" else "Failed to sign in with Google"
                }
                onComplete(false, msg)
            }
        }
    }

    fun authorizeGeminiOAuthScope(
        activity: Activity,
        onNeedsResolution: (PendingIntent) -> Unit,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val msg = if (_appLanguage.value == AppLanguage.ARABIC) {
            "يرجى إضافة مفتاح Google AI Studio الشخصي لاستخدام 1.5M توكن يومياً على حسابك."
        } else {
            "Please add your personal Google AI Studio API key for your 1.5M daily tokens."
        }
        onComplete(false, msg)
    }

    fun handleOAuthResolutionResult(
        activity: Activity,
        resultCode: Int,
        data: Intent?,
        onComplete: (Boolean, String?) -> Unit
    ) {
        onComplete(false, null)
    }

    fun signInWithGoogle(email: String = "", name: String = "") {
        val verifiedUser = authManager.currentUser.value ?: return
        if (name.isNotBlank()) {
            prefs.edit().putString("custom_user_display_name", name.trim()).apply()
        }
        _userProfile.value = resolveEffectiveUserProfile().copy(
            email = verifiedUser.email ?: email.ifBlank { null }
        )
    }

    fun signInWithApple(email: String = "", name: String = "") {
        // Disabled per Google Play policy - Google Sign-In via Credential Manager is the supported provider
    }

    fun signOut() {
        authManager.signOut()
        lastActiveUserId = null
        val prevAvatar = prefs.getString("custom_user_avatar_path", null)
        if (!prevAvatar.isNullOrBlank()) {
            runCatching { File(prevAvatar).delete() }
        }
        prefs.edit()
            .remove("user_email")
            .remove("custom_user_display_name")
            .remove("custom_user_avatar_path")
            .putString("user_provider", "GUEST")
            .remove("user_is_signed_in")
            .apply()
        _userProfile.value = resolveEffectiveUserProfile()

        // Clean slate on logout so another account or guest does not see this user's private history
        viewModelScope.launch(Dispatchers.IO) {
            try {
                chatHistoryRepo.clearAllHistory()
                val freshGuestSessionId = UUID.randomUUID().toString()
                _currentSessionId.value = freshGuestSessionId
                prefs.edit().putString("current_session_id", freshGuestSessionId).apply()
                ensureCurrentSessionExists(freshGuestSessionId)
                observeMessagesForSession(freshGuestSessionId)
            } catch (e: Exception) {
                Log.w("RamsesVM", "Error clearing local chats on signOut: ${e.message}")
            }
        }
    }

    /**
     * Synchronizes and restores past chat sessions and messages saved to this Google account on Firestore.
     */
    fun syncAndRestoreUserChatHistory(userId: String, onComplete: ((Boolean, Int) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncingChatHistory.value = true
            try {
                // 1. If device has any local chats from current session, save them to the cloud account first
                val existingLocal = chatDao.getAllSessionsList()
                if (existingLocal.isNotEmpty()) {
                    firestoreRepo.backupLocalChatsToCloud(userId, chatDao)
                }

                // 2. Pull and restore user's complete history from Firestore
                val restoredCount = firestoreRepo.restoreUserChatHistoryFromCloud(userId, chatDao)
                Log.d("RamsesVM", "Restored $restoredCount sessions for $userId from Google account Firestore")

                // 3. Switch to the user's latest session or ensure a current active session
                val updatedSessions = chatDao.getAllSessionsList()
                val targetSessionId = updatedSessions.firstOrNull()?.id ?: run {
                    val freshId = UUID.randomUUID().toString()
                    val newSession = ChatSession(
                        id = freshId,
                        title = if (_appLanguage.value == AppLanguage.ARABIC) "محادثة مع رمسيس" else "Chat with Ramses"
                    )
                    chatDao.insertSession(newSession)
                    firestoreRepo.saveSession(newSession, userId)
                    freshId
                }

                _currentSessionId.value = targetSessionId
                prefs.edit().putString("current_session_id", targetSessionId).apply()
                observeMessagesForSession(targetSessionId)

                withContext(Dispatchers.Main) {
                    onComplete?.invoke(true, restoredCount)
                }
            } catch (e: Exception) {
                Log.e("RamsesVM", "Failed restoring chat history from Google account: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(false, 0)
                }
            } finally {
                _isSyncingChatHistory.value = false
            }
        }
    }

    /**
     * Manual trigger for cloud chat synchronization with the user's Google account.
     */
    fun triggerCloudChatSync(onComplete: (Boolean, Int) -> Unit = { _, _ -> }) {
        val uid = authManager.currentUser.value?.uid
        if (uid != null) {
            syncAndRestoreUserChatHistory(uid, onComplete)
        } else {
            onComplete(false, 0)
        }
    }

    // --- In-App Self-Development Studio (Token Solver + Live Overrides + GitHub CI Push) ---
    fun applyLiveSelfDevConfig(config: AppSelfDevConfig) {
        val clean = config.normalized()
        _appSelfDevConfig.value = clean
        prefs.edit().putString("app_self_dev_config_json", clean.toJsonString()).apply()
    }

    fun resetSelfDevConfig() {
        val preserved = AppSelfDevConfig(
            githubOwnerRepo = _appSelfDevConfig.value.githubOwnerRepo,
            githubBranch = _appSelfDevConfig.value.githubBranch,
            githubWorkflowFile = _appSelfDevConfig.value.githubWorkflowFile
        ).normalized()
        _appSelfDevConfig.value = preserved
        prefs.edit().putString("app_self_dev_config_json", preserved.toJsonString()).apply()
        _devStudioStatus.value = DevStudioStatus.Idle
    }

    fun saveGithubSettings(repo: String, branch: String, workflow: String, token: String) {
        val cleanConfig = _appSelfDevConfig.value.copy(
            githubOwnerRepo = repo.trim().removePrefix("https://github.com/").trim('/'),
            githubBranch = branch.trim().ifBlank { "main" },
            githubWorkflowFile = workflow.trim().ifBlank { "android.yml" }
        ).normalized()
        _appSelfDevConfig.value = cleanConfig
        prefs.edit().putString("app_self_dev_config_json", cleanConfig.toJsonString()).apply()

        val cleanToken = token.trim()
        _savedGithubToken.value = cleanToken
        SecureKeyStoreHelper.saveEncryptedPref(
            prefs = prefs,
            encryptedKey = "enc_github_pat_v1",
            legacyPlainKey = "legacy_github_pat",
            plainValue = cleanToken
        )
    }

    fun analyzeIssuesWithTokens(issuesText: String) {
        val cleanIssues = issuesText.trim()
        if (cleanIssues.isEmpty()) return
        val isArabic = _appLanguage.value == AppLanguage.ARABIC
        val currentCfg = _appSelfDevConfig.value.normalized()

        viewModelScope.launch {
            _devStudioStatus.value = DevStudioStatus.Analyzing(
                if (isArabic) "جارٍ تحليل المشكلات بالتوكنز وتوليد التعديل..." else "Analyzing issues with Gemini tokens..."
            )

            val metaPrompt = """
                You are the lead Android/Kotlin & Jetpack Compose self-development engineer embedded inside the "اسأل رمسيس / Ramses AI" app.
                The user wants to fix or upgrade the app in-place using their AI tokens without returning to Google AI Studio.

                [Existing Architecture Modules]:
                - app/src/main/java/com/example/MainActivity.kt (Scaffold, Frosted Modals, Plus Menu, Model Selector, Gemini/Ramses Theme wiring)
                - app/src/main/java/com/example/ui/viewmodel/RamsesViewModel.kt (ViewModel, Deep Research pipeline, RAG orchestration, Dev Studio)
                - app/src/main/java/com/example/data/api/GeminiApiClient.kt (SSE streaming, Deep Research prompt, thinkingConfig)
                - app/src/main/java/com/example/data/repository/FirestoreRagRepository.kt (Book-first RAG chunk retrieval)
                - app/src/main/java/com/example/ui/theme/Color.kt & Theme.kt & LiquidGlassStyle.kt (Royal Sapphire Gemini Blue & Liquid Glass opacity)

                [Current Live Self-Dev Runtime JSON]:
                ${currentCfg.toJsonString()}

                [User Reported Issues / Requested Improvements]:
                $cleanIssues

                Respond strictly with:
                1. Clear, concise engineering diagnosis explaining how issues 1, 2, 3 are fixed (${if (isArabic) "بالعربية" else "in English"}).
                2. A ```json block containing ONLY the updated tunable runtime keys you recommend (keep keys: customSystemPromptAppend, deepResearchBookWeightPercent [50..95], deepResearchMaxChunks [8..32], responseTemperature [0.15..1.0], geminiBlueIntensity [0.3..1.0], glassOpacityBoost [0.0..0.35], customQuickPromptsAr, customQuickPromptsEn).
                3. A ```kotlin diff/patch block showing the exact Kotlin/Compose changes for GitHub commit.
            """.trimIndent()

            try {
                val res = geminiClient.streamRamsesResponse(
                    prompt = metaPrompt,
                    history = emptyList(),
                    imageBitmap = null,
                    enableSearchGrounding = false,
                    isVoiceCall = false,
                    customApiKey = _customGeminiApiKey.value,
                    ragContext = emptyList(),
                    appLanguage = _appLanguage.value,
                    gemPersona = "CODE",
                    isDeepResearch = false,
                    onUnauthorized = {},
                    onChunk = {}
                )

                if (res.isError || res.text.isBlank()) {
                    _devStudioStatus.value = DevStudioStatus.Error(
                        res.text.ifBlank {
                            if (isArabic) "تعذر تشغيل محرك التطوير بالذكاء؛ تأكد من إضافة مفتاح Google AI Studio الشخصي والاتصال بالإنترنت."
                            else "Unable to run AI Self-Dev analysis; verify your personal Google AI Studio API key and network."
                        }
                    )
                    return@launch
                }

                val parsedResult = parseSelfDevAnalysisResponse(res.text, currentCfg)
                _devStudioStatus.value = DevStudioStatus.Ready(parsedResult)
            } catch (e: Exception) {
                val safeMsg = SecureKeyStoreHelper.redactSecret(e.localizedMessage, _customGeminiApiKey.value)
                _devStudioStatus.value = DevStudioStatus.Error(
                    if (isArabic) "فشل التحليل: $safeMsg" else "Analysis failed: $safeMsg"
                )
            }
        }
    }

    internal fun parseSelfDevAnalysisResponse(
        rawText: String,
        baseConfig: AppSelfDevConfig
    ): SelfDevAnalysisResult {
        val jsonBlockRegex = Regex("```(?:json|JSON)\\s*([\\s\\S]*?)```")
        val kotlinBlockRegex = Regex("```(?:kotlin|diff)\\s*([\\s\\S]*?)```")

        val jsonPayload = jsonBlockRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()
        val parsedSuggestedConfig = if (!jsonPayload.isNullOrBlank()) {
            try {
                val obj = org.json.JSONObject(jsonPayload)
                val arPrompts = obj.optJSONArray("customQuickPromptsAr")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotBlank() } }
                } ?: baseConfig.customQuickPromptsAr
                val enPrompts = obj.optJSONArray("customQuickPromptsEn")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).trim().takeIf { it.isNotBlank() } }
                } ?: baseConfig.customQuickPromptsEn

                baseConfig.copy(
                    customSystemPromptAppend = obj.optString("customSystemPromptAppend", baseConfig.customSystemPromptAppend),
                    deepResearchBookWeightPercent = obj.optInt("deepResearchBookWeightPercent", baseConfig.deepResearchBookWeightPercent),
                    deepResearchMaxChunks = obj.optInt("deepResearchMaxChunks", baseConfig.deepResearchMaxChunks),
                    responseTemperature = obj.optDouble("responseTemperature", baseConfig.responseTemperature.toDouble()).toFloat(),
                    geminiBlueIntensity = obj.optDouble("geminiBlueIntensity", baseConfig.geminiBlueIntensity.toDouble()).toFloat(),
                    glassOpacityBoost = obj.optDouble("glassOpacityBoost", baseConfig.glassOpacityBoost.toDouble()).toFloat(),
                    customQuickPromptsAr = arPrompts,
                    customQuickPromptsEn = enPrompts
                ).normalized()
            } catch (_: Exception) {
                baseConfig
            }
        } else {
            baseConfig
        }

        val kotlinPatch = kotlinBlockRegex.findAll(rawText)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n\n// ---\n\n")

        val diagnosisOnly = rawText
            .replace(jsonBlockRegex, "")
            .replace(kotlinBlockRegex, "")
            .trim()
            .ifBlank { rawText.trim() }

        return SelfDevAnalysisResult(
            diagnosisSummary = diagnosisOnly,
            suggestedConfig = parsedSuggestedConfig,
            kotlinCodePatch = kotlinPatch,
            targetFiles = listOf("MainActivity.kt", "RamsesViewModel.kt", "GeminiApiClient.kt"),
            rawResponseText = rawText
        )
    }

    fun pushSelfDevUpdateToGitHub(
        issuesText: String,
        patchContent: String,
        diagnosis: String,
        triggerBuild: Boolean
    ) {
        val cfg = _appSelfDevConfig.value
        val token = _savedGithubToken.value
        val isArabic = _appLanguage.value == AppLanguage.ARABIC
        viewModelScope.launch {
            _devStudioStatus.value = DevStudioStatus.Publishing(
                if (triggerBuild) {
                    if (isArabic) "جارٍ رفع الكود إلى GitHub وتشغيل بناء APK..." else "Pushing patch & triggering GitHub Actions APK build..."
                } else {
                    if (isArabic) "جارٍ رفع ملف التعديل البرمجي إلى GitHub..." else "Pushing Kotlin patch to GitHub..."
                }
            )
            val result = githubClient.pushPatchAndOptionallyTriggerBuild(
                ownerRepo = cfg.githubOwnerRepo,
                branch = cfg.githubBranch,
                workflowFile = cfg.githubWorkflowFile,
                githubToken = token,
                issuesText = issuesText,
                patchContent = patchContent,
                diagnosisSummary = diagnosis,
                triggerWorkflowBuild = triggerBuild,
                isArabic = isArabic
            )
            _devStudioStatus.value = if (result.isSuccess) {
                DevStudioStatus.Published(result.message, result.htmlUrl)
            } else {
                DevStudioStatus.Error(result.message)
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun disposeForTesting() {
        onCleared()
    }

    override fun onCleared() {
        super.onCleared()
        startupIoJob?.cancel()
        authObserverJob?.cancel()
        currentMessageJob?.cancel()
        messageCollectorJob?.cancel()
        cloudBooksListenerJob?.cancel()
        cloudFoldersListenerJob?.cancel()
        inAppNotificationJob?.cancel()
        geminiLiveClient.stopSession()
        ttsHelper.shutdown()
        speechHelper.stopListening()
    }
}
