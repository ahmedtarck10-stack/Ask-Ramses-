package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.MessageSender
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.EgyptianCyan
import com.example.ui.theme.EgyptianTurquoise
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.LocalGeminiBlueMode
import com.example.ui.theme.PharaonicMidnight
import com.example.ui.theme.RamsesBorder
import com.example.ui.theme.RamsesBubble
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldLight
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UserBubble

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    onSpeakClick: (String) -> Unit,
    onSignInClick: () -> Unit = {},
    onRetryClick: () -> Unit = {},
    onDismissErrorClick: () -> Unit = {},
    isBookmarked: Boolean = false,
    onToggleBookmark: () -> Unit = {},
    onShareCardClick: (String, String) -> Unit = { _, _ -> },
    onShareGeneratedImageClick: (String) -> Unit = {},
    isSpeaking: Boolean = false,
    isGuestNeedsOAuth: Boolean = false,
    appLanguage: com.example.data.model.AppLanguage = com.example.data.model.AppLanguage.ARABIC,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = rememberRamsesHaptics()
    val isUser = message.sender == MessageSender.USER
    var showFullGeneratedImage by remember(message.id) { mutableStateOf(false) }
    val primaryText = com.example.ui.theme.LiquidGlassPalette.primaryText()
    val secondaryText = com.example.ui.theme.LiquidGlassPalette.secondaryText()
    val accentGold = com.example.ui.theme.LiquidGlassPalette.accentGold()
    val accentCyan = com.example.ui.theme.LiquidGlassPalette.accentCyan()
    val accentSapphire = com.example.ui.theme.LiquidGlassPalette.accentSapphire()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        if (isUser) {
            val attachedImageBitmap = remember(message.imageBase64) {
                val b64 = message.imageBase64
                if (b64.isNullOrBlank()) {
                    null
                } else {
                    try {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                }
            }

            // User Message Bubble (Apple Liquid Glass Monochrome Smoked Capsule with Semi-White Rim)
            val userBubbleShape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = 22.dp,
                bottomEnd = 6.dp
            )
            val isGeminiBlue = LocalGeminiBlueMode.current
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .liquidGlassSurface(
                        shape = userBubbleShape,
                        tintColor = if (isGeminiBlue) GeminiElectricBlue else Color(0xFFF3F4F6),
                        topAlpha = 0.32f,
                        bottomAlpha = 0.18f,
                        borderWidth = 1.dp,
                        elevated = true
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp)
            ) {
                if (attachedImageBitmap != null) {
                    Image(
                        bitmap = attachedImageBitmap,
                        contentDescription = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                            "الصورة المرفوعة للتحليل"
                        } else {
                            "Uploaded image for analysis"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, RoyalGold.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .testTag("chat_uploaded_image"),
                        contentScale = ContentScale.Crop
                    )
                    if (message.text.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        fontFamily = AmiriFontFamily,
                        fontSize = 16.sp,
                        color = primaryText,
                        lineHeight = 24.sp
                    )
                }
            }
        } else if (message.isError) {
            // Frosted Liquid Glass Error / Quota Card
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintColor = Color(0xFFF59E0B),
                        topAlpha = 0.24f,
                        bottomAlpha = 0.16f,
                        borderWidth = 1.2.dp,
                        elevated = true
                    )
                    .testTag("ramses_error_card"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Transparent
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp)
                ) {
                    // Header with Warning icon and Dismiss button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x33F59E0B)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "تنبيه",
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                        "تنبيه الاتصال أو حصة Google OAuth"
                                    } else {
                                        "Google OAuth Quota or Connection Notice"
                                    },
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFFF59E0B)
                                )
                                Text(
                                    text = "Google OAuth 2.0 • Gemini Personal Quota",
                                    fontFamily = CinzelFontFamily,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismissErrorClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "إخفاء هذا التنبيه",
                                tint = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Message Body
                    Text(
                        text = message.text,
                        fontFamily = AmiriFontFamily,
                        fontSize = 15.sp,
                        color = primaryText,
                        lineHeight = 24.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSignInClick,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("error_card_google_signin_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = PharaonicMidnight
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "تسجيل الدخول عبر Google" else "Sign in with Google",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }

                        OutlinedButton(
                            onClick = onRetryClick,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = RoyalGoldLight
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, RoyalGold.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "إعادة المحاولة" else "Retry",
                                fontFamily = AmiriFontFamily,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        } else {
            val isPureGeminiPersona = message.responderPersona == "GEMINI_DEFAULT" ||
                message.responderPersona == "CODE" ||
                message.responderPersona == "WRITER"

            val isGeminiBlue = LocalGeminiBlueMode.current
            val cardTint = when {
                isGeminiBlue -> GeminiAzureAccent
                isPureGeminiPersona -> Color(0xFF60A5FA)
                else -> Color(0xFFE5E7EB)
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintColor = cardTint,
                        topAlpha = 0.28f,
                        bottomAlpha = 0.16f,
                        borderWidth = 1.dp,
                        elevated = isGeminiBlue
                    )
                    .testTag("ramses_message_card"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Transparent
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    // Header with Responder Identity
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isPureGeminiPersona) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(GeminiElectricBlue.copy(alpha = 0.24f))
                                        .border(1.dp, GeminiAzureAccent.copy(alpha = 0.78f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "Google Gemini",
                                        tint = GeminiAzureAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ramses_user_photo),
                                    contentDescription = "اسأل رمسيس",
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, RoyalGold, CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = if (isPureGeminiPersona) {
                                        "Google Gemini"
                                    } else {
                                        if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "اسأل رمسيس" else "Ask Ramses"
                                    },
                                    fontFamily = CinzelFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isPureGeminiPersona) accentSapphire else accentGold
                                )
                                Text(
                                    text = when {
                                        isPureGeminiPersona -> {
                                            if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                                "مساعد ذكي متكامل • تقني ومعرفي"
                                            } else {
                                                "Smart AI Assistant • Technical & General"
                                            }
                                        }
                                        message.isVoiceResponse -> {
                                            if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                                "استجابة صوتية ملكية موجزة"
                                            } else {
                                                "Royal Spoken Response"
                                            }
                                        }
                                        else -> {
                                            if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                                "موسوعة التاريخ والآثار المصرية"
                                            } else {
                                                "Egyptian History & Relics Knowledge"
                                            }
                                        }
                                    },
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = accentCyan
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Actions: Bookmark, Share Card, Speak, and Copy
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    haptics.performToggleTick()
                                    onToggleBookmark()
                                },
                                modifier = Modifier.size(34.dp).testTag("bubble_bookmark_button")
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "حفظ في المفضلة" else "Bookmark reply",
                                    tint = if (isBookmarked) accentGold else secondaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptics.performLightTap()
                                    val personaTitle = if (isPureGeminiPersona) {
                                        "Google Gemini"
                                    } else if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                        "الملك رمسيس الثاني"
                                    } else {
                                        "King Ramses II"
                                    }
                                    onShareCardClick(message.text, personaTitle)
                                },
                                modifier = Modifier.size(34.dp).testTag("bubble_share_card_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "مشاركة كبطاقة" else "Share as card",
                                    tint = accentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptics.performToggleTick()
                                    onSpeakClick(message.text)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .testTag("bubble_speak_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isSpeaking) {
                                        if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "إيقاف الكلام" else "Stop speaking"
                                    } else {
                                        if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "استماع للنص" else "Listen to response"
                                    },
                                    tint = if (isSpeaking) {
                                        Color(0xFFEF4444)
                                    } else if (isPureGeminiPersona) {
                                        accentSapphire
                                    } else {
                                        accentGold
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptics.performLightTap()
                                    val copied = runCatching {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clip = ClipData.newPlainText("Gemini Response", message.text)
                                        clipboard?.setPrimaryClip(clip) != null
                                    }.getOrDefault(false)
                                    if (copied) {
                                        val toastMsg = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "تم نسخ النص" else "Copied text"
                                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "نسخ النص" else "Copy text",
                                    tint = secondaryText,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val generatedImageBitmap = remember(message.imageBase64) {
                        val b64 = message.imageBase64
                        if (b64.isNullOrBlank()) {
                            null
                        } else {
                            try {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            } catch (_: Throwable) {
                                null
                            }
                        }
                    }

                    val isGeneratingImageStream = message.id.startsWith("streaming_") &&
                        generatedImageBitmap == null &&
                        (message.text.startsWith("🎨") || message.text.startsWith("🔍"))

                    if (isGeneratingImageStream) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("chat_image_generating_indicator")
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = accentGold,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = message.text,
                                fontFamily = AmiriFontFamily,
                                fontSize = 15.sp,
                                color = primaryText,
                                lineHeight = 24.sp
                            )
                        }
                    } else {
                        if (generatedImageBitmap != null) {
                            val b64Data = message.imageBase64.orEmpty()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(
                                        1.1.dp,
                                        Color(0xFFF3F4F6).copy(alpha = 0.55f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .clickable { showFullGeneratedImage = true }
                            ) {
                                Image(
                                    bitmap = generatedImageBitmap,
                                    contentDescription = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                        "صورة موثقة من المراجع والإنترنت"
                                    } else {
                                        "Verified image from references and web"
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 320.dp)
                                        .testTag("chat_generated_image"),
                                    contentScale = ContentScale.Crop
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(12.dp),
                                            tintColor = Color(0xFFF3F4F6),
                                            topAlpha = 0.36f,
                                            bottomAlpha = 0.18f,
                                            elevated = true
                                        )
                                        .clickable { onShareGeneratedImageClick(b64Data) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("bubble_share_image_button")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "حفظ ومشاركة الصورة" else "Save & share image",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "حفظ / مشاركة" else "Save / Share",
                                            fontFamily = AmiriFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            if (showFullGeneratedImage) {
                                Dialog(onDismissRequest = { showFullGeneratedImage = false }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidGlassSurface(
                                                shape = RoundedCornerShape(24.dp),
                                                tintColor = Color(0xFFF3F4F6),
                                                topAlpha = 0.28f,
                                                bottomAlpha = 0.16f,
                                                borderWidth = 1.2.dp,
                                                elevated = true
                                            )
                                            .padding(12.dp)
                                            .testTag("generated_image_fullscreen_dialog")
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "معاينة الصورة" else "Image Preview",
                                                    fontFamily = AmiriFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    color = primaryText
                                                )
                                                IconButton(
                                                    onClick = { showFullGeneratedImage = false },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Close",
                                                        tint = primaryText
                                                    )
                                                }
                                            }
                                            Image(
                                                bitmap = generatedImageBitmap,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 460.dp)
                                                    .clip(RoundedCornerShape(16.dp)),
                                                contentScale = ContentScale.Fit
                                            )
                                            Button(
                                                onClick = { onShareGeneratedImageClick(b64Data) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFFF3F4F6),
                                                    contentColor = Color(0xFF09090B)
                                                ),
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Share,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (appLanguage == com.example.data.model.AppLanguage.ARABIC) "حفظ أو مشاركة الصورة" else "Save or Share Image",
                                                    fontFamily = AmiriFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (message.text.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }

                        // Message Body
                        if (message.text.isNotBlank()) {
                            Text(
                                text = message.text,
                                fontFamily = AmiriFontFamily,
                                fontSize = 16.sp,
                                color = primaryText,
                                lineHeight = 26.sp
                            )
                        }
                    }

                    // Compact End-Only Sources List (up to 10 sources for Deep Research: Source Name + Page Number)
                    if (message.groundingSources.isNotEmpty()) {
                        val displayedSources = remember(message.groundingSources) {
                            message.groundingSources
                                .distinctBy { source ->
                                    val segs = source.title.split("•").map { it.trim() }.filter { it.isNotEmpty() }
                                    val book = segs.firstOrNull().orEmpty()
                                    val page = segs.firstOrNull {
                                        it.startsWith("الصفحة") ||
                                            it.startsWith("صفحة") ||
                                            it.startsWith("ص.") ||
                                            it.startsWith("ص ") ||
                                            it.startsWith("Page", ignoreCase = true)
                                    }.orEmpty()
                                    if (book.isNotEmpty() || page.isNotEmpty()) "$book|$page" else "${source.title}|${source.uri}"
                                }
                                .take(10)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = RoyalGold.copy(alpha = 0.2f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        val hasBookSource = displayedSources.any {
                            it.uri.startsWith("firestore://") ||
                                it.uri.startsWith("gs://") ||
                                it.uri.startsWith("fileSearchStores/") ||
                                it.uri.startsWith("projects/")
                        }
                        val sourcesHeader = if (hasBookSource) {
                            if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                context.getString(R.string.citations_books_and_search_ar)
                            } else {
                                context.getString(R.string.citations_books_and_search_en)
                            }
                        } else {
                            if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                "المصادر:"
                            } else {
                                "Sources:"
                            }
                        }
                        Text(
                            text = sourcesHeader,
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = RoyalGold.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_sources_list")
                        ) {
                            for (source in displayedSources) {
                                val isCloudBookRef = source.uri.startsWith("firestore://") ||
                                    source.uri.startsWith("gs://") ||
                                    source.uri.startsWith("fileSearchStores/") ||
                                    source.uri.startsWith("projects/")

                                val segments = source.title.split("•").map { it.trim() }.filter { it.isNotEmpty() }
                                val pageSegment = segments.firstOrNull {
                                    it.startsWith("الصفحة") ||
                                        it.startsWith("صفحة") ||
                                        it.startsWith("ص.") ||
                                        it.startsWith("ص ") ||
                                        it.startsWith("Page", ignoreCase = true)
                                }
                                val conciseSourceName = when {
                                    isCloudBookRef && segments.isNotEmpty() ->
                                        segments.firstOrNull { it != pageSegment } ?: source.title
                                    pageSegment != null ->
                                        segments.filterNot { it == pageSegment }.firstOrNull() ?: source.title
                                    else -> source.title
                                }
                                val rawPageNumber = pageSegment
                                    ?.replace(Regex("^(الصفحة|صفحة|ص\\.?|Page)\\s*:?\\s*", RegexOption.IGNORE_CASE), "")
                                    ?.trim()
                                    .orEmpty()
                                val compactPageLabel = if (rawPageNumber.isNotEmpty()) {
                                    if (appLanguage == com.example.data.model.AppLanguage.ARABIC) {
                                        "ص $rawPageNumber"
                                    } else {
                                        "p. $rawPageNumber"
                                    }
                                } else {
                                    pageSegment.orEmpty()
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0x2418181D))
                                        .border(0.5.dp, Color(0xFFF3F4F6).copy(alpha = 0.24f), RoundedCornerShape(7.dp))
                                        .clickable {
                                            if (isCloudBookRef) {
                                                val toastLabel = if (compactPageLabel.isNotBlank()) {
                                                    "📚 $conciseSourceName ($compactPageLabel)"
                                                } else {
                                                    "📚 $conciseSourceName"
                                                }
                                                Toast.makeText(
                                                    context,
                                                    toastLabel,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else if (source.uri.isNotBlank()) {
                                                try {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.uri))
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {
                                                    // Ignore if no browser
                                                }
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (isCloudBookRef) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.Language,
                                            contentDescription = null,
                                            tint = if (isCloudBookRef) RoyalGoldLight.copy(alpha = 0.85f) else EgyptianCyan,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = conciseSourceName,
                                            fontFamily = AmiriFontFamily,
                                            fontSize = 10.5.sp,
                                            color = TextSecondary,
                                            lineHeight = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (compactPageLabel.isNotEmpty()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0x28F59E0B))
                                                .border(0.5.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                                .testTag("citation_page_badge")
                                        ) {
                                            Text(
                                                text = compactPageLabel,
                                                fontFamily = AmiriFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 9.5.sp,
                                                lineHeight = 12.sp,
                                                color = RoyalGoldLight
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
