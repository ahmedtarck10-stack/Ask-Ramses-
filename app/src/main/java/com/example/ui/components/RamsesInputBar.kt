package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.LiquidGlassSemiWhite
import com.example.ui.theme.LocalGeminiBlueMode
import com.example.ui.theme.RoyalGold

@Composable
fun RamsesInputBar(
    inputText: String,
    onInputTextChanged: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onAttachClick: () -> Unit,
    onMicVoiceTypingClick: () -> Unit,
    onGeminiLiveClick: () -> Unit,
    selectedImageBitmap: Bitmap?,
    onClearAttachedImage: () -> Unit,
    isListeningVoiceTyping: Boolean = false,
    isDeepResearchMode: Boolean = false,
    onClearDeepResearchMode: () -> Unit = {},
    appLanguage: com.example.data.model.AppLanguage = com.example.data.model.AppLanguage.ARABIC,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberRamsesHaptics()
    val isArabic = appLanguage == com.example.data.model.AppLanguage.ARABIC
    val isGeminiBlue = LocalGeminiBlueMode.current
    val primaryText = com.example.ui.theme.LiquidGlassPalette.primaryText()
    val secondaryText = com.example.ui.theme.LiquidGlassPalette.secondaryText()
    val accentGold = com.example.ui.theme.LiquidGlassPalette.accentGold()
    val accentCyan = com.example.ui.theme.LiquidGlassPalette.accentCyan()
    val softChip = com.example.ui.theme.LiquidGlassPalette.softChipBackground()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        val validPreviewBitmap = selectedImageBitmap?.takeIf {
            !it.isRecycled && it.width > 0 && it.height > 0
        }

        // Floating Liquid Glass Thumbnail Preview for Selected Image
        AnimatedVisibility(
            visible = validPreviewBitmap != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            if (validPreviewBitmap != null) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            tintColor = RoyalGold,
                            topAlpha = 0.25f,
                            bottomAlpha = 0.14f,
                            elevated = true
                        )
                        .padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            bitmap = validPreviewBitmap.asImageBitmap(),
                            contentDescription = "الصورة المختارة للتحليل",
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.8.dp, primaryText.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isArabic) "صورة مرفقة جاهزة للتحليل" else "Image attached for analysis",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentGold
                            )
                            Text(
                                text = if (isArabic) "اضغط إرسال لعرض الصورة وتحليلها بدقة" else "Tap send to display & analyze accurately",
                                fontFamily = AmiriFontFamily,
                                fontSize = 10.sp,
                                color = secondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        IconButton(
                            onClick = {
                                haptics.performLightTap()
                                onClearAttachedImage()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إزالة الصورة",
                                tint = primaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating Liquid Glass Active Pill for Deep Research Mode
        AnimatedVisibility(
            visible = isDeepResearchMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        tintColor = accentCyan,
                        topAlpha = 0.28f,
                        bottomAlpha = 0.14f,
                        borderWidth = 1.dp,
                        elevated = true
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("deep_research_active_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TravelExplore,
                        contentDescription = null,
                        tint = accentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = if (isArabic) "بحث عميق مفعّل (Deep Research)" else "Deep Research Active",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = accentCyan
                        )
                        Text(
                            text = if (isArabic) "مصادرك المرفوعة أولاً + الإنترنت مع توثيق المصادر" else "Your RAG sources first + live web with citations",
                            fontFamily = AmiriFontFamily,
                            fontSize = 10.5.sp,
                            color = secondaryText
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.performToggleTick()
                            onClearDeepResearchMode()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clear_deep_research_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إلغاء البحث العميق" else "Disable Deep Research",
                            tint = primaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Apple Liquid Glass Floating Input Capsule (Black + Semi-White Frame)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = RoundedCornerShape(30.dp),
                    tintColor = LiquidGlassSemiWhite,
                    topAlpha = 0.26f,
                    bottomAlpha = 0.14f,
                    borderWidth = 1.2.dp,
                    elevated = true,
                    shadowElevation = 10.dp
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // (+) Frosted Glass Plus Action Button
                val isPlusHighlighted = selectedImageBitmap != null || isDeepResearchMode
                IconButton(
                    onClick = {
                        haptics.performLightTap()
                        onAttachClick()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isDeepResearchMode -> accentCyan.copy(alpha = 0.24f)
                                selectedImageBitmap != null -> RoyalGold.copy(alpha = 0.22f)
                                else -> softChip
                            }
                        )
                        .border(
                            0.8.dp,
                            when {
                                isDeepResearchMode -> accentCyan.copy(alpha = 0.65f)
                                selectedImageBitmap != null -> RoyalGold.copy(alpha = 0.55f)
                                else -> primaryText.copy(alpha = 0.18f)
                            },
                            CircleShape
                        )
                        .testTag("attach_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = if (isArabic) "قائمة الإضافات: بحث عميق أو صورة أو PDF" else "Plus actions: Deep Research, Image, or PDF",
                        tint = when {
                            isDeepResearchMode -> accentCyan
                            selectedImageBitmap != null -> accentGold
                            else -> primaryText
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                // Text Input Field
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = when {
                                isListeningVoiceTyping -> if (isArabic) "أستمع لصوتك الآن..." else "Listening to your voice..."
                                isDeepResearchMode -> if (isArabic) "اكتب موضوع البحث العميق..." else "Enter your Deep Research topic..."
                                else -> if (isArabic) "اسأل رمسيس عن أي شيء..." else "Ask Ramses anything..."
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 14.5.sp,
                            color = when {
                                isListeningVoiceTyping || isDeepResearchMode -> accentCyan
                                else -> secondaryText
                            },
                            maxLines = 1
                        )
                    }

                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputTextChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input_field"),
                        textStyle = TextStyle(
                            fontFamily = AmiriFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryText
                        ),
                        cursorBrush = SolidColor(accentGold),
                        singleLine = false,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() || selectedImageBitmap != null) {
                                    haptics.performSendPulse()
                                    onSendMessage(inputText)
                                    focusManager.clearFocus()
                                }
                            }
                        )
                    )
                }

                // Action cluster: Send Pill, Mic Glass Circle, and Gemini Live Liquid Orb
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (inputText.isNotBlank() || selectedImageBitmap != null) {
                        IconButton(
                            onClick = {
                                haptics.performSendPulse()
                                onSendMessage(inputText)
                                focusManager.clearFocus()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (isGeminiBlue) {
                                            listOf(GeminiAzureAccent, GeminiElectricBlue)
                                        } else {
                                            listOf(Color(0xFFF8FAFC), Color(0xFFD4D4D8))
                                        }
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.80f), CircleShape)
                                .testTag("send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (isArabic) "إرسال الرسالة" else "Send message",
                                tint = if (isGeminiBlue) Color.White else Color(0xFF09090B),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Mic Voice Typing Glass Button
                    val micActionLabel = when {
                        isListeningVoiceTyping && isArabic -> "إيقاف الإملاء الصوتي"
                        isListeningVoiceTyping -> "Stop voice dictation"
                        isArabic -> "بدء الإملاء الصوتي بالميكروفون"
                        else -> "Start microphone voice dictation"
                    }
                    val micStateText = when {
                        isListeningVoiceTyping && isArabic -> "قيد الاستماع"
                        isListeningVoiceTyping -> "Listening"
                        isArabic -> "متوقف"
                        else -> "Idle"
                    }
                    IconButton(
                        onClick = {
                            haptics.performLightTap()
                            onMicVoiceTypingClick()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (isListeningVoiceTyping) LiquidGlassSemiWhite.copy(alpha = 0.28f)
                                else softChip
                            )
                            .border(
                                0.9.dp,
                                if (isListeningVoiceTyping) Color.White.copy(alpha = 0.78f)
                                else primaryText.copy(alpha = 0.22f),
                                CircleShape
                            )
                            .semantics {
                                role = Role.Button
                                contentDescription = micActionLabel
                                stateDescription = micStateText
                            }
                            .testTag("mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListeningVoiceTyping) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = micActionLabel,
                            tint = if (isListeningVoiceTyping) Color.White else primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Gemini Live Voice Call Luminous Liquid Glass Orb
                    val liveCallLabel = if (isArabic) {
                        "بدء مكالمة صوتية حية مع رمسيس"
                    } else {
                        "Start Gemini Live voice call with Ramses"
                    }
                    IconButton(
                        onClick = {
                            haptics.performSendPulse()
                            onGeminiLiveClick()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .semantics {
                                role = Role.Button
                                contentDescription = liveCallLabel
                            }
                            .testTag("gemini_live_call_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (isGeminiBlue) {
                                            listOf(
                                                Color(0xFF2563EB),
                                                Color(0xFF1D4ED8),
                                                Color(0xFF0F295C)
                                            )
                                        } else {
                                            listOf(
                                                Color(0xFF27272A),
                                                Color(0xFF141417),
                                                Color(0xFF09090B)
                                            )
                                        }
                                    )
                                )
                                .border(
                                    width = 1.3.dp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.78f),
                                            (if (isGeminiBlue) GeminiAzureAccent else LiquidGlassSemiWhite).copy(alpha = 0.50f),
                                            Color.White.copy(alpha = 0.45f)
                                        )
                                    ),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
