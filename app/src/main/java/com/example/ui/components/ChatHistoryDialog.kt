package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.ChatSessionSummary
import com.example.data.model.MessageSender
import com.example.data.model.RoomMessageSearchHit
import com.example.data.model.UserProfile
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.LocalLiquidGlassLightMode
import com.example.ui.theme.RoyalGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatHistoryDialog(
    sessions: List<ChatSession>,
    currentSessionId: String,
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    userProfile: UserProfile? = null,
    isSyncingChatHistory: Boolean = false,
    sessionSummaries: Map<String, ChatSessionSummary> = emptyMap(),
    matchedMessageHits: Map<String, RoomMessageSearchHit> = emptyMap(),
    onSearchQueryChange: (String) -> Unit = {},
    onLoadSessionPreview: (String, (List<ChatMessage>) -> Unit) -> Unit = { _, cb -> cb(emptyList()) },
    onTriggerSync: () -> Unit = {},
    onSelectSession: (String) -> Unit,
    onRenameSession: (String, String) -> Unit = { _, _ -> },
    onTogglePinSession: (String) -> Unit = {},
    onExportCurrentSessionPdf: (() -> Unit)? = null,
    onDeleteSession: (String) -> Unit,
    onClearAllChats: () -> Unit,
    onNewChatClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val isArabic = appLanguage == AppLanguage.ARABIC
    var searchQuery by remember { mutableStateOf("") }
    var editingSessionId by remember { mutableStateOf<String?>(null) }
    var editingTitleText by remember { mutableStateOf("") }
    var confirmClearAll by remember { mutableStateOf(false) }
    var expandedSessionIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loadedPreviews by remember { mutableStateOf<Map<String, List<ChatMessage>>>(emptyMap()) }
    var loadingPreviewIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val isLightMode = LocalLiquidGlassLightMode.current
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()
    val accentCyan = LiquidGlassPalette.accentCyan()
    val accentSapphire = LiquidGlassPalette.accentSapphire()

    BackHandler(onBack = onDismiss)

    val filteredSessions = remember(sessions, searchQuery, matchedMessageHits) {
        val unique = sessions.distinctBy { it.id }
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            unique
        } else {
            unique.filter { session ->
                session.title.contains(q, ignoreCase = true) ||
                    matchedMessageHits.containsKey(session.id)
            }
        }
    }

    val groupedHistory = remember(filteredSessions, appLanguage) {
        val now = System.currentTimeMillis()
        val oneDay = 24 * 60 * 60 * 1000L
        val pinnedHeader = if (isArabic) "📌 المحادثات المثبتة" else "📌 Pinned"
        val todayHeader = if (isArabic) "اليوم" else "Today"
        val yesterdayHeader = if (isArabic) "أمس" else "Yesterday"
        val last7DaysHeader = if (isArabic) "آخر 7 أيام" else "Previous 7 Days"
        val olderHeader = if (isArabic) "المحادثات الأقدم" else "Older Conversations"

        val map = linkedMapOf<String, MutableList<ChatSession>>(
            pinnedHeader to mutableListOf(),
            todayHeader to mutableListOf(),
            yesterdayHeader to mutableListOf(),
            last7DaysHeader to mutableListOf(),
            olderHeader to mutableListOf()
        )

        for (session in filteredSessions) {
            if (session.isPinned) {
                map[pinnedHeader]?.add(session)
            } else {
                val diff = now - session.updatedAt
                when {
                    diff < oneDay -> map[todayHeader]?.add(session)
                    diff < 2 * oneDay -> map[yesterdayHeader]?.add(session)
                    diff < 7 * oneDay -> map[last7DaysHeader]?.add(session)
                    else -> map[olderHeader]?.add(session)
                }
            }
        }
        map.filterValues { it.isNotEmpty() }
    }

    val dateFormatter = remember(isArabic) {
        SimpleDateFormat(
            "yyyy/MM/dd • hh:mm a",
            if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.US
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chat_history_dialog"),
        color = Color.Transparent,
        contentColor = primaryText
    ) {
        LiquidGlassBackground(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 700.dp)
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // 1. Top Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .liquidGlassSurface(
                                    shape = CircleShape,
                                    tintColor = RoyalGold,
                                    topAlpha = 0.28f,
                                    bottomAlpha = 0.14f,
                                    elevated = true
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = accentGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isArabic) "سجل المحادثات الملكي" else "Royal Chat History",
                                    fontFamily = if (isArabic) AmiriFontFamily else CinzelFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = accentGold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(10.dp),
                                            tintColor = RoyalGold,
                                            topAlpha = 0.24f,
                                            bottomAlpha = 0.12f
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${sessions.distinctBy { it.id }.size}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accentGold
                                    )
                                }
                            }
                            Text(
                                text = if (isArabic) "تصفّح وابحث في جميع محادثاتك المحفوظة على حسابك" else "Browse and search all conversations saved to your account",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .liquidGlassSurface(
                                shape = CircleShape,
                                tintColor = Color(0xFFF3F4F6),
                                topAlpha = 0.24f,
                                bottomAlpha = 0.12f,
                                elevated = true
                            )
                            .testTag("chat_history_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق سجل المحادثات" else "Close Chat History",
                            tint = primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Google Account Cloud Sync Status Card
                val isGoogleAuth = userProfile?.isSignedIn == true && !userProfile.email.isNullOrBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            tintColor = if (isGoogleAuth) RoyalGold else Color(0xFFF3F4F6),
                            topAlpha = 0.22f,
                            bottomAlpha = 0.10f
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isGoogleAuth) Icons.Default.CloudDone else Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = if (isGoogleAuth) accentGold else accentSapphire,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isGoogleAuth) {
                                    if (isArabic) "محفوظة سحابياً على حساب Google" else "Saved to Google Account"
                                } else {
                                    if (isArabic) "مزامنة سحابية لحفظ المحادثات" else "Cloud Sync Chat History"
                                },
                                fontFamily = if (isArabic) AmiriFontFamily else CinzelFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentGold
                            )
                            Text(
                                text = if (isGoogleAuth) {
                                    userProfile?.email ?: ""
                                } else {
                                    if (isArabic) "سجل الدخول بحساب Google لحفظ محادثاتك واسترجاعها عند تغيير الأكونت" else "Sign in with Google to auto-sync and restore across accounts"
                                },
                                fontSize = 11.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isGoogleAuth) {
                        IconButton(
                            onClick = onTriggerSync,
                            enabled = !isSyncingChatHistory,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(RoyalGold.copy(alpha = 0.22f))
                        ) {
                            if (isSyncingChatHistory) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = accentGold,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = if (isArabic) "مزامنة الآن" else "Sync Now",
                                    tint = accentGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. Search Input + Quick Actions Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                tintColor = Color(0xFFF3F4F6),
                                topAlpha = 0.18f,
                                bottomAlpha = 0.08f
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = if (isArabic) "ابحث في سجل المحادثات..." else "Search chat history...",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 13.sp,
                                        color = secondaryText.copy(alpha = 0.7f)
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { next ->
                                        searchQuery = next
                                        onSearchQueryChange(next)
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 14.sp,
                                        color = primaryText
                                    ),
                                    cursorBrush = SolidColor(accentGold),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chat_history_search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        onSearchQueryChange("")
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = secondaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // + New Chat quick action pill
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                tintColor = Color(0xFFF3F4F6),
                                topAlpha = 0.28f,
                                bottomAlpha = 0.14f,
                                elevated = true
                            )
                            .clickable {
                                onNewChatClick()
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("chat_history_new_chat_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AddComment,
                                contentDescription = null,
                                tint = accentSapphire,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "جديدة" else "New",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = primaryText
                            )
                        }
                    }
                }

                // Export Active Chat PDF & Clear all actions row
                if (sessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (confirmClearAll) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x26DC2626))
                                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isArabic) "هل تريد مسح جميع المحادثات نهائياً؟" else "Delete all chat history permanently?",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = if (isLightMode) Color(0xFFB91C1C) else Color(0xFFFCA5A5),
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFDC2626))
                                        .clickable {
                                            confirmClearAll = false
                                            onClearAllChats()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("chat_history_confirm_clear_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "نعم، مسح الكل" else "Clear All",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color.White
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(LiquidGlassPalette.softChipBackground())
                                        .clickable { confirmClearAll = false }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "إلغاء" else "Cancel",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 12.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onExportCurrentSessionPdf != null) {
                                Row(
                                    modifier = Modifier
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(12.dp),
                                            tintColor = accentCyan,
                                            topAlpha = 0.20f,
                                            bottomAlpha = 0.10f
                                        )
                                        .clickable { onExportCurrentSessionPdf() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("chat_history_export_pdf_button"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = accentCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isArabic) "تصدير الحالية PDF" else "Export Active PDF",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = accentCyan
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { confirmClearAll = true }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("chat_history_clear_all_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = secondaryText.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isArabic) "مسح السجل بالكامل" else "Clear all history",
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 12.sp,
                                    color = secondaryText.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 3. Scrollable Categorized Chat History List
                if (groupedHistory.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = accentGold.copy(alpha = 0.5f),
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    if (isArabic) "لا توجد محادثات مطابقة لبحثك" else "No chats match your search"
                                } else {
                                    if (isArabic) "لا توجد محادثات محفوظة في السجل بعد" else "No saved conversations yet"
                                },
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = primaryText,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isArabic) "ابدأ محادثة جديدة وستظهر جميع حواراتك مرتبة هنا." else "Start a new chat and all your conversations will be organized here.",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = secondaryText,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                            .testTag("chat_history_list"),
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupedHistory.forEach { (groupHeader, groupItems) ->
                            item(key = "full_history_group_$groupHeader") {
                                Text(
                                    text = "$groupHeader (${groupItems.size})",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = accentGold,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                                )
                            }

                            items(groupItems, key = { "full_history_item_${it.id}" }) { session ->
                                val isCurrent = session.id == currentSessionId
                                val isEditing = editingSessionId == session.id
                                val isExpanded = expandedSessionIds.contains(session.id)
                                val summary = sessionSummaries[session.id]
                                val messageHit = if (searchQuery.isNotBlank()) matchedMessageHits[session.id] else null
                                val formattedDate = remember(session.updatedAt, isArabic) {
                                    runCatching { dateFormatter.format(Date(session.updatedAt)) }.getOrDefault("")
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(18.dp),
                                            tintColor = when {
                                                isCurrent -> RoyalGold
                                                else -> Color(0xFFF3F4F6)
                                            },
                                            topAlpha = if (isCurrent || session.isPinned) 0.24f else 0.14f,
                                            bottomAlpha = if (isCurrent || session.isPinned) 0.12f else 0.07f,
                                            elevated = isCurrent || session.isPinned
                                        )
                                        .clickable(enabled = !isEditing) {
                                            onSelectSession(session.id)
                                            onDismiss()
                                        }
                                        .testTag("history_dialog_session_${session.id}")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ChatBubbleOutline,
                                                    contentDescription = null,
                                                    tint = if (isCurrent) accentGold else accentSapphire,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))

                                                if (isEditing) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(LiquidGlassPalette.softChipBackground())
                                                            .border(1.dp, accentGold, RoundedCornerShape(10.dp))
                                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        BasicTextField(
                                                            value = editingTitleText,
                                                            onValueChange = { editingTitleText = it },
                                                            singleLine = true,
                                                            textStyle = TextStyle(
                                                                fontFamily = AmiriFontFamily,
                                                                fontSize = 14.sp,
                                                                color = primaryText
                                                            ),
                                                            cursorBrush = SolidColor(accentGold),
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                    }
                                                } else {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            if (session.isPinned) {
                                                                Text(
                                                                    text = "📌 ",
                                                                    fontSize = 12.sp
                                                                )
                                                            }
                                                            Text(
                                                                text = session.title,
                                                                fontFamily = AmiriFontFamily,
                                                                fontWeight = if (isCurrent || session.isPinned) FontWeight.Bold else FontWeight.Medium,
                                                                fontSize = 14.sp,
                                                                color = primaryText,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f, fill = false)
                                                            )
                                                            if (isCurrent) {
                                                                Spacer(modifier = Modifier.width(6.dp))
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .background(RoyalGold.copy(alpha = 0.22f))
                                                                        .border(0.8.dp, accentGold.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                                ) {
                                                                    Text(
                                                                        text = if (isArabic) "الحالية" else "Active",
                                                                        fontFamily = AmiriFontFamily,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = accentGold
                                                                    )
                                                                }
                                                            }
                                                        }

                                                        val previewLine = when {
                                                            messageHit != null && messageHit.text.isNotBlank() ->
                                                                "🔍 ${messageHit.text.trim()}"
                                                            !summary?.lastMessageText.isNullOrBlank() ->
                                                                summary!!.lastMessageText!!.trim()
                                                            else -> null
                                                        }
                                                        if (previewLine != null) {
                                                            Spacer(modifier = Modifier.height(2.dp))
                                                            Text(
                                                                text = previewLine,
                                                                fontFamily = AmiriFontFamily,
                                                                fontSize = 12.sp,
                                                                color = if (messageHit != null) accentCyan else secondaryText.copy(alpha = 0.9f),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }

                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            if (formattedDate.isNotEmpty()) {
                                                                Text(
                                                                    text = formattedDate,
                                                                    fontSize = 11.sp,
                                                                    color = secondaryText.copy(alpha = 0.8f)
                                                                )
                                                            }
                                                            val msgCount = summary?.messageCount ?: 0
                                                            if (msgCount > 0) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .background(accentGold.copy(alpha = 0.14f))
                                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                                ) {
                                                                    Text(
                                                                        text = if (isArabic) "$msgCount رسائل" else "$msgCount msgs",
                                                                        fontFamily = AmiriFontFamily,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = accentGold
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if ((summary?.messageCount ?: 0) > 0 && !isEditing) {
                                                    IconButton(
                                                        onClick = {
                                                            if (isExpanded) {
                                                                expandedSessionIds = expandedSessionIds - session.id
                                                            } else {
                                                                expandedSessionIds = expandedSessionIds + session.id
                                                                if (!loadedPreviews.containsKey(session.id)) {
                                                                    loadingPreviewIds = loadingPreviewIds + session.id
                                                                    onLoadSessionPreview(session.id) { msgs ->
                                                                        loadedPreviews = loadedPreviews + (session.id to msgs)
                                                                        loadingPreviewIds = loadingPreviewIds - session.id
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .testTag("history_preview_toggle_${session.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                            contentDescription = if (isExpanded) {
                                                                if (isArabic) "إخفاء المعاينة" else "Hide preview"
                                                            } else {
                                                                if (isArabic) "معاينة الرسائل" else "Preview messages"
                                                            },
                                                            tint = accentCyan,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { onTogglePinSession(session.id) },
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .testTag("history_pin_button_${session.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PushPin,
                                                        contentDescription = if (session.isPinned) {
                                                            if (isArabic) "إلغاء تثبيت المحادثة" else "Unpin chat"
                                                        } else {
                                                            if (isArabic) "تثبيت المحادثة" else "Pin chat"
                                                        },
                                                        tint = if (session.isPinned) accentGold else secondaryText.copy(alpha = 0.55f),
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }

                                                if (isEditing) {
                                                    IconButton(
                                                        onClick = {
                                                            if (editingTitleText.isNotBlank()) {
                                                                onRenameSession(session.id, editingTitleText.trim())
                                                            }
                                                            editingSessionId = null
                                                        },
                                                        modifier = Modifier.size(40.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = "Save title",
                                                            tint = accentGold,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                } else {
                                                    IconButton(
                                                        onClick = {
                                                            editingSessionId = session.id
                                                            editingTitleText = session.title
                                                        },
                                                        modifier = Modifier.size(40.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Edit,
                                                            contentDescription = if (isArabic) "تعديل العنوان" else "Rename chat",
                                                            tint = secondaryText.copy(alpha = 0.75f),
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { onDeleteSession(session.id) },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = if (isArabic) "حذف المحادثة" else "Delete chat",
                                                        tint = Color(0xFFF87171).copy(alpha = 0.8f),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (isExpanded) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            HorizontalDivider(color = accentGold.copy(alpha = 0.20f))
                                            Spacer(modifier = Modifier.height(8.dp))
                                            val previewMessages = loadedPreviews[session.id].orEmpty()
                                            val isLoadingPreview = loadingPreviewIds.contains(session.id)

                                            if (isLoadingPreview) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 10.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(20.dp),
                                                        color = accentGold,
                                                        strokeWidth = 2.dp
                                                    )
                                                }
                                            } else if (previewMessages.isNotEmpty()) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 220.dp)
                                                        .verticalScroll(rememberScrollState())
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(
                                                            if (isLightMode) Color(0x14000000) else Color(0x33000000)
                                                        )
                                                        .padding(10.dp)
                                                        .testTag("history_preview_transcript_${session.id}"),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    previewMessages.forEach { msg ->
                                                        val isUser = msg.sender == MessageSender.USER
                                                        val speakerLabel = if (isUser) {
                                                            if (isArabic) "أنت:" else "You:"
                                                        } else {
                                                            if (isArabic) "رمسيس:" else "Rameses:"
                                                        }
                                                        Text(
                                                            text = "$speakerLabel ${msg.text.trim()}",
                                                            fontFamily = AmiriFontFamily,
                                                            fontSize = 12.sp,
                                                            lineHeight = 18.sp,
                                                            color = if (isUser) accentCyan else primaryText
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(accentGold.copy(alpha = 0.22f))
                                                        .border(1.dp, accentGold.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            onSelectSession(session.id)
                                                            onDismiss()
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                                        .testTag("history_open_session_button_${session.id}"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (isArabic) "استئناف المحادثة ومتابعة الحوار" else "Resume Conversation",
                                                        fontFamily = AmiriFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        color = accentGold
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
    }
}
