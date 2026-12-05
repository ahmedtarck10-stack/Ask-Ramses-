package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.model.AppLanguage
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.GlassThemeMode
import com.example.data.model.MessageSender
import com.example.service.ConversationExporter
import com.example.service.RamsesNotificationManager
import com.example.ui.components.AppDevStudioDialog
import com.example.ui.components.ApplyFrostedDialogWindowBlur
import com.example.ui.components.AuthSignInDialog
import com.example.ui.components.ChatHistoryDialog
import com.example.ui.components.ChatMessageBubble
import com.example.ui.components.GeminiLiveVoiceScreen
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.PharaonicQuizDialog
import com.example.ui.components.RoyalBookmarksDialog
import com.example.ui.components.denseOptionCardSurface
import com.example.ui.components.frostedModalSurface
import com.example.ui.components.liquidGlassSurface
import com.example.service.GeminiLiveWebSocketClient
import com.example.ui.components.GoogleLogo
import com.example.ui.components.InteractiveWidgetsDialog
import com.example.ui.components.RagKnowledgeDialog
import com.example.ui.components.Ramses3DArtifactDialog
import com.example.ui.components.RamsesAvatar3DView
import com.example.ui.components.RamsesHeader
import com.example.ui.components.RamsesInputBar
import com.example.ui.components.SideMenuDrawer
import com.example.ui.components.isRobolectricRuntime
import com.example.ui.components.rememberRamsesHaptics
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.EgyptianCyan
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiDeepMidnight
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.GeminiLightCanvas
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.LiquidGlassSemiWhite
import com.example.ui.theme.LocalGeminiBlueMode
import com.example.ui.theme.LocalLiquidGlassLightMode
import com.example.ui.theme.PharaonicMidnight
import com.example.ui.theme.RamsesTheme
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldLight
import com.example.firebase.configureAppCheck
import com.example.ui.viewmodel.RamsesViewModel
import com.example.widget.RamsesWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: RamsesViewModel by viewModels()
    private val pendingWidgetAction = MutableStateFlow<String?>(null)
    private val pendingWidgetPrompt = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        handleWidgetIntent(intent)
        enableEdgeToEdge()

        setContent {
            val glassThemeMode by viewModel.glassThemeMode.collectAsStateWithLifecycle()
            val is3DViewMode by viewModel.is3DViewMode.collectAsStateWithLifecycle()
            val selectedGem by viewModel.selectedGem.collectAsStateWithLifecycle()
            val appSelfDevConfig by viewModel.appSelfDevConfig.collectAsStateWithLifecycle()
            val widgetAction by pendingWidgetAction.collectAsStateWithLifecycle()
            val widgetPrompt by pendingWidgetPrompt.collectAsStateWithLifecycle()
            RamsesTheme(
                darkTheme = glassThemeMode == GlassThemeMode.DARK_PHARAONIC,
                geminiBlueMode = !is3DViewMode || selectedGem != "RAMSES",
                geminiBlueIntensity = appSelfDevConfig.geminiBlueIntensity,
                glassOpacityBoost = appSelfDevConfig.glassOpacityBoost
            ) {
                RamsesApp(
                    viewModel = viewModel,
                    pendingWidgetAction = widgetAction,
                    pendingWidgetPrompt = widgetPrompt,
                    onConsumeWidgetAction = {
                        pendingWidgetAction.value = null
                        pendingWidgetPrompt.value = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        val action = intent?.getStringExtra(RamsesWidgetProvider.EXTRA_WIDGET_ACTION)
        val prompt = intent?.getStringExtra(RamsesWidgetProvider.EXTRA_WIDGET_PROMPT)
        if (!prompt.isNullOrBlank()) {
            pendingWidgetPrompt.value = prompt
        }
        if (!action.isNullOrBlank()) {
            pendingWidgetAction.value = action
        }
    }
}

@Composable
fun RamsesApp(
    viewModel: RamsesViewModel,
    pendingWidgetAction: String? = null,
    pendingWidgetPrompt: String? = null,
    onConsumeWidgetAction: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isSearchGroundingEnabled by viewModel.isSearchGroundingEnabled.collectAsStateWithLifecycle()
    val selectedImageBitmap by viewModel.selectedImageBitmap.collectAsStateWithLifecycle()
    val customGeminiApiKey by viewModel.customGeminiApiKey.collectAsStateWithLifecycle()
    val isOAuthAuthorized = customGeminiApiKey.isNotBlank()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val sessionSummaries by viewModel.sessionSummaries.collectAsStateWithLifecycle()
    val currentSessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    val ragDocuments by viewModel.ragDocuments.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val voiceGender by viewModel.voiceGender.collectAsStateWithLifecycle()

    val isGeminiLiveActive by viewModel.isGeminiLiveActive.collectAsStateWithLifecycle()
    val voiceCallState by viewModel.voiceCallState.collectAsStateWithLifecycle()
    val currentVoiceTranscript by viewModel.currentVoiceTranscript.collectAsStateWithLifecycle()
    val liveModelSpeechTranscript by viewModel.liveModelSpeechTranscript.collectAsStateWithLifecycle()
    val liveConnectionStatus by viewModel.liveConnectionStatus.collectAsStateWithLifecycle()
    val isLiveMicMuted by viewModel.isLiveMicMuted.collectAsStateWithLifecycle()
    val isLiveSpeakerMuted by viewModel.isLiveSpeakerMuted.collectAsStateWithLifecycle()
    val isLiveSpeechPaused by viewModel.isLiveSpeechPaused.collectAsStateWithLifecycle()
    val isVoiceTyping by viewModel.isVoiceTyping.collectAsStateWithLifecycle()
    val liveRmsDb by viewModel.combinedRmsDb.collectAsStateWithLifecycle()
    val streamingMessage by viewModel.streamingMessage.collectAsStateWithLifecycle()
    val is3DViewMode by viewModel.is3DViewMode.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val isAutoSpeakEnabled by viewModel.isAutoSpeakEnabled.collectAsStateWithLifecycle()
    val isDeepResearchMode by viewModel.isDeepResearchMode.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val selectedGem by viewModel.selectedGem.collectAsStateWithLifecycle()
    val avatarRigConfig by viewModel.avatarRigConfig.collectAsStateWithLifecycle()
    val fileSearchPipelineState by viewModel.fileSearchPipelineState.collectAsStateWithLifecycle()
    val linkedSearchInstance by viewModel.linkedSearchInstance.collectAsStateWithLifecycle()
    val searchInstanceConfig by viewModel.searchInstanceConfig.collectAsStateWithLifecycle()
    val cloudRagBooks by viewModel.cloudRagBooks.collectAsStateWithLifecycle()
    val cloudRagFolders by viewModel.cloudRagFolders.collectAsStateWithLifecycle()
    val isSyncingChatHistory by viewModel.isSyncingChatHistory.collectAsStateWithLifecycle()
    val cloudRagSyncState by viewModel.cloudRagSyncState.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val dailyWisdomEnabled by viewModel.dailyWisdomEnabled.collectAsStateWithLifecycle()
    val inAppNotification by viewModel.inAppNotification.collectAsStateWithLifecycle()
    val glassThemeMode by viewModel.glassThemeMode.collectAsStateWithLifecycle()
    val sceneEnvironmentTheme by viewModel.sceneEnvironmentTheme.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val appSelfDevConfig by viewModel.appSelfDevConfig.collectAsStateWithLifecycle()
    val savedGithubToken by viewModel.savedGithubToken.collectAsStateWithLifecycle()
    val devStudioStatus by viewModel.devStudioStatus.collectAsStateWithLifecycle()
    val bookmarkedMessageIds = remember(bookmarks) { bookmarks.map { it.messageId }.toSet() }

    val isLightMode = LocalLiquidGlassLightMode.current
    val isGeminiBlueMode = LocalGeminiBlueMode.current
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()
    val accentCyan = LiquidGlassPalette.accentCyan()
    val haptics = rememberRamsesHaptics()

    var wasLoading by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (wasLoading && !isLoading && messages.isNotEmpty()) {
            haptics.performSendPulse()
        }
        wasLoading = isLoading
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setAppInForeground(true)
                    viewModel.syncPrefsFromWidgets()
                }
                Lifecycle.Event.ON_STOP -> viewModel.setAppInForeground(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var inputText by remember { mutableStateOf("") }
    var showAuthDialog by remember { mutableStateOf(false) }
    var isGoogleSigningIn by remember { mutableStateOf(false) }
    var googleSignInError by remember { mutableStateOf<String?>(null) }
    var showRagDialog by remember { mutableStateOf(false) }

    fun triggerOneTapGoogleOAuth() {
        googleSignInError = null
        showAuthDialog = true
    }

    var show3DArtifactsDialog by remember { mutableStateOf(false) }
    var showChatHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var historySearchQuery by remember { mutableStateOf("") }
    val historyMessageHits by remember(historySearchQuery) {
        viewModel.searchChatHistory(historySearchQuery)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    var showBookmarksDialog by rememberSaveable { mutableStateOf(false) }
    var showQuizDialog by rememberSaveable { mutableStateOf(false) }
    var showWidgetsDialog by rememberSaveable { mutableStateOf(false) }
    var showModelSelectorDialog by remember { mutableStateOf(false) }
    var showPlusMenuDialog by remember { mutableStateOf(false) }
    var showDevStudioDialog by rememberSaveable { mutableStateOf(false) }
    var showOpeningSplash by rememberSaveable { mutableStateOf(!isRobolectricRuntime()) }

    LaunchedEffect(showOpeningSplash) {
        if (showOpeningSplash) {
            delay(2000L)
            showOpeningSplash = false
        }
    }

    fun shareQuoteCard(quoteText: String, personaLabel: String) {
        coroutineScope.launch(Dispatchers.IO) {
            val file = runCatching {
                ConversationExporter.createShareQuoteCardPngFile(
                    context = context,
                    quoteText = quoteText,
                    personaLabel = personaLabel,
                    isArabic = appLanguage == AppLanguage.ARABIC,
                    isLightTheme = isLightMode
                )
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (file != null) {
                    ConversationExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = "image/png",
                        chooserTitle = if (appLanguage == AppLanguage.ARABIC) "مشاركة بطاقة رمسيس" else "Share Ramses Card"
                    )
                } else {
                    Toast.makeText(
                        context,
                        if (appLanguage == AppLanguage.ARABIC) "تعذر إنشاء بطاقة المشاركة" else "Unable to generate share card",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun shareGeneratedImage(imageBase64: String) {
        coroutineScope.launch(Dispatchers.IO) {
            val file = runCatching {
                ConversationExporter.createImageFileFromBase64(context, imageBase64)
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (file != null) {
                    ConversationExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = "image/png",
                        chooserTitle = if (appLanguage == AppLanguage.ARABIC) "حفظ ومشاركة الصورة" else "Save & Share Image"
                    )
                } else {
                    Toast.makeText(
                        context,
                        if (appLanguage == AppLanguage.ARABIC) "تعذر تجهيز الصورة للمشاركة" else "Unable to prepare image for sharing",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun exportCurrentChatPdf() {
        val currentSession = sessions.firstOrNull { it.id == currentSessionId }
        val sessionTitle = currentSession?.title
            ?: if (appLanguage == AppLanguage.ARABIC) "محادثة مع رمسيس" else "Chat with Ramses"
        val messagesSnapshot = messages
        coroutineScope.launch(Dispatchers.IO) {
            val file = runCatching {
                ConversationExporter.createConversationPdfFile(
                    context = context,
                    sessionTitle = sessionTitle,
                    messages = messagesSnapshot,
                    isArabic = appLanguage == AppLanguage.ARABIC
                )
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (file != null) {
                    ConversationExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = "application/pdf",
                        chooserTitle = if (appLanguage == AppLanguage.ARABIC) "تصدير المحادثة كملف PDF" else "Export Conversation PDF"
                    )
                } else {
                    Toast.makeText(
                        context,
                        if (appLanguage == AppLanguage.ARABIC) "تعذر إنشاء ملف PDF" else "Unable to export PDF",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val splitListState = rememberLazyListState()
    val fullListState = rememberLazyListState()
    val activeListState = if (is3DViewMode) splitListState else fullListState
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var autoFollowStream by remember { mutableStateOf(true) }
    val canScrollDown by remember(is3DViewMode) {
        derivedStateOf { activeListState.canScrollForward }
    }

    // Track manual user scroll gestures so streaming never fights or blocks manual scrolling
    LaunchedEffect(activeListState) {
        snapshotFlow {
            activeListState.isScrollInProgress to activeListState.canScrollForward
        }.collect { (scrolling, canForward) ->
            if (scrolling && canForward) {
                autoFollowStream = false
            } else if (!canForward) {
                autoFollowStream = true
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen && !isGeminiLiveActive) {
        coroutineScope.launch { drawerState.close() }
    }

    BackHandler(enabled = isGeminiLiveActive) {
        viewModel.endGeminiLiveCall()
    }

    // Scroll to bottom when a new message is sent/added
    LaunchedEffect(messages.size, is3DViewMode) {
        if (!isGeminiLiveActive && messages.isNotEmpty()) {
            autoFollowStream = true
            kotlinx.coroutines.yield()
            val total = activeListState.layoutInfo.totalItemsCount
            if (total > 0) {
                try {
                    activeListState.animateScrollToItem((total - 1).coerceAtLeast(0))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
    }

    // Follow streaming text smoothly only when actively streaming/loading and user has not scrolled up
    LaunchedEffect(streamingMessage?.text?.length, isLoading, is3DViewMode) {
        if (!isGeminiLiveActive && autoFollowStream && !activeListState.isScrollInProgress && (streamingMessage != null || isLoading)) {
            kotlinx.coroutines.yield()
            val total = activeListState.layoutInfo.totalItemsCount
            if (total > 0) {
                try {
                    activeListState.scrollToItem((total - 1).coerceAtLeast(0))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
    }

    // Audio record permission launcher for Gemini Live call
    val geminiLivePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startGeminiLiveCall()
        } else {
            Toast.makeText(context, if (appLanguage == AppLanguage.ARABIC) "إذن الميكروفون مطلوب للتفاعل الصوتي" else "Microphone permission required for voice interaction", Toast.LENGTH_SHORT).show()
        }
    }

    // Audio record permission launcher for voice typing
    val voiceTypingPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startVoiceTyping()
        } else {
            Toast.makeText(
                context,
                if (appLanguage == AppLanguage.ARABIC) "إذن الميكروفون مطلوب للإملاء الصوتي" else "Microphone permission required for voice typing",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            pendingNotificationAction?.invoke()
        } else {
            Toast.makeText(
                context,
                if (appLanguage == AppLanguage.ARABIC) {
                    "يرجى السماح بإذن الإشعارات من الإعدادات لاستلام التنبيهات"
                } else {
                    "Please allow notifications permission to receive alerts"
                },
                Toast.LENGTH_SHORT
            ).show()
        }
        pendingNotificationAction = null
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            RamsesNotificationManager.hasNotificationPermission(context)
        ) {
            action()
        } else {
            pendingNotificationAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Android Photo Picker launcher for multimodal analysis (clamped to <= 1536px to prevent OOM)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val maxDimension = 1536
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val width = info.size.width
                        val height = info.size.height
                        if (width > maxDimension || height > maxDimension) {
                            val scale = maxDimension.toFloat() / maxOf(width, height).toFloat()
                            decoder.setTargetSize(
                                (width * scale).toInt().coerceAtLeast(1),
                                (height * scale).toInt().coerceAtLeast(1)
                            )
                        }
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = true
                    }
                } else {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    var sampleSize = 1
                    while (
                        boundsOpts.outWidth / sampleSize > maxDimension ||
                        boundsOpts.outHeight / sampleSize > maxDimension
                    ) {
                        sampleSize *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: throw IllegalStateException("Unable to open image stream")
                }
                viewModel.attachImage(bitmap)
                Toast.makeText(context, "Image attached for analysis", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Could not load image: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Plus-menu PDF picker for direct PDF-to-RAG conversion & Cloud/Local indexing
    val plusPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.convertAndUploadPdfsToCloudFirebase(uris) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(pendingWidgetAction) {
        val action = pendingWidgetAction ?: return@LaunchedEffect
        showOpeningSplash = false
        viewModel.syncPrefsFromWidgets()
        when (action) {
            RamsesWidgetProvider.WIDGET_ACTION_NEW_CHAT -> viewModel.startNewSession()
            RamsesWidgetProvider.WIDGET_ACTION_OPEN_QUIZ -> showQuizDialog = true
            RamsesWidgetProvider.WIDGET_ACTION_OPEN_3D -> show3DArtifactsDialog = true
            RamsesWidgetProvider.WIDGET_ACTION_OPEN_RAG -> showRagDialog = true
            RamsesWidgetProvider.WIDGET_ACTION_OPEN_WIDGETS -> showWidgetsDialog = true
            RamsesWidgetProvider.WIDGET_ACTION_DEEP_RESEARCH -> {
                viewModel.setDeepResearchMode(true)
                Toast.makeText(
                    context,
                    if (appLanguage == AppLanguage.ARABIC) "وضع البحث العميق نشط — اكتب سؤالك الآن" else "Deep Research enabled — ask your question",
                    Toast.LENGTH_SHORT
                ).show()
            }
            RamsesWidgetProvider.WIDGET_ACTION_SIGN_IN -> {
                triggerOneTapGoogleOAuth()
            }
            RamsesWidgetProvider.WIDGET_ACTION_ASK_PROMPT -> {
                val prompt = pendingWidgetPrompt?.trim().orEmpty()
                if (prompt.isNotBlank()) {
                    viewModel.sendMessage(prompt)
                }
            }
            RamsesWidgetProvider.WIDGET_ACTION_VOICE_TYPING -> {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    viewModel.startVoiceTyping()
                } else {
                    voiceTypingPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            RamsesWidgetProvider.WIDGET_ACTION_LIVE_CALL -> {
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    viewModel.startGeminiLiveCall()
                } else {
                    geminiLivePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            else -> Unit
        }
        onConsumeWidgetAction()
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (appLanguage == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    when {
                        isGeminiLiveActive -> Color.Transparent
                        is3DViewMode && !isGeminiBlueMode -> Color.Transparent
                        isGeminiBlueMode && isLightMode -> GeminiLightCanvas
                        isGeminiBlueMode -> GeminiDeepMidnight
                        isLightMode -> Color(0xFFF4F4F6)
                        else -> Color.Black
                    }
                )
        ) {
            if (!isGeminiLiveActive) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                drawerContent = {
                    SideMenuDrawer(
                        userProfile = userProfile,
                        isOAuthAuthorized = isOAuthAuthorized,
                        sessions = sessions,
                        currentSessionId = currentSessionId,
                        selectedGem = selectedGem,
                        onSelectGem = { gemId -> viewModel.selectGem(gemId) },
                        appLanguage = appLanguage,
                        onToggleLanguage = { viewModel.toggleLanguage() },
                        glassThemeMode = glassThemeMode,
                        onToggleGlassTheme = { viewModel.toggleGlassThemeMode() },
                        sceneEnvironmentTheme = sceneEnvironmentTheme,
                        onSelectSceneEnvironment = { themeItem -> viewModel.setSceneEnvironmentTheme(themeItem) },
                        showSceneEnvironmentControls = false,
                        bookmarksCount = bookmarks.size,
                        onOpenBookmarksDialog = { showBookmarksDialog = true },
                        onOpenQuizDialog = { showQuizDialog = true },
                        onExportCurrentChatPdf = { exportCurrentChatPdf() },
                        voiceGender = voiceGender,
                        onSelectVoiceGender = { gender -> viewModel.setVoiceGender(gender) },
                        notificationsEnabled = notificationsEnabled,
                        onToggleNotifications = { enabled ->
                            if (enabled) {
                                runWithNotificationPermission { viewModel.setNotificationsEnabled(true) }
                            } else {
                                viewModel.setNotificationsEnabled(false)
                            }
                        },
                        dailyWisdomEnabled = dailyWisdomEnabled,
                        onToggleDailyWisdom = { enabled ->
                            if (enabled) {
                                runWithNotificationPermission { viewModel.setDailyWisdomEnabled(true) }
                            } else {
                                viewModel.setDailyWisdomEnabled(false)
                            }
                        },
                        onSendTestNotification = {
                            runWithNotificationPermission { viewModel.sendTestNotification() }
                        },
                        onSelectSession = { sid -> viewModel.switchSession(sid) },
                        onTogglePinSession = { sid -> viewModel.togglePinSession(sid) },
                        onDeleteSession = { sid -> viewModel.deleteSession(sid) },
                        onClearAllChats = { viewModel.clearAllConversations() },
                        isSearchGroundingEnabled = isSearchGroundingEnabled,
                        onToggleSearchGrounding = { viewModel.toggleSearchGrounding() },
                        onOpenAuthDialog = { showAuthDialog = true },
                        onOpenRagDialog = { showRagDialog = true },
                        onOpen3DArtifactsDialog = { show3DArtifactsDialog = true },
                        onOpenChatHistoryDialog = { showChatHistoryDialog = true },
                        onOpenDevStudioDialog = { showDevStudioDialog = true },
                        onOpenWidgetsDialog = { showWidgetsDialog = true },
                        onNewChatClick = { viewModel.startNewSession() },
                        onVoiceCallClick = {
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasPermission) {
                                viewModel.startGeminiLiveCall()
                            } else {
                                geminiLivePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onCloseDrawer = {
                            coroutineScope.launch { drawerState.close() }
                        }
                    )
                }
            ) {
                LiquidGlassBackground(
                    is3DMode = is3DViewMode,
                    suppressOpaqueLayer = isGeminiLiveActive || (is3DViewMode && !isGeminiBlueMode)
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        topBar = {
                            RamsesHeader(
                                isOAuthAuthorized = isOAuthAuthorized,
                                userProfile = userProfile,
                                appLanguage = appLanguage,
                                selectedModelName = selectedModel,
                                onModelClick = { showModelSelectorDialog = true },
                                onToggleLanguage = { viewModel.toggleLanguage() },
                                onProfileClick = { showAuthDialog = true },
                                onOpen3DArtifactsClick = { show3DArtifactsDialog = true },
                                is3DAvatarMode = is3DViewMode,
                                onToggle3DAvatarMode = { viewModel.toggle3DViewMode() },
                                onMenuClick = {
                                    coroutineScope.launch { drawerState.open() }
                                },
                                modifier = Modifier.statusBarsPadding()
                            )
                        },
                bottomBar = {
                    RamsesInputBar(
                        inputText = inputText,
                        onInputTextChanged = { inputText = it },
                        onSendMessage = { text ->
                            viewModel.sendMessage(text)
                            inputText = ""
                        },
                        onAttachClick = {
                            showPlusMenuDialog = true
                        },
                        onMicVoiceTypingClick = {
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasPermission) {
                                if (isVoiceTyping) {
                                    viewModel.stopVoiceTyping()
                                } else {
                                    viewModel.startVoiceTyping()
                                }
                            } else {
                                voiceTypingPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onGeminiLiveClick = {
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasPermission) {
                                viewModel.startGeminiLiveCall()
                            } else {
                                geminiLivePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        selectedImageBitmap = selectedImageBitmap,
                        onClearAttachedImage = { viewModel.clearAttachedImage() },
                        isListeningVoiceTyping = isVoiceTyping,
                        isDeepResearchMode = isDeepResearchMode,
                        onClearDeepResearchMode = { viewModel.setDeepResearchMode(false) },
                        appLanguage = appLanguage
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (is3DViewMode) {
                        // =========================================================================
                        // SPLIT VIEW MODE: Zero-Gap Resizable 3D Stage + Liquid Glass Sheet
                        // =========================================================================
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Transparent)
                        ) {
                            val density = LocalDensity.current
                            val totalHeightDp = maxHeight
                            val totalHeightPx = with(density) { totalHeightDp.toPx().coerceAtLeast(1f) }
                            val hasConversation = messages.isNotEmpty() || streamingMessage != null || isLoading
                            val defaultTopFraction = if (hasConversation) 0.34f else 0.44f

                            var manualTopFraction by rememberSaveable { mutableStateOf<Float?>(null) }
                            var isDraggingSplitHandle by remember { mutableStateOf(false) }

                            LaunchedEffect(hasConversation, currentSessionId) {
                                manualTopFraction = null
                            }

                            val targetTopFraction = (manualTopFraction ?: defaultTopFraction).coerceIn(0.16f, 0.72f)
                            val animatedTopFraction by animateFloatAsState(
                                targetValue = targetTopFraction,
                                animationSpec = if (isDraggingSplitHandle) {
                                    snap()
                                } else {
                                    tween(durationMillis = 240, easing = FastOutSlowInEasing)
                                },
                                label = "split_sheet_top_fraction"
                            )
                            val top3DHeight = totalHeightDp * animatedTopFraction
                            val bottomSheetHeight = (totalHeightDp - top3DHeight).coerceAtLeast(108.dp)
                            val avatarScaleMultiplier = 1.15f
                            val avatarVerticalOffset = 0.0f

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Transparent)
                            ) {
                                // 1. DYNAMIC TOP 3D STAGE (lowered anchor so head & crown stay visible when enlarged)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(top3DHeight)
                                        .background(Color.Transparent)
                                ) {
                                    val canMountMainAvatar = !showOpeningSplash && !isGeminiLiveActive && !show3DArtifactsDialog && !showChatHistoryDialog && !showQuizDialog && !showBookmarksDialog
                                    if (canMountMainAvatar) {
                                        RamsesAvatar3DView(
                                            modifier = Modifier.fillMaxSize(),
                                            isSpeaking = isSpeaking,
                                            isListening = isVoiceTyping,
                                            isThinking = isLoading,
                                            rmsDb = liveRmsDb,
                                            appLanguage = appLanguage,
                                            rigConfig = avatarRigConfig,
                                            onStopSpeaking = { viewModel.stopSpeaking() },
                                            onToggleAutoSpeak = { viewModel.toggleAutoSpeak() },
                                            isAutoSpeakEnabled = isAutoSpeakEnabled,
                                            showBackgroundGradient = false,
                                            pureBlackBackground = true,
                                            sceneSlot = "main",
                                            verticalOffset = avatarVerticalOffset,
                                            scaleMultiplier = avatarScaleMultiplier,
                                            environmentTheme = sceneEnvironmentTheme,
                                            onCycleEnvironmentTheme = { viewModel.cycleSceneEnvironmentTheme() },
                                            showSpeakerButton = false
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black)
                                        )
                                    }
                                }

                                // 2. FLOATING APPLE LIQUID GLASS CHAT / QUICK PROMPTS SHEET (Flush against 3D stage, 0 gap)
                                val splitGlassShape = RoundedCornerShape(
                                    topStart = 28.dp,
                                    topEnd = 28.dp,
                                    bottomStart = 24.dp,
                                    bottomEnd = 24.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(bottomSheetHeight)
                                        .padding(horizontal = 10.dp)
                                        .liquidGlassSurface(
                                            shape = splitGlassShape,
                                            tintColor = LiquidGlassSemiWhite,
                                            topAlpha = 0.22f,
                                            bottomAlpha = 0.09f,
                                            borderWidth = 1.1.dp,
                                            elevated = true,
                                            shadowElevation = 12.dp
                                        )
                                ) {
                                    // Sleek rectangular grabber bar tucked tight at the top edge right below statue's heels
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 6.dp)
                                            .width(if (isDraggingSplitHandle) 56.dp else 44.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                if (isDraggingSplitHandle) {
                                                    primaryText.copy(alpha = 0.85f)
                                                } else {
                                                    primaryText.copy(alpha = 0.42f)
                                                }
                                            )
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = 15.dp)
                                    ) {
                                        // Conversation Area inside the Liquid Glass bottom container
                                        if (messages.isEmpty() && streamingMessage == null) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .verticalScroll(rememberScrollState())
                                                    .padding(horizontal = 12.dp)
                                                    .padding(bottom = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Top
                                            ) {
                                                Text(
                                                    text = if (appLanguage == AppLanguage.ARABIC) {
                                                        "تحدث أو اكتب لرمسيس لمساعدتك، وحلّق للعالم:"
                                                    } else {
                                                        "Speak or write to Rameses for royal wisdom & live search:"
                                                    },
                                                    fontFamily = AmiriFontFamily,
                                                    fontSize = 13.sp,
                                                    color = secondaryText,
                                                    textAlign = TextAlign.Center
                                                )

                                                Spacer(modifier = Modifier.height(8.dp))

                                                val quickPrompts = if (appLanguage == AppLanguage.ARABIC) {
                                                    listOf(
                                                        "من أنت يا رمسيس العظيم؟" to Icons.Default.AutoAwesome,
                                                        "حدثني عن معبد أبو سمبل وتعامد الشمس" to Icons.Default.AccountBalance,
                                                        "ما سر معركة قادش وأول معاهدة سلام؟" to Icons.Default.Security,
                                                        "وريني صورة حقيقية وموثقة لمعبد أبو سمبل" to Icons.Default.Image
                                                    )
                                                } else {
                                                    listOf(
                                                        "Who are you, O Great Rameses?" to Icons.Default.AutoAwesome,
                                                        "Tell me about Abu Simbel temple" to Icons.Default.AccountBalance,
                                                        "What is the story of Kadesh?" to Icons.Default.Security,
                                                        "Show me a verified photo of Abu Simbel Temple" to Icons.Default.Image
                                                    )
                                                }

                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    for ((promptText, promptIcon) in quickPrompts) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 48.dp)
                                                                .denseOptionCardSurface(
                                                                    accentColor = accentGold,
                                                                    isSelected = false,
                                                                    shape = RoundedCornerShape(18.dp),
                                                                    borderWidth = 1.0.dp
                                                                )
                                                                .clickable {
                                                                    haptics.performLightTap()
                                                                    viewModel.sendMessage(promptText)
                                                                }
                                                                .padding(horizontal = 13.dp, vertical = 9.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = promptIcon,
                                                                contentDescription = null,
                                                                tint = accentGold,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Text(
                                                                text = promptText,
                                                                fontFamily = AmiriFontFamily,
                                                                fontWeight = FontWeight.Medium,
                                                                fontSize = 13.5.sp,
                                                                color = primaryText,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                        val allDisplayedMessages = remember(messages, streamingMessage) {
                                            val streamMsg = streamingMessage
                                            val combined = if (
                                                streamMsg != null &&
                                                messages.none { it.id == streamMsg.id || "streaming_${it.id}" == streamMsg.id }
                                            ) {
                                                messages + streamMsg
                                            } else {
                                                messages
                                            }
                                            combined.distinctBy { it.id }
                                        }

                                        LazyColumn(
                                            state = splitListState,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (allDisplayedMessages.isNotEmpty()) {
                                                item(key = "conversation_history_top_header_split") {
                                                    ConversationRoomHistoryTopBanner(
                                                        isArabic = appLanguage == AppLanguage.ARABIC,
                                                        messageCount = allDisplayedMessages.size,
                                                        onOpenHistory = {
                                                            haptics.performLightTap()
                                                            showChatHistoryDialog = true
                                                        }
                                                    )
                                                }
                                            }
                                            items(allDisplayedMessages, key = { it.id }) { message ->
                                                val isBubbleSpeaking = isSpeaking && (
                                                    speakingMessageId == message.id ||
                                                        (speakingMessageId == null && message.id == allDisplayedMessages.lastOrNull { it.sender == MessageSender.RAMSES }?.id)
                                                    )
                                                ChatMessageBubble(
                                                    message = message,
                                                    appLanguage = appLanguage,
                                                    isSpeaking = isBubbleSpeaking,
                                                    isGuestNeedsOAuth = !isOAuthAuthorized && !message.isError && message.sender == MessageSender.RAMSES,
                                                    isBookmarked = bookmarkedMessageIds.contains(message.id),
                                                    onToggleBookmark = { viewModel.toggleBookmark(message) },
                                                    onShareCardClick = { quote, persona ->
                                                        shareQuoteCard(quote, persona)
                                                    },
                                                    onShareGeneratedImageClick = { b64 ->
                                                        shareGeneratedImage(b64)
                                                    },
                                                    onSpeakClick = { textToSpeak ->
                                                        viewModel.toggleSpeakMessage(message.id, textToSpeak)
                                                    },
                                                    onSignInClick = {
                                                        triggerOneTapGoogleOAuth()
                                                    },
                                                    onRetryClick = {
                                                        val lastUserMessage = messages.findLast { it.sender == MessageSender.USER }
                                                        if (lastUserMessage != null) {
                                                            viewModel.sendMessage(lastUserMessage.text)
                                                        }
                                                    },
                                                    onDismissErrorClick = {
                                                        viewModel.deleteMessage(message.id)
                                                    }
                                                )
                                            }

                                            if (isLoading && streamingMessage == null) {
                                                item {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 8.dp),
                                                        horizontalArrangement = Arrangement.Start,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .liquidGlassSurface(
                                                                    shape = RoundedCornerShape(18.dp),
                                                                    tintColor = RoyalGold,
                                                                    topAlpha = 0.24f,
                                                                    bottomAlpha = 0.12f
                                                                )
                                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                                        ) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                CircularProgressIndicator(
                                                                    modifier = Modifier.size(16.dp),
                                                                    color = RoyalGold,
                                                                    strokeWidth = 2.dp
                                                                )
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Text(
                                                                    text = com.example.data.model.AppStrings.thinkingMessage(appLanguage, isSearchGroundingEnabled),
                                                                    fontFamily = AmiriFontFamily,
                                                                    fontSize = 13.sp,
                                                                    color = RoyalGold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            item(key = "chat_bottom_anchor_split") {
                                                Spacer(modifier = Modifier.height(2.dp))
                                            }
                                        }
                                    }
                                    }

                                    // Floating Scroll-to-Bottom Button in Split View (always bottom-right regardless of RTL/LTR)
                                    val scrollBtnAccent = if (isGeminiBlueMode) GeminiAzureAccent else RoyalGold
                                    val scrollBtnContentColor = if (isGeminiBlueMode) androidx.compose.ui.graphics.Color.White else PharaonicMidnight
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = canScrollDown && (messages.isNotEmpty() || streamingMessage != null),
                                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                                        exit = fadeOut() + scaleOut(targetScale = 0.85f),
                                        modifier = Modifier
                                            .align(AbsoluteAlignment.BottomRight)
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        SmallFloatingActionButton(
                                            onClick = {
                                                haptics.performLightTap()
                                                autoFollowStream = true
                                                coroutineScope.launch {
                                                    val total = splitListState.layoutInfo.totalItemsCount
                                                    if (total > 0) {
                                                        try {
                                                            splitListState.animateScrollToItem((total - 1).coerceAtLeast(0))
                                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                                            throw e
                                                        } catch (_: Exception) {}
                                                    }
                                                }
                                            },
                                            shape = CircleShape,
                                            containerColor = scrollBtnAccent,
                                            contentColor = scrollBtnContentColor,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.45f), CircleShape)
                                                .testTag("scroll_to_bottom_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.scroll_to_bottom_desc)
                                            )
                                        }
                                    }
                                }

                                // 3. Interactive Rectangular Swipe Handle Hit-Zone (>= 48dp touch height, 0dp added visual gap)
                                var lastDragEdgeDetent by remember { mutableStateOf(0) }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset {
                                            val seamPx = (top3DHeight - 24.dp).coerceAtLeast(0.dp).roundToPx()
                                            androidx.compose.ui.unit.IntOffset(0, seamPx)
                                        }
                                        .fillMaxWidth(0.56f)
                                        .widthIn(max = 220.dp)
                                        .height(48.dp)
                                        .pointerInput(totalHeightPx, haptics) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    isDraggingSplitHandle = true
                                                    lastDragEdgeDetent = 0
                                                    if (manualTopFraction == null) {
                                                        manualTopFraction = defaultTopFraction
                                                    }
                                                    haptics.performSheetDragStart()
                                                },
                                                onDragEnd = {
                                                    isDraggingSplitHandle = false
                                                    lastDragEdgeDetent = 0
                                                    haptics.performSheetSnapDetent()
                                                },
                                                onDragCancel = {
                                                    isDraggingSplitHandle = false
                                                    lastDragEdgeDetent = 0
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val current = manualTopFraction ?: defaultTopFraction
                                                    val updated = (current + (dragAmount / totalHeightPx))
                                                        .coerceIn(0.16f, 0.72f)
                                                    val crossedMidpoint = (current < 0.40f && updated >= 0.40f) ||
                                                        (current >= 0.40f && updated < 0.40f)
                                                    val edgeZone = when {
                                                        updated <= 0.165f -> -1
                                                        updated >= 0.715f -> 1
                                                        else -> 0
                                                    }
                                                    if (crossedMidpoint) {
                                                        haptics.performSheetSnapDetent()
                                                    } else if (edgeZone != 0 && edgeZone != lastDragEdgeDetent) {
                                                        haptics.performToggleTick()
                                                    }
                                                    lastDragEdgeDetent = edgeZone
                                                    manualTopFraction = updated
                                                }
                                            )
                                        }
                                        .clickable {
                                            haptics.performSendPulse()
                                            val current = manualTopFraction ?: defaultTopFraction
                                            manualTopFraction = if (current > 0.42f) 0.22f else 0.64f
                                        }
                                        .testTag("split_sheet_drag_handle")
                                )
                            }
                        }
                    } else {
                        // =========================================================================
                        // FULL CHAT VIEW MODE: Full-Height Chat Stream + 3D Mode Toggle Floating Pill
                        // =========================================================================
                        Column(modifier = Modifier.fillMaxSize()) {

                            if (messages.isEmpty() && streamingMessage == null) {
                                // Signature Google Gemini Home Welcome Screen (fully scrollable on all screens)
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .testTag("home_welcome_scroll")
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    // Signature Blue-Tinted Gemini Liquid Glass Sparkle Orb
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    colors = listOf(
                                                        GeminiElectricBlue.copy(alpha = 0.62f),
                                                        GeminiAzureAccent.copy(alpha = 0.28f),
                                                        if (isLightMode) Color(0xFFE0ECFF) else Color(0xFF0B1C3D)
                                                    )
                                                )
                                            )
                                            .border(1.6.dp, GeminiAzureAccent.copy(alpha = 0.85f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Gemini",
                                            tint = if (isLightMode) GeminiElectricBlue else Color(0xFFBAE6FD),
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    // Gradient Gemini Greeting
                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) "أهلاً بك، يا صديقي" else "Hello, friend",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 26.sp,
                                        color = primaryText,
                                        textAlign = TextAlign.Center
                                    )

                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) "بم يمكنني مساعدتك اليوم؟" else "How can I help you today?",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 16.sp,
                                        color = secondaryText,
                                        textAlign = TextAlign.Center
                                    )

                                    Spacer(modifier = Modifier.height(22.dp))

                                    // Dense High-Contrast Gemini Suggestion Prompt Cards
                                    val customPrompts = if (appLanguage == AppLanguage.ARABIC) {
                                        appSelfDevConfig.customQuickPromptsAr
                                    } else {
                                        appSelfDevConfig.customQuickPromptsEn
                                    }
                                    val geminiPrompts = if (customPrompts.isNotEmpty()) {
                                        customPrompts.take(4).map { "✨" to it }
                                    } else if (appLanguage == AppLanguage.ARABIC) {
                                        listOf(
                                            Pair("💬", "ازيك عامل إيه؟"),
                                            Pair("🖼️", "وريني صورة حقيقية وموثقة لمعبد أبو سمبل"),
                                            Pair("🏛️", "حدثني عن أسرار رمسيس وأبو سمبل وتاريخ مصر"),
                                            Pair("📝", "ساعدني في كتابة فكرة أو رسالة احترافية")
                                        )
                                    } else {
                                        listOf(
                                            Pair("💬", "How are you doing today?"),
                                            Pair("🖼️", "Show me a verified photo of Abu Simbel Temple"),
                                            Pair("🏛️", "Tell me the secrets of King Rameses & Abu Simbel"),
                                            Pair("📝", "Help me draft a creative idea or message")
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        for ((emoji, promptText) in geminiPrompts) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .denseOptionCardSurface(
                                                        accentColor = GeminiAzureAccent,
                                                        isSelected = false,
                                                        shape = RoundedCornerShape(20.dp),
                                                        borderWidth = 1.15.dp
                                                    )
                                                    .clickable {
                                                        haptics.performLightTap()
                                                        viewModel.sendMessage(promptText)
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 13.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = emoji,
                                                        fontSize = 19.sp,
                                                        modifier = Modifier.padding(end = 12.dp)
                                                    )
                                                    Text(
                                                        text = promptText,
                                                        fontFamily = AmiriFontFamily,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = primaryText
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            } else {
                                val allDisplayedMessages = remember(messages, streamingMessage) {
                                    val streamMsg = streamingMessage
                                    val combined = if (
                                        streamMsg != null &&
                                        messages.none { it.id == streamMsg.id || "streaming_${it.id}" == streamMsg.id }
                                    ) {
                                        messages + streamMsg
                                    } else {
                                        messages
                                    }
                                    combined.distinctBy { it.id }
                                }

                                Box(modifier = Modifier.fillMaxSize()) {
                                    LazyColumn(
                                        state = fullListState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp)
                                            .testTag("full_chat_lazy_column"),
                                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (allDisplayedMessages.isNotEmpty()) {
                                            item(key = "conversation_history_top_header_full") {
                                                ConversationRoomHistoryTopBanner(
                                                    isArabic = appLanguage == AppLanguage.ARABIC,
                                                    messageCount = allDisplayedMessages.size,
                                                    onOpenHistory = {
                                                        haptics.performLightTap()
                                                        showChatHistoryDialog = true
                                                    }
                                                )
                                            }
                                        }
                                        items(allDisplayedMessages, key = { it.id }) { message ->
                                            val isBubbleSpeaking = isSpeaking && (
                                                speakingMessageId == message.id ||
                                                    (speakingMessageId == null && message.id == allDisplayedMessages.lastOrNull { it.sender == MessageSender.RAMSES }?.id)
                                                )
                                            ChatMessageBubble(
                                                message = message,
                                                appLanguage = appLanguage,
                                                isSpeaking = isBubbleSpeaking,
                                                isGuestNeedsOAuth = !isOAuthAuthorized && !message.isError && message.sender == MessageSender.RAMSES,
                                                isBookmarked = bookmarkedMessageIds.contains(message.id),
                                                onToggleBookmark = { viewModel.toggleBookmark(message) },
                                                onShareCardClick = { quote, persona ->
                                                    shareQuoteCard(quote, persona)
                                                },
                                                onShareGeneratedImageClick = { b64 ->
                                                    shareGeneratedImage(b64)
                                                },
                                                onSpeakClick = { textToSpeak ->
                                                    viewModel.toggleSpeakMessage(message.id, textToSpeak)
                                                },
                                                onSignInClick = {
                                                    triggerOneTapGoogleOAuth()
                                                },
                                                onRetryClick = {
                                                    val lastUserMessage = messages.findLast { it.sender == MessageSender.USER }
                                                    if (lastUserMessage != null) {
                                                        viewModel.sendMessage(lastUserMessage.text)
                                                    }
                                                },
                                                onDismissErrorClick = {
                                                    viewModel.deleteMessage(message.id)
                                                }
                                            )
                                        }

                                        if (isLoading && streamingMessage == null) {
                                            val thinkingAccent = if (isGeminiBlueMode) GeminiAzureAccent else RoyalGold
                                            item {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 12.dp),
                                                    horizontalArrangement = Arrangement.Start,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .denseOptionCardSurface(
                                                                accentColor = thinkingAccent,
                                                                isSelected = true,
                                                                shape = RoundedCornerShape(18.dp)
                                                            )
                                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(18.dp),
                                                                color = thinkingAccent,
                                                                strokeWidth = 2.dp
                                                            )
                                                            Spacer(modifier = Modifier.width(10.dp))
                                                            Text(
                                                                text = com.example.data.model.AppStrings.thinkingMessage(appLanguage, isSearchGroundingEnabled),
                                                                fontFamily = AmiriFontFamily,
                                                                fontSize = 14.sp,
                                                                color = thinkingAccent
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        item(key = "chat_bottom_anchor_full") {
                                            Spacer(modifier = Modifier.height(2.dp))
                                        }
                                    }

                                    // Floating Scroll-to-Bottom Button in Full Chat Mode (always bottom-right regardless of RTL/LTR)
                                    val fullScrollBtnAccent = if (isGeminiBlueMode) GeminiAzureAccent else RoyalGold
                                    val fullScrollBtnContentColor = if (isGeminiBlueMode) androidx.compose.ui.graphics.Color.White else PharaonicMidnight
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = canScrollDown && (messages.isNotEmpty() || streamingMessage != null),
                                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                                        exit = fadeOut() + scaleOut(targetScale = 0.85f),
                                        modifier = Modifier
                                            .align(AbsoluteAlignment.BottomRight)
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                    ) {
                                        SmallFloatingActionButton(
                                            onClick = {
                                                haptics.performLightTap()
                                                autoFollowStream = true
                                                coroutineScope.launch {
                                                    val total = fullListState.layoutInfo.totalItemsCount
                                                    if (total > 0) {
                                                        try {
                                                            fullListState.animateScrollToItem((total - 1).coerceAtLeast(0))
                                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                                            throw e
                                                        } catch (_: Exception) {}
                                                    }
                                                }
                                            },
                                            shape = CircleShape,
                                            containerColor = fullScrollBtnAccent,
                                            contentColor = fullScrollBtnContentColor,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.45f), CircleShape)
                                                .testTag("scroll_to_bottom_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.scroll_to_bottom_desc)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
                }
            }
            }

            // Full-Screen 3D Ancient Egyptian Relics Gallery Overlay (SceneView) - Above Drawer & Scaffold
            if (show3DArtifactsDialog) {
                Ramses3DArtifactDialog(
                    appLanguage = appLanguage,
                    onDismissRequest = { show3DArtifactsDialog = false },
                    onAskRamses = { prompt ->
                        viewModel.sendMessage(prompt)
                    }
                )
            }

            // Dedicated Full-Screen Chat History Overlay - Above Drawer & Scaffold
            if (showChatHistoryDialog) {
                ChatHistoryDialog(
                    sessions = sessions,
                    currentSessionId = currentSessionId,
                    appLanguage = appLanguage,
                    userProfile = userProfile,
                    isSyncingChatHistory = isSyncingChatHistory,
                    sessionSummaries = sessionSummaries,
                    matchedMessageHits = historyMessageHits,
                    onSearchQueryChange = { historySearchQuery = it },
                    onLoadSessionPreview = { sid, cb -> viewModel.loadSessionMessagesPreview(sid, cb) },
                    onTriggerSync = { viewModel.triggerCloudChatSync() },
                    onSelectSession = { sid -> viewModel.switchSession(sid) },
                    onRenameSession = { sid, title -> viewModel.renameSession(sid, title) },
                    onTogglePinSession = { sid -> viewModel.togglePinSession(sid) },
                    onExportCurrentSessionPdf = { exportCurrentChatPdf() },
                    onDeleteSession = { sid -> viewModel.deleteSession(sid) },
                    onClearAllChats = { viewModel.clearAllConversations() },
                    onNewChatClick = { viewModel.startNewSession() },
                    onDismiss = {
                        historySearchQuery = ""
                        showChatHistoryDialog = false
                    }
                )
            }

            // Dedicated Royal Bookmarks Dialog ("المحفوظات الملكية")
            if (showBookmarksDialog) {
                RoyalBookmarksDialog(
                    bookmarks = bookmarks,
                    appLanguage = appLanguage,
                    isSpeaking = isSpeaking,
                    onSpeakText = { textToSpeak -> viewModel.toggleSpeakMessage(null, textToSpeak) },
                    onShareQuoteCard = { quote, persona -> shareQuoteCard(quote, persona) },
                    onDeleteBookmark = { bookmarkId -> viewModel.deleteBookmark(bookmarkId) },
                    onDismiss = { showBookmarksDialog = false }
                )
            }

            // Interactive Pharaonic Quiz Mode Dialog ("مسابقة رمسيس التفاعلية")
            if (showQuizDialog) {
                PharaonicQuizDialog(
                    appLanguage = appLanguage,
                    onGenerateAiQuestions = { onDone ->
                        viewModel.generateAiQuizQuestions(onDone)
                    },
                    onAskRamsesMore = { askPrompt ->
                        viewModel.sendMessage(askPrompt)
                    },
                    onDismiss = { showQuizDialog = false }
                )
            }

            // Interactive Widgets Center (6 Live Widgets + Home Screen Pin)
            if (showWidgetsDialog) {
                InteractiveWidgetsDialog(
                    appLanguage = appLanguage,
                    userProfile = userProfile,
                    isOAuthAuthorized = isOAuthAuthorized,
                    selectedGem = selectedGem,
                    selectedModel = selectedModel,
                    isSearchGroundingEnabled = isSearchGroundingEnabled,
                    is3DViewMode = is3DViewMode,
                    onDismiss = { showWidgetsDialog = false },
                    onGoogleOAuthConnect = { triggerOneTapGoogleOAuth() },
                    onSendQuickPrompt = { prompt -> viewModel.sendMessage(prompt) },
                    onSpeakWisdom = { wisdomText -> viewModel.speakMessage(wisdomText) },
                    onSelectGem = { gem -> viewModel.selectGem(gem) },
                    onSelectModel = { model -> viewModel.selectModel(model) },
                    onToggleSearchGrounding = { viewModel.toggleSearchGrounding() },
                    onToggle3DViewMode = { viewModel.toggle3DViewMode() },
                    onStartLiveCall = {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) {
                            viewModel.startGeminiLiveCall()
                        } else {
                            geminiLivePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onStartVoiceTyping = {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) {
                            viewModel.startVoiceTyping()
                        } else {
                            voiceTypingPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onOpen3DArtifacts = { show3DArtifactsDialog = true },
                    onOpenRagDialog = { showRagDialog = true },
                    onTriggerDeepResearch = {
                        viewModel.setDeepResearchMode(true)
                        Toast.makeText(
                            context,
                            if (appLanguage == AppLanguage.ARABIC) "وضع البحث العميق نشط — اكتب سؤالك الآن" else "Deep Research enabled — enter your prompt",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            // Full-Screen Full-Duplex Gemini Live Voice Overlay - Above Drawer & Scaffold
            if (isGeminiLiveActive) {
                val liveSpeech = liveModelSpeechTranscript.takeIf { it.isNotBlank() }
                    ?: streamingMessage?.text?.takeIf { it.isNotBlank() }
                    ?: messages.lastOrNull { it.sender == com.example.data.model.MessageSender.RAMSES }?.text
                    ?: ""

                GeminiLiveVoiceScreen(
                    voiceCallState = voiceCallState,
                    lastTranscript = currentVoiceTranscript,
                    lastRamsesSpeech = liveSpeech,
                    rmsDb = liveRmsDb,
                    appLanguage = appLanguage,
                    voiceGender = voiceGender,
                    onToggleVoiceGender = { viewModel.toggleVoiceGender() },
                    rigConfig = avatarRigConfig,
                    selectedGem = selectedGem,
                    isNativeLiveConnected = liveConnectionStatus == GeminiLiveWebSocketClient.LiveConnectionStatus.CONNECTED,
                    isConnectingLive = liveConnectionStatus == GeminiLiveWebSocketClient.LiveConnectionStatus.CONNECTING,
                    isMicMuted = isLiveMicMuted,
                    isSpeakerMuted = isLiveSpeakerMuted,
                    isSpeechPaused = isLiveSpeechPaused,
                    onToggleMicMute = { viewModel.toggleLiveMicMute() },
                    onToggleSpeakerMute = { viewModel.toggleLiveSpeakerMute() },
                    onToggleLanguage = { viewModel.toggleLanguage() },
                    onStartListening = { viewModel.startListeningForGeminiLive() },
                    onStopListening = { viewModel.stopListeningForGeminiLive() },
                    onStopSpeaking = { viewModel.stopSpeaking() },
                    onSpeakOrResume = { viewModel.speakOrResumeLiveReply() },
                    onPauseSpeaking = { viewModel.pauseLiveSpeaking() },
                    onQuickPromptClick = { prompt -> viewModel.sendLiveVoicePrompt(prompt) },
                    onEndCall = { viewModel.endGeminiLiveCall() }
                )
            }

            // Personal Google AI Studio Key (1.5M tokens/day) + Optional Cloud Sync Dialog
            if (showAuthDialog) {
                AuthSignInDialog(
                    userProfile = userProfile,
                    isOAuthAuthorized = isOAuthAuthorized,
                    savedGeminiApiKey = customGeminiApiKey,
                    appLanguage = appLanguage,
                    onSaveGeminiApiKey = { raw -> viewModel.saveCustomGeminiApiKey(raw) },
                    onClearGeminiApiKey = { viewModel.clearCustomGeminiApiKey() },
                    onSignInWithGoogle = { email, name ->
                        viewModel.signInWithGoogle(email, name)
                    },
                    onSignInWithApple = { email, name ->
                        viewModel.signInWithApple(email, name)
                    },
                    isSigningIn = isGoogleSigningIn,
                    authErrorMessage = googleSignInError,
                    onSignOut = {
                        googleSignInError = null
                        viewModel.signOut()
                    },
                    onDismiss = {
                        googleSignInError = null
                        showAuthDialog = false
                    },
                    onGoogleSignInClick = {
                        if (isGoogleSigningIn) return@AuthSignInDialog
                        val act = context.findActivity()
                        if (act == null) {
                            val err = if (appLanguage == AppLanguage.ARABIC) {
                                "تعذر العثور على نافذة التطبيق لتسجيل الدخول عبر Google"
                            } else {
                                "Unable to resolve host Activity for Google Sign-In"
                            }
                            googleSignInError = err
                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        } else {
                            isGoogleSigningIn = true
                            googleSignInError = null
                            viewModel.launchGoogleSignIn(
                                activity = act,
                                onComplete = { success, errorMsg ->
                                    isGoogleSigningIn = false
                                    if (success) {
                                        googleSignInError = null
                                        Toast.makeText(
                                            context,
                                            if (appLanguage == AppLanguage.ARABIC) {
                                                "تم تسجيل الدخول لحفظ ومزامنة المحادثات بنجاح"
                                            } else {
                                                "Signed in with Google for cloud history sync"
                                            },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else if (errorMsg != null) {
                                        googleSignInError = errorMsg
                                        Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }
                    },
                    onAuthorizeOAuthClick = {},
                    onUpdateLocalProfile = { name, uri ->
                        viewModel.updateLocalUserProfile(name, uri)
                    }
                )
            }

            // RAG Knowledge Dialog
            if (showRagDialog) {
                RagKnowledgeDialog(
                    documents = ragDocuments,
                    onAddDocument = { title, content, cat ->
                        viewModel.addRagDocument(title, content, cat)
                    },
                    onToggleDocument = { doc ->
                        viewModel.toggleRagDocument(doc)
                    },
                    onDeleteDocument = { id ->
                        viewModel.deleteRagDocument(id)
                    },
                    onDismiss = { showRagDialog = false },
                    pipelineState = fileSearchPipelineState,
                    linkedInstance = linkedSearchInstance,
                    searchConfig = searchInstanceConfig,
                    onUploadPdfUris = { uris ->
                        viewModel.uploadPdfBooksToCloudAndLink(uris) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSaveSearchConfig = { updatedCfg ->
                        viewModel.updateSearchInstanceConfig(updatedCfg)
                    },
                    cloudRagBooks = cloudRagBooks,
                    cloudRagFolders = cloudRagFolders,
                    cloudRagSyncState = cloudRagSyncState,
                    isUserSignedIn = userProfile.isSignedIn,
                    onSignInClick = {
                        showRagDialog = false
                        showAuthDialog = true
                    },
                    onSyncFiveBooksClick = {
                        viewModel.syncFiveBooksToCloudFirebase()
                    },
                    onConvertPdfUrisToCloud = { uris ->
                        viewModel.convertAndUploadPdfsToCloudFirebase(uris) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    onLoadFolderChunks = { folderId, callback ->
                        viewModel.loadChunksForFolderPreview(folderId, callback)
                    },
                    onExportBackupUri = { targetUri ->
                        viewModel.exportBooksBackupToUri(targetUri) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    onDeleteCloudBook = { bookId ->
                        viewModel.deleteCloudBook(bookId) { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            // In-App Self-Development & Token Studio Dialog
            if (showDevStudioDialog) {
                AppDevStudioDialog(
                    currentConfig = appSelfDevConfig,
                    savedGithubToken = savedGithubToken,
                    hasAiCredentials = isOAuthAuthorized,
                    status = devStudioStatus,
                    appLanguage = appLanguage,
                    onAnalyzeIssuesWithTokens = { issues ->
                        viewModel.analyzeIssuesWithTokens(issues)
                    },
                    onApplyLiveConfig = { updatedCfg ->
                        viewModel.applyLiveSelfDevConfig(updatedCfg)
                    },
                    onResetLiveConfig = {
                        viewModel.resetSelfDevConfig()
                    },
                    onSaveGithubSettings = { repo, branch, workflow, token ->
                        viewModel.saveGithubSettings(repo, branch, workflow, token)
                    },
                    onPublishPatchToGithub = { issuesText, patchContent, diagnosis, triggerBuild ->
                        viewModel.pushSelfDevUpdateToGitHub(
                            issuesText = issuesText,
                            patchContent = patchContent,
                            diagnosis = diagnosis,
                            triggerBuild = triggerBuild
                        )
                    },
                    onDismiss = { showDevStudioDialog = false }
                )
            }

            // Opaque-Frosted Liquid Glass Model Selector Dialog (Zero bleed-through)
            if (showModelSelectorDialog) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showModelSelectorDialog = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    ApplyFrostedDialogWindowBlur(blurRadiusPx = 42, dimAmount = 0.80f)
                    val modalAccent = if (isGeminiBlueMode) GeminiAzureAccent else RoyalGold
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .frostedModalSurface(
                                shape = RoundedCornerShape(28.dp),
                                tintColor = modalAccent,
                                borderWidth = 1.4.dp,
                                shadowElevation = 24.dp
                            )
                            .testTag("model_selector_dialog_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(modalAccent.copy(alpha = 0.22f))
                                            .border(1.dp, modalAccent.copy(alpha = 0.6f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = modalAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) "اختيار نموذج Gemini" else "Select Gemini Model",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = primaryText
                                    )
                                }
                                IconButton(
                                    onClick = { showModelSelectorDialog = false },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = primaryText
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Option 1: Gemini 4 Hydrogen (Flagship Gen-4)
                            val isHydrogen4 = selectedModel == "gemini-4-hydrogen"
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = EgyptianCyan,
                                        isSelected = isHydrogen4,
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = if (isHydrogen4) 1.6.dp else 1.0.dp
                                    )
                                    .clickable {
                                        haptics.performToggleTick()
                                        viewModel.selectModel("gemini-4-hydrogen")
                                        showModelSelectorDialog = false
                                    }
                                    .padding(16.dp)
                                    .testTag("model_option_4_hydrogen")
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Gemini 4 Hydrogen",
                                            fontFamily = CinzelFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = primaryText
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(EgyptianCyan.copy(alpha = 0.22f))
                                                .border(0.8.dp, EgyptianCyan.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (appLanguage == AppLanguage.ARABIC) "الجيل الرابع • فائق" else "Gen 4 • Flagship",
                                                fontFamily = AmiriFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp,
                                                color = if (isLightMode) Color(0xFF0E7490) else Color(0xFFA5F3FC)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) "نموذج الجيل الرابع المتطور لتحليل النصوص، الصور، البحث العميق، والاستدلال السريع." else "Next-generation flagship model for deep reasoning, multimodal vision & fast synthesis.",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 12.5.sp,
                                        color = secondaryText,
                                        lineHeight = 18.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Option 2: Gemini 3.1 Flash Lite
                            val isFastFlash = selectedModel != "gemini-3.8-flash" && selectedModel != "gemini-4-hydrogen"
                            val flashBadgeColor = GeminiElectricBlue
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = flashBadgeColor,
                                        isSelected = isFastFlash,
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = if (isFastFlash) 1.6.dp else 1.0.dp
                                    )
                                    .clickable {
                                        haptics.performToggleTick()
                                        viewModel.selectModel("gemini-3.1-flash-lite")
                                        showModelSelectorDialog = false
                                    }
                                    .padding(16.dp)
                                    .testTag("model_option_31_flash_lite")
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Gemini 3.1 Flash Lite",
                                            fontFamily = CinzelFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = primaryText
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(flashBadgeColor.copy(alpha = 0.24f))
                                                .border(0.8.dp, GeminiAzureAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (appLanguage == AppLanguage.ARABIC) "موصى به • فائق السرعة" else "Recommended • Ultra Fast",
                                                fontFamily = AmiriFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp,
                                                color = if (isLightMode) Color(0xFF1E40AF) else Color(0xFFBAE6FD)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) "أسرع استجابة لحظية للمحادثات اليومية والبرمجة والمكالمات الصوتية المباشرة." else "Fastest sub-second responses for daily chats, coding, and live stream voice calls.",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 12.5.sp,
                                        color = secondaryText,
                                        lineHeight = 18.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Option 2: Gemini 3.8 Flash
                            val is38Flash = selectedModel == "gemini-3.8-flash"
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = RoyalGold,
                                        isSelected = is38Flash,
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = if (is38Flash) 1.6.dp else 1.0.dp
                                    )
                                    .clickable {
                                        haptics.performToggleTick()
                                        viewModel.selectModel("gemini-3.8-flash")
                                        showModelSelectorDialog = false
                                    }
                                    .padding(16.dp)
                                    .testTag("model_option_38_flash")
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Gemini 3.8 Flash",
                                            fontFamily = CinzelFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = primaryText
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(RoyalGold.copy(alpha = 0.22f))
                                                .border(0.8.dp, RoyalGold.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (appLanguage == AppLanguage.ARABIC) "تفكير عميق • Firebase AI" else "Deep Reasoning • Firebase AI",
                                                fontFamily = AmiriFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp,
                                                color = if (isLightMode) Color(0xFF92400E) else Color(0xFFFDE68A)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (appLanguage == AppLanguage.ARABIC) "الأفضل في التحليل التاريخي العميق، فهرسة كتب الـ RAG السحابية، والبحوث المفصلة." else "Best for deep Egyptology synthesis, Cloud Firebase RAG analysis, and detailed research.",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 12.5.sp,
                                        color = secondaryText,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Opaque-Frosted Plus (+) Quick Action Sheet: Deep Research, Image Attachment & PDF-to-RAG Upload
            if (showPlusMenuDialog) {
                val isArabicLang = appLanguage == AppLanguage.ARABIC
                val modalAccent = if (isGeminiBlueMode) GeminiAzureAccent else RoyalGold
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showPlusMenuDialog = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    ApplyFrostedDialogWindowBlur(blurRadiusPx = 42, dimAmount = 0.80f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .frostedModalSurface(
                                shape = RoundedCornerShape(28.dp),
                                tintColor = modalAccent,
                                borderWidth = 1.4.dp,
                                shadowElevation = 24.dp
                            )
                            .testTag("plus_action_menu")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isArabicLang) R.string.plus_menu_title_ar else R.string.plus_menu_title_en
                                    ),
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = primaryText
                                )
                                IconButton(
                                    onClick = { showPlusMenuDialog = false },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = if (isArabicLang) "إغلاق" else "Close",
                                        tint = primaryText
                                    )
                                }
                            }

                            // 1. Deep Research Option (Dense High-Contrast Cobalt/Cyan)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 58.dp)
                                    .denseOptionCardSurface(
                                        accentColor = GeminiElectricBlue,
                                        isSelected = isDeepResearchMode,
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = if (isDeepResearchMode) 1.6.dp else 1.2.dp
                                    )
                                    .clickable {
                                        haptics.performSendPulse()
                                        viewModel.toggleDeepResearchMode()
                                        showPlusMenuDialog = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                                    .testTag("plus_deep_research_option")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(GeminiElectricBlue.copy(alpha = 0.28f))
                                            .border(1.dp, GeminiAzureAccent.copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TravelExplore,
                                            contentDescription = null,
                                            tint = GeminiAzureAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(
                                                if (isArabicLang) R.string.plus_deep_research_title_ar else R.string.plus_deep_research_title_en
                                            ),
                                            fontFamily = AmiriFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = primaryText
                                        )
                                        Text(
                                            text = stringResource(
                                                if (isArabicLang) R.string.plus_deep_research_desc_ar else R.string.plus_deep_research_desc_en
                                            ),
                                            fontFamily = AmiriFontFamily,
                                            fontSize = 11.5.sp,
                                            color = secondaryText,
                                            lineHeight = 16.sp
                                        )
                                    }
                                    if (isDeepResearchMode) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = GeminiAzureAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }

                            // 2. Attach Image Option (Dense High-Contrast Royal Gold)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .denseOptionCardSurface(
                                        accentColor = RoyalGold,
                                        isSelected = true,
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = 1.2.dp
                                    )
                                    .clickable {
                                        haptics.performLightTap()
                                        showPlusMenuDialog = false
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                                    .testTag("plus_attach_image_option")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(RoyalGold.copy(alpha = 0.24f))
                                            .border(1.dp, RoyalGold.copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Image,
                                            contentDescription = null,
                                            tint = accentGold,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            if (isArabicLang) R.string.plus_attach_image_title_ar else R.string.plus_attach_image_title_en
                                        ),
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = primaryText
                                    )
                                }
                            }

                            // 3. Upload PDF & Convert to RAG Option (Dense High-Contrast Emerald)
                            val emeraldAccent = Color(0xFF10B981)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .denseOptionCardSurface(
                                        accentColor = emeraldAccent,
                                        isSelected = true,
                                        shape = RoundedCornerShape(18.dp),
                                        borderWidth = 1.2.dp
                                    )
                                    .clickable {
                                        haptics.performLightTap()
                                        showPlusMenuDialog = false
                                        plusPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                    }
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                                    .testTag("plus_upload_pdf_rag_option")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(emeraldAccent.copy(alpha = 0.24f))
                                            .border(1.dp, Color(0xFF34D399).copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PictureAsPdf,
                                            contentDescription = null,
                                            tint = Color(0xFF34D399),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(
                                            if (isArabicLang) R.string.plus_upload_pdf_title_ar else R.string.plus_upload_pdf_title_en
                                        ),
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = primaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic Island Frosted Liquid Glass In-App Notification Banner
            AnimatedVisibility(
                visible = inAppNotification != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(animationSpec = tween(200)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
            ) {
                val banner = inAppNotification
                if (banner != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .frostedModalSurface(
                                shape = RoundedCornerShape(26.dp),
                                tintColor = if (banner.isAccentGold) RoyalGold else GeminiAzureAccent,
                                borderWidth = 1.3.dp,
                                shadowElevation = 14.dp
                            )
                            .clickable { viewModel.dismissInAppNotification() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("in_app_notification_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (banner.isAccentGold) RoyalGold.copy(alpha = 0.22f)
                                    else EgyptianCyan.copy(alpha = 0.20f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (banner.isAccentGold) accentGold else accentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = banner.title,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = banner.message,
                                fontFamily = AmiriFontFamily,
                                fontSize = 11.5.sp,
                                color = secondaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dismissInAppNotification() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notification",
                                tint = secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Full-Screen Pure Black Opening Splash: Raised App Icon + "Developed by Ahmed Tarck" Emblem
            AnimatedVisibility(
                visible = showOpeningSplash,
                enter = fadeIn(animationSpec = tween(150)),
                exit = fadeOut(animationSpec = tween(320))
            ) {
                OpeningSplashContent()
            }
        }
    }
}

@Composable
fun OpeningSplashContent() {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("opening_logo_splash")
    ) {
        val adaptiveIconSize = (maxHeight * 0.32f).coerceIn(150.dp, 252.dp)
        val adaptiveCreditMaxWidth = (maxWidth * 0.78f).coerceIn(180.dp, 310.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Smaller top weight than bottom weight raises the app icon cleanly above vertical center
            Spacer(modifier = Modifier.weight(0.52f))

            Image(
                painter = painterResource(id = R.drawable.ramses_user_photo),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(adaptiveIconSize)
                    .clip(RoundedCornerShape(36.dp))
                    .testTag("opening_app_icon"),
                contentScale = ContentScale.Fit
            )

            Spacer(modifier = Modifier.height(26.dp))

            Image(
                painter = painterResource(id = R.drawable.developed_by_ahmed_tarck),
                contentDescription = stringResource(R.string.developed_by_credit_desc),
                modifier = Modifier
                    .width(adaptiveCreditMaxWidth)
                    .testTag("opening_developer_credit"),
                contentScale = ContentScale.Fit
            )

            Spacer(modifier = Modifier.weight(1.0f))
        }
    }
}

@Composable
private fun ConversationRoomHistoryTopBanner(
    isArabic: Boolean,
    messageCount: Int,
    onOpenHistory: () -> Unit
) {
    val accentGold = LiquidGlassPalette.accentGold()
    val secondaryText = LiquidGlassPalette.secondaryText()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(accentGold.copy(alpha = 0.08f))
                .border(0.8.dp, accentGold.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenHistory)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("conversation_history_top_header"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = accentGold,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isArabic) {
                    "محفوظة في السجل ($messageCount) • مرّر أو افتح الأرشيف"
                } else {
                    "Saved in History ($messageCount) • Scroll or open archive"
                },
                fontFamily = AmiriFontFamily,
                fontSize = 11.5.sp,
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}


