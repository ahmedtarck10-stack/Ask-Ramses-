package com.example.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.AppStrings
import com.example.data.model.ChatSession
import com.example.data.model.GlassThemeMode
import com.example.data.model.SceneEnvironmentTheme
import com.example.data.model.UserProfile
import com.example.data.model.VoiceGender
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.GeminiIceBlue
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.LiquidGlassSemiWhite
import com.example.ui.theme.LocalGeminiBlueMode
import com.example.ui.theme.LocalLiquidGlassLightMode
import com.example.ui.theme.RoyalGold

private const val MAX_DRAWER_VISIBLE_CHATS = 4

@Composable
fun SideMenuDrawer(
    userProfile: UserProfile,
    isOAuthAuthorized: Boolean = false,
    sessions: List<ChatSession>,
    currentSessionId: String,
    selectedGem: String = "GEMINI_DEFAULT",
    onSelectGem: (String) -> Unit = {},
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    onToggleLanguage: () -> Unit,
    glassThemeMode: GlassThemeMode = GlassThemeMode.DARK_PHARAONIC,
    onToggleGlassTheme: () -> Unit = {},
    sceneEnvironmentTheme: SceneEnvironmentTheme = SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN,
    onSelectSceneEnvironment: (SceneEnvironmentTheme) -> Unit = {},
    showSceneEnvironmentControls: Boolean = false,
    bookmarksCount: Int = 0,
    onOpenBookmarksDialog: () -> Unit = {},
    onOpenQuizDialog: () -> Unit = {},
    onExportCurrentChatPdf: () -> Unit = {},
    voiceGender: VoiceGender = VoiceGender.MALE,
    onSelectVoiceGender: (VoiceGender) -> Unit = {},
    notificationsEnabled: Boolean = true,
    onToggleNotifications: (Boolean) -> Unit = {},
    dailyWisdomEnabled: Boolean = false,
    onToggleDailyWisdom: (Boolean) -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onSelectSession: (String) -> Unit,
    onTogglePinSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit,
    onClearAllChats: () -> Unit,
    isSearchGroundingEnabled: Boolean,
    onToggleSearchGrounding: () -> Unit,
    onOpenAuthDialog: () -> Unit,
    onOpenRagDialog: () -> Unit,
    onOpen3DArtifactsDialog: () -> Unit,
    onOpenChatHistoryDialog: () -> Unit = {},
    onOpenDevStudioDialog: () -> Unit = {},
    onOpenWidgetsDialog: () -> Unit = {},
    onNewChatClick: () -> Unit,
    onVoiceCallClick: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val isArabic = appLanguage == AppLanguage.ARABIC
    val context = LocalContext.current
    val isLightMode = LocalLiquidGlassLightMode.current
    val isGeminiBlue = LocalGeminiBlueMode.current
    val haptics = rememberRamsesHaptics()
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()
    val accentCyan = LiquidGlassPalette.accentCyan()
    val subtleDivider = LiquidGlassPalette.subtleDivider()

    val uniqueSessions = remember(sessions) { sessions.distinctBy { it.id } }
    val previewSessions = remember(uniqueSessions) { uniqueSessions.take(MAX_DRAWER_VISIBLE_CHATS) }
    val extraSessionsCount = (uniqueSessions.size - previewSessions.size).coerceAtLeast(0)

    val drawerListState = rememberLazyListState()
    val drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)

    ModalDrawerSheet(
        drawerContainerColor = Color.Transparent,
        drawerShape = drawerShape,
        modifier = Modifier.width(316.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(drawerShape)
                .background(
                    Brush.verticalGradient(
                        colors = when {
                            isLightMode && isGeminiBlue -> listOf(
                                Color(0xFAF4F8FF),
                                Color(0xF8E8F1FF),
                                Color(0xFCDCEBFF)
                            )
                            isLightMode -> listOf(
                                Color(0xFAFAFAFC),
                                Color(0xF8F2F2F6),
                                Color(0xFCEAEAEF)
                            )
                            isGeminiBlue -> listOf(
                                Color(0xFC0A1935),
                                Color(0xFD071228),
                                Color(0xFE040A18)
                            )
                            else -> listOf(
                                Color(0xFC121216),
                                Color(0xFD09090C),
                                Color(0xFE040406)
                            )
                        }
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = when {
                            isLightMode && isGeminiBlue -> listOf(Color.White, GeminiIceBlue.copy(alpha = 0.7f))
                            isLightMode -> listOf(Color.White.copy(alpha = 0.90f), Color(0xFFD4D4D8).copy(alpha = 0.65f))
                            isGeminiBlue -> listOf(GeminiIceBlue.copy(alpha = 0.55f), GeminiElectricBlue.copy(alpha = 0.25f))
                            else -> listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.12f))
                        }
                    ),
                    shape = drawerShape
                )
        ) {
            LazyColumn(
                state = drawerListState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .testTag("side_menu_drawer_scroll"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Classic Drawer Header
                item(key = "drawer_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ramses_user_photo),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .border(1.2.dp, LiquidGlassSemiWhite.copy(alpha = 0.65f), CircleShape),
                                contentScale = ContentScale.Crop
                            )
                            Column {
                                Text(
                                    text = AppStrings.appName(appLanguage),
                                    fontFamily = if (isArabic) AmiriFontFamily else CinzelFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = AppStrings.appSubtitle(appLanguage),
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 11.sp,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onCloseDrawer,
                            modifier = Modifier
                                .size(48.dp)
                                .liquidGlassSurface(
                                    shape = CircleShape,
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.20f,
                                    bottomAlpha = 0.08f
                                )
                                .testTag("drawer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (isArabic) "إغلاق" else "Close",
                                tint = primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 2. User Account Card
                item(key = "drawer_profile") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                tintColor = LiquidGlassSemiWhite,
                                topAlpha = 0.20f,
                                bottomAlpha = 0.09f,
                                elevated = true
                            )
                            .clickable {
                                onCloseDrawer()
                                onOpenAuthDialog()
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("drawer_profile_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        UserAccountAvatar(
                            userProfile = userProfile,
                            hasOAuthSession = isOAuthAuthorized,
                            size = 36.dp,
                            contentDescription = AppStrings.drawerAccount(appLanguage)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile.displayName,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isOAuthAuthorized && userProfile.isSignedIn ->
                                        if (isArabic) "حساب مفعّل • ${userProfile.email ?: "سحابي"}" else "Active • ${userProfile.email ?: "Synced"}"
                                    isOAuthAuthorized ->
                                        if (isArabic) "الحساب متصل وجاهز" else "Account ready"
                                    userProfile.isSignedIn && !userProfile.email.isNullOrBlank() ->
                                        userProfile.email
                                    else -> if (isArabic) "تسجيل الدخول وإدارة الحساب" else "Sign in & manage account"
                                },
                                fontFamily = AmiriFontFamily,
                                fontSize = 11.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = secondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 3. New Chat + Full History Row
                item(key = "drawer_top_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(16.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.24f,
                                    bottomAlpha = 0.11f,
                                    elevated = true
                                )
                                .clickable {
                                    onNewChatClick()
                                    onCloseDrawer()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("drawer_new_chat_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddComment,
                                contentDescription = null,
                                tint = primaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = AppStrings.newSession(appLanguage),
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(16.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.18f,
                                    bottomAlpha = 0.08f
                                )
                                .clickable {
                                    onCloseDrawer()
                                    onOpenChatHistoryDialog()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("drawer_open_history_top_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = primaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "السجل (${uniqueSessions.size})" else "History (${uniqueSessions.size})",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 4. Persona Mode Selector (Ask Ramses vs Gemini)
                item(key = "drawer_persona_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isArabic) "الشخصية المساعدة" else "Assistant Persona",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = secondaryText,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val ramsesSelected = selectedGem == "RAMSES"
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .denseOptionCardSurface(
                                        accentColor = if (ramsesSelected) RoyalGold else Color(0xFF71717A),
                                        isSelected = ramsesSelected,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        haptics.performToggleTick()
                                        onSelectGem("RAMSES")
                                        onCloseDrawer()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("drawer_gem_ramses"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ramses_user_photo),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                                Text(
                                    text = if (isArabic) "اسأل رمسيس" else "Ask Ramses",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = if (ramsesSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val geminiSelected = !ramsesSelected
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .denseOptionCardSurface(
                                        accentColor = GeminiElectricBlue,
                                        isSelected = geminiSelected,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        haptics.performToggleTick()
                                        onSelectGem("GEMINI_DEFAULT")
                                        onCloseDrawer()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("drawer_gem_gemini"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (geminiSelected) GeminiAzureAccent else primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Gemini",
                                    fontFamily = CinzelFontFamily,
                                    fontWeight = if (geminiSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 5. Live Voice Call & Voice Gender Selection
                item(key = "drawer_voice_section") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                tintColor = LiquidGlassSemiWhite,
                                topAlpha = 0.16f,
                                bottomAlpha = 0.07f
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DrawerMenuRow(
                            icon = Icons.Default.Phone,
                            title = AppStrings.drawerVoiceCall(appLanguage),
                            subtitle = if (isArabic) "محادثة صوتية حية بزمن استجابة منخفض" else "Real-time live voice call",
                            onClick = {
                                onCloseDrawer()
                                onVoiceCallClick()
                            },
                            modifier = Modifier.testTag("drawer_voice_call_item")
                        )

                        HorizontalDivider(color = subtleDivider, thickness = 0.6.dp)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_voice_gender_section"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = accentGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isArabic) "صوت المكالمة والنطق" else "Voice Gender",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = primaryText
                                    )
                                }
                                Switch(
                                    checked = voiceGender == VoiceGender.FEMALE,
                                    onCheckedChange = { isFemale ->
                                        haptics.performToggleTick()
                                        onSelectVoiceGender(if (isFemale) VoiceGender.FEMALE else VoiceGender.MALE)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = RoyalGold,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color(0xFF52525B)
                                    ),
                                    modifier = Modifier.testTag("drawer_voice_gender_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(14.dp),
                                            tintColor = LiquidGlassSemiWhite,
                                            topAlpha = if (voiceGender == VoiceGender.MALE) 0.28f else 0.12f,
                                            bottomAlpha = if (voiceGender == VoiceGender.MALE) 0.14f else 0.05f
                                        )
                                        .clickable { onSelectVoiceGender(VoiceGender.MALE) }
                                        .padding(vertical = 8.dp)
                                        .testTag("drawer_voice_male_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "ذكر" else "Male",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (voiceGender == VoiceGender.MALE) primaryText else secondaryText
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(14.dp),
                                            tintColor = LiquidGlassSemiWhite,
                                            topAlpha = if (voiceGender == VoiceGender.FEMALE) 0.28f else 0.12f,
                                            bottomAlpha = if (voiceGender == VoiceGender.FEMALE) 0.14f else 0.05f
                                        )
                                        .clickable { onSelectVoiceGender(VoiceGender.FEMALE) }
                                        .padding(vertical = 8.dp)
                                        .testTag("drawer_voice_female_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "أنثى" else "Female",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (voiceGender == VoiceGender.FEMALE) primaryText else secondaryText
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Tools & Knowledge Menu Items (Clean Vertical Liquid Glass Rows)
                item(key = "drawer_tools_section") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                tintColor = LiquidGlassSemiWhite,
                                topAlpha = 0.16f,
                                bottomAlpha = 0.07f
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        DrawerMenuRow(
                            icon = Icons.Default.ViewInAr,
                            title = if (isArabic) "معرض الآثار ثلاثي الأبعاد" else "3D Pharaonic Artifacts",
                            subtitle = if (isArabic) "استعرض المجسمات التاريخية" else "Explore 3D royal models",
                            onClick = {
                                onCloseDrawer()
                                onOpen3DArtifactsDialog()
                            },
                            modifier = Modifier.testTag("drawer_artifacts_item")
                        )
                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        DrawerMenuRow(
                            icon = Icons.Default.Description,
                            title = AppStrings.drawerKnowledge(appLanguage),
                            subtitle = if (isArabic) "إدارة وتحويل كتب الـ PDF والـ RAG" else "Manage PDF & RAG library",
                            onClick = {
                                onCloseDrawer()
                                onOpenRagDialog()
                            },
                            modifier = Modifier.testTag("drawer_rag_files_item")
                        )
                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        DrawerMenuRow(
                            icon = Icons.Default.Quiz,
                            title = if (isArabic) "اختبار رمسيس الفرعوني" else "Pharaonic Quiz",
                            subtitle = if (isArabic) "تحديات وأسئلة الحضارة المصرية" else "Interactive history trivia",
                            onClick = {
                                onCloseDrawer()
                                onOpenQuizDialog()
                            },
                            modifier = Modifier.testTag("drawer_quiz_item")
                        )
                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        DrawerMenuRow(
                            icon = Icons.Default.Bookmark,
                            title = if (isArabic) "الاقتباسات والمحفوظات ($bookmarksCount)" else "Saved Bookmarks ($bookmarksCount)",
                            subtitle = if (isArabic) "مراجعة الردود المفضلة" else "Review saved wisdom",
                            onClick = {
                                onCloseDrawer()
                                onOpenBookmarksDialog()
                            },
                            modifier = Modifier.testTag("drawer_bookmarks_item")
                        )
                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        DrawerMenuRow(
                            icon = Icons.Default.PictureAsPdf,
                            title = if (isArabic) "تصدير المحادثة PDF" else "Export Chat as PDF",
                            subtitle = if (isArabic) "حفظ ومشاركة الجلسة الحالية" else "Save current conversation",
                            onClick = {
                                onCloseDrawer()
                                onExportCurrentChatPdf()
                            },
                            modifier = Modifier.testTag("drawer_export_pdf_item")
                        )
                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        DrawerMenuRow(
                            icon = Icons.Default.AutoFixHigh,
                            title = if (isArabic) "تطوير البرنامج بالذكاء (Dev Studio)" else "In-App AI Dev Studio",
                            subtitle = if (isArabic) "إصلاح المشكلات بالتوكنز والنشر عبر GitHub" else "Self-improve with tokens & GitHub CI",
                            onClick = {
                                onCloseDrawer()
                                onOpenDevStudioDialog()
                            },
                            modifier = Modifier.testTag("drawer_dev_studio_item")
                        )
                    }
                }

                // 7. System Preferences (Theme, Live Web Search, Language)
                item(key = "drawer_preferences_section") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                tintColor = LiquidGlassSemiWhite,
                                topAlpha = 0.16f,
                                bottomAlpha = 0.07f
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Light / Dark Liquid Glass Theme Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (glassThemeMode == GlassThemeMode.CRYSTAL_LIGHT) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = null,
                                    tint = accentGold,
                                    modifier = Modifier.size(19.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isArabic) "المظهر الزجاجي" else "Glass Theme",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = primaryText
                                    )
                                    Text(
                                        text = if (glassThemeMode == GlassThemeMode.CRYSTAL_LIGHT) {
                                            if (isArabic) "نهاري كريستالي فاتح" else "Crystal Light"
                                        } else {
                                            if (isArabic) "ليلي زجاجي داكن" else "Obsidian Dark"
                                        },
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 10.5.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                            Switch(
                                checked = glassThemeMode == GlassThemeMode.CRYSTAL_LIGHT,
                                onCheckedChange = {
                                    haptics.performToggleTick()
                                    onToggleGlassTheme()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = RoyalGold
                                ),
                                modifier = Modifier.testTag("drawer_theme_mode_switch")
                            )
                        }

                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        // Live Google Search Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    haptics.performToggleTick()
                                    onToggleSearchGrounding()
                                }
                                .padding(horizontal = 4.dp)
                                .testTag("drawer_search_grounding_tile"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = accentCyan,
                                    modifier = Modifier.size(19.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isArabic) "البحث المباشر عبر الويب" else "Live Web Search",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = primaryText
                                    )
                                    Text(
                                        text = if (isSearchGroundingEnabled) {
                                            if (isArabic) "مفعّل • مصادر محدثة" else "On • Live sources"
                                        } else {
                                            if (isArabic) "معطّل • استجابة فائقة السرعة" else "Off • Fastest reply"
                                        },
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 10.5.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                            Switch(
                                checked = isSearchGroundingEnabled,
                                onCheckedChange = { onToggleSearchGrounding() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = RoyalGold
                                )
                            )
                        }

                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        // App Language Toggle
                        DrawerMenuRow(
                            icon = Icons.Default.Language,
                            title = if (isArabic) "اللغة: العربية" else "Language: English",
                            subtitle = if (isArabic) "اضغط للتبديل إلى English" else "Tap to switch to العربية",
                            onClick = onToggleLanguage,
                            modifier = Modifier.testTag("drawer_language_tile")
                        )
                    }
                }

                // 8. Optional 3D Scene Environments (hidden unless enabled)
                if (showSceneEnvironmentControls) {
                    item(key = "drawer_scene_env") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SceneEnvironmentTheme.entries.forEach { themeItem ->
                                val isSelected = sceneEnvironmentTheme == themeItem
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(14.dp),
                                            tintColor = if (isSelected) themeItem.primaryGlow else LiquidGlassSemiWhite,
                                            topAlpha = if (isSelected) 0.26f else 0.14f,
                                            bottomAlpha = if (isSelected) 0.12f else 0.06f
                                        )
                                        .clickable { onSelectSceneEnvironment(themeItem) }
                                        .padding(vertical = 8.dp)
                                        .testTag("drawer_env_${themeItem.storageKey}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = themeItem.badgeEmoji, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }

                // 9. Notifications & Daily Wisdom
                item(key = "drawer_notifications_section") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                tintColor = LiquidGlassSemiWhite,
                                topAlpha = 0.16f,
                                bottomAlpha = 0.07f
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (notificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                    contentDescription = null,
                                    tint = accentGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isArabic) "تنبيهات رمسيس الذكية" else "Smart Response Alerts",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = primaryText
                                )
                            }
                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = onToggleNotifications,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = RoyalGold
                                ),
                                modifier = Modifier.testTag("drawer_notifications_switch")
                            )
                        }

                        HorizontalDivider(color = subtleDivider, thickness = 0.5.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = accentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isArabic) "حكمة اليوم الفرعونية" else "Daily Pharaoh Wisdom",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = primaryText
                                    )
                                    Text(
                                        text = if (isArabic) "إشعار صباحي يومي" else "Morning daily insight",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 10.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                            Switch(
                                checked = dailyWisdomEnabled,
                                onCheckedChange = onToggleDailyWisdom,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = RoyalGold
                                ),
                                modifier = Modifier.testTag("drawer_daily_wisdom_switch")
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(14.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.18f,
                                    bottomAlpha = 0.08f
                                )
                                .clickable { onSendTestNotification() }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("drawer_test_notification_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isArabic) "🔔 تجربة إشعار فوري الآن" else "🔔 Send Instant Test Notification",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = primaryText
                            )
                        }

                        val notifGranted = com.example.service.RamsesNotificationManager.hasNotificationPermission(context)
                        val micGranted = com.example.service.RamsesNotificationManager.hasMicrophonePermission(context)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(14.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.14f,
                                    bottomAlpha = 0.06f
                                )
                                .clickable {
                                    haptics.performToggleTick()
                                    com.example.service.RamsesNotificationManager.openAppNotificationSettings(context)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("drawer_system_permissions_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = accentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isArabic) "أذونات النظام وإعدادات الإشعارات" else "System Permissions & Alerts",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = primaryText
                                    )
                                    Text(
                                        text = if (isArabic) {
                                            "الإشعارات: ${if (notifGranted) "مفعّلة" else "تحتاج إذن"} • الميكروفون: ${if (micGranted) "مفعّل" else "عند الاستخدام"}"
                                        } else {
                                            "Alerts: ${if (notifGranted) "Allowed" else "Needs Allow"} • Mic: ${if (micGranted) "Allowed" else "On Demand"}"
                                        },
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 10.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // 10. Recent Conversations (Capped at 4 items + View All button)
                item(key = "drawer_recent_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) "أحدث المحادثات" else "Recent Chats",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = primaryText
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(LiquidGlassPalette.softChipBackground())
                                    .clickable {
                                        onCloseDrawer()
                                        onOpenChatHistoryDialog()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("drawer_recent_open_history_link")
                            ) {
                                Text(
                                    text = if (isArabic) "عرض الكل" else "All",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = primaryText
                                )
                            }
                            if (uniqueSessions.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearAllChats,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = AppStrings.clearAllChats(appLanguage),
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (previewSessions.isEmpty()) {
                    item(key = "drawer_empty_history") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(16.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.12f,
                                    bottomAlpha = 0.05f
                                )
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isArabic) "لا توجد محادثات محفوظة بعد" else "No saved conversations yet",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }
                } else {
                    items(previewSessions, key = { it.id }) { session ->
                        val isActive = session.id == currentSessionId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(15.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = if (isActive) 0.24f else 0.13f,
                                    bottomAlpha = if (isActive) 0.12f else 0.05f,
                                    borderWidth = if (isActive) 1.2.dp else 0.8.dp
                                )
                                .clickable {
                                    onSelectSession(session.id)
                                    onCloseDrawer()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("drawer_preview_session_${session.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (session.isPinned) Icons.Default.PushPin else Icons.Default.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = if (isActive || session.isPinned) primaryText else secondaryText,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = session.title.ifBlank { if (isArabic) "محادثة جديدة" else "New Chat" },
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onTogglePinSession(session.id) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("drawer_pin_session_${session.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = if (isArabic) "تثبيت" else "Pin",
                                        tint = if (session.isPinned) primaryText else secondaryText.copy(alpha = 0.55f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSession(session.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = if (isArabic) "حذف" else "Delete",
                                        tint = secondaryText.copy(alpha = 0.6f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (uniqueSessions.isNotEmpty()) {
                    item(key = "drawer_view_all_history") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(15.dp),
                                    tintColor = LiquidGlassSemiWhite,
                                    topAlpha = 0.18f,
                                    bottomAlpha = 0.08f
                                )
                                .clickable {
                                    onCloseDrawer()
                                    onOpenChatHistoryDialog()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("drawer_view_all_history_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (extraSessionsCount > 0) {
                                    if (isArabic) "عرض كل المحادثات ($extraSessionsCount إضافية)" else "View All Conversations (+$extraSessionsCount more)"
                                } else {
                                    if (isArabic) "إدارة السجل الكامل" else "Manage Full Chat History"
                                },
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = primaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val haptics = rememberRamsesHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = {
                haptics.performLightTap()
                onClick()
            })
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            LiquidGlassIconBadge(
                icon = icon,
                tint = primaryText,
                gradientStart = LiquidGlassSemiWhite,
                gradientEnd = Color(0xFF27272A),
                size = 34.dp,
                iconSize = 18.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = AmiriFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontFamily = AmiriFontFamily,
                    fontSize = 10.5.sp,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = secondaryText,
            modifier = Modifier.size(18.dp)
        )
    }
}
