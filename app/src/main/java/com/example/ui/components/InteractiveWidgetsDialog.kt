package com.example.ui.components

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.PharaonicQuizBank
import com.example.data.model.UserProfile
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.EgyptianCyan
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.PharaonicMidnight
import com.example.ui.theme.RoyalGold
import com.example.widget.RamsesCompanionWidgetProvider
import com.example.widget.RamsesGuestOAuthWidgetProvider
import com.example.widget.RamsesQuickAskWidgetProvider
import com.example.widget.RamsesQuizWidgetProvider
import com.example.widget.RamsesWidgetProvider
import kotlinx.coroutines.delay

@Composable
fun InteractiveWidgetsDialog(
    appLanguage: AppLanguage,
    userProfile: UserProfile,
    isOAuthAuthorized: Boolean,
    selectedGem: String,
    selectedModel: String,
    isSearchGroundingEnabled: Boolean,
    is3DViewMode: Boolean,
    onDismiss: () -> Unit,
    onGoogleOAuthConnect: () -> Unit,
    onSendQuickPrompt: (String) -> Unit,
    onSpeakWisdom: (String) -> Unit,
    onSelectGem: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleSearchGrounding: () -> Unit,
    onToggle3DViewMode: () -> Unit,
    onStartLiveCall: () -> Unit,
    onStartVoiceTyping: () -> Unit,
    onOpen3DArtifacts: () -> Unit,
    onOpenRagDialog: () -> Unit,
    onTriggerDeepResearch: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberRamsesHaptics()
    val isArabic = appLanguage == AppLanguage.ARABIC
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()

    // Live Widget States
    var wisdomIndex by remember { mutableIntStateOf(0) }
    val wisdoms = remember(isArabic) {
        if (isArabic) listOf(
            "«الحكمة ليست في كثرة الكلام، بل في بناء أثرٍ يخلّده الزمن كما خُلِّدت معابد أبو سمبل.»",
            "«معاهدة قادش عام 1259 ق.م كانت أول ميثاق سلام مكتوب في التاريخ البشري.»",
            "«تتعامد الشمس على وجه رمسيس في أبو سمبل مرتين كل عام: 22 فبراير و22 أكتوبر.»",
            "«في بر-رعمسيس اجتمعت العمارة والعلوم لتصنع عاصمة تليق بحضارة السبعة آلاف عام.»"
        ) else listOf(
            "\"True legacy is carved in precision and vision—just as Abu Simbel greets the sun twice a year.\"",
            "\"The Treaty of Kadesh (1259 BCE) stands as humanity's earliest recorded peace accord.\"",
            "\"At Pi-Ramesses, architecture, science, and diplomacy converged into an ancient capital.\"",
            "\"Ask Ramses anytime about Egyptian history, 3D relics, or modern coding & ideas.\""
        )
    }

    var quickPromptIdx by remember { mutableIntStateOf(0) }
    val quickPrompts = remember(isArabic) {
        if (isArabic) RamsesQuickAskWidgetProvider.promptsAr else RamsesQuickAskWidgetProvider.promptsEn
    }

    val quizQuestions = remember { PharaonicQuizBank.curatedQuestions }
    var quizIdx by remember { mutableIntStateOf(0) }
    var quizScore by remember { mutableIntStateOf(0) }
    var quizChosenIdx by remember { mutableStateOf<Int?>(null) }

    // Interactive Royal Pomodoro / Study Focus Timer Widget
    var timerSeconds by remember { mutableIntStateOf(25 * 60) }
    var timerRunning by remember { mutableStateOf(false) }

    LaunchedEffect(timerRunning) {
        while (timerRunning && timerSeconds > 0) {
            delay(1000L)
            timerSeconds--
        }
        if (timerSeconds == 0 && timerRunning) {
            timerRunning = false
            Toast.makeText(
                context,
                if (isArabic) "⏳ انتهت جلسة التركيز الملكية!" else "⏳ Focus session complete!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyFrostedDialogWindowBlur(blurRadiusPx = 42, dimAmount = 0.80f)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
                .frostedModalSurface(
                    shape = RoundedCornerShape(28.dp),
                    tintColor = RoyalGold,
                    borderWidth = 1.4.dp,
                    shadowElevation = 24.dp
                )
                .testTag("interactive_widgets_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(RoyalGold.copy(alpha = 0.22f))
                                .border(1.dp, RoyalGold.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Widgets,
                                contentDescription = null,
                                tint = accentGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isArabic) "مركز الويدجتس التفاعلية" else "Interactive Widgets Center",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = primaryText
                            )
                            Text(
                                text = if (isArabic) "6 ويدجتس حية + تثبيت فوري للشاشة الرئيسية" else "6 live interactive widgets + 1-tap Home Screen pin",
                                fontFamily = AmiriFontFamily,
                                fontSize = 11.5.sp,
                                color = secondaryText
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = primaryText)
                    }
                }

                // WIDGET 1: Personal Google AI Studio Key Quota Widget (1.5M Tokens/Day)
                InteractiveWidgetCard(
                    title = if (isArabic) "1. ويدجت مفتاحك المجاني (1.5M توكن يومياً)" else "1. Personal AI Studio Key Widget (1.5M/day)",
                    accent = Color(0xFF10B981),
                    onPinClick = { requestPinWidget(context, RamsesGuestOAuthWidgetProvider::class.java, isArabic) }
                ) {
                    Text(
                        text = if (isOAuthAuthorized) {
                            if (isArabic) "✅ مفتاح Google AI Studio الشخصي مفعّل على جهازك — 1.5 مليون توكن يومياً على حسابك." else "✅ Personal Google AI Studio key active — 1.5M daily tokens on your account."
                        } else {
                            if (isArabic) "🔑 للزائر: أنشئ مفتاحك المجاني من Google AI Studio والصقه بنقرة واحدة لتحصل على 1.5M توكن يومياً على حسابك فقط." else "🔑 Guest: Create your free Google AI Studio key and paste in 1 tap for 1.5M daily tokens on your own account."
                        },
                        fontFamily = AmiriFontFamily,
                        fontSize = 12.5.sp,
                        color = primaryText,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.performSendPulse()
                                onGoogleOAuthConnect()
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("widget_center_google_oauth_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isOAuthAuthorized) Color(0xFF10B981) else RoyalGold,
                                contentColor = if (isOAuthAuthorized) Color.White else PharaonicMidnight
                            )
                        ) {
                            Icon(
                                imageVector = if (isOAuthAuthorized) Icons.Default.VerifiedUser else Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isOAuthAuthorized) {
                                    if (isArabic) "المفتاح نشط ✓" else "Key Active ✓"
                                } else {
                                    if (isArabic) "🔑 فتح / لصق المفتاح" else "🔑 Set / Paste Key"
                                },
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onTriggerDeepResearch()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.TravelExplore, null, tint = GeminiAzureAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isArabic) "بحث عميق" else "Deep",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = primaryText
                            )
                        }
                    }
                }

                // WIDGET 2: Interactive Pharaonic Live Trivia Quiz Widget
                val currentQuestion = quizQuestions[quizIdx.coerceIn(0, quizQuestions.lastIndex)]
                val options = (if (isArabic) currentQuestion.optionsAr else currentQuestion.optionsEn).take(3)
                InteractiveWidgetCard(
                    title = if (isArabic) "2. ويدجت تحدي رمسيس التفاعلي (🏆 $quizScore)" else "2. Live Pharaonic Quiz Widget (🏆 $quizScore)",
                    accent = RoyalGold,
                    onPinClick = { requestPinWidget(context, RamsesQuizWidgetProvider::class.java, isArabic) }
                ) {
                    Text(
                        text = if (isArabic) currentQuestion.questionAr else currentQuestion.questionEn,
                        fontFamily = AmiriFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = primaryText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    options.forEachIndexed { idx, optLabel ->
                        val isChosen = quizChosenIdx == idx
                        val isRightAnswer = idx == currentQuestion.correctIndex
                        val bgTint = when {
                            quizChosenIdx == null -> Color(0xFFF3F4F6)
                            isRightAnswer -> Color(0xFF10B981)
                            isChosen -> Color(0xFFEF4444)
                            else -> Color(0xFF71717A)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .heightIn(min = 44.dp)
                                .denseOptionCardSurface(
                                    accentColor = bgTint,
                                    isSelected = isChosen || (quizChosenIdx != null && isRightAnswer),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = quizChosenIdx == null) {
                                    haptics.performToggleTick()
                                    quizChosenIdx = idx
                                    if (idx == currentQuestion.correctIndex) quizScore++
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = optLabel,
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.5.sp,
                                color = primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            if (quizChosenIdx != null && isRightAnswer) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (quizChosenIdx != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isArabic) currentQuestion.explanationAr else currentQuestion.explanationEn,
                            fontFamily = AmiriFontFamily,
                            fontSize = 11.5.sp,
                            color = EgyptianCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            quizChosenIdx = null
                            quizIdx = (quizIdx + 1) % quizQuestions.size
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = accentGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "السؤال التالي (${quizIdx + 1}/${quizQuestions.size})" else "Next Question (${quizIdx + 1}/${quizQuestions.size})",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = primaryText
                        )
                    }
                }

                // WIDGET 3: Interactive Quick Ask Carousel Widget
                val currentQuickPrompt = quickPrompts[quickPromptIdx.coerceIn(0, quickPrompts.lastIndex)]
                InteractiveWidgetCard(
                    title = if (isArabic) "3. ويدجت اسأل رمسيس السريع + الصوت" else "3. Quick Ask & Voice Launcher Widget",
                    accent = GeminiAzureAccent,
                    onPinClick = { requestPinWidget(context, RamsesQuickAskWidgetProvider::class.java, isArabic) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { quickPromptIdx = (quickPromptIdx - 1 + quickPrompts.size) % quickPrompts.size },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) { Text("‹", fontWeight = FontWeight.Bold, color = primaryText) }
                        Text(
                            text = currentQuickPrompt,
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = primaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { quickPromptIdx = (quickPromptIdx + 1) % quickPrompts.size },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) { Text("›", fontWeight = FontWeight.Bold, color = primaryText) }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                onDismiss()
                                onSendQuickPrompt(currentQuickPrompt)
                            },
                            modifier = Modifier.weight(1.2f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = PharaonicMidnight)
                        ) {
                            Text(
                                text = if (isArabic) "✨ اسأل الآن" else "✨ Ask",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onStartVoiceTyping()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Mic, null, tint = primaryText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "مايك" else "Mic", fontSize = 11.5.sp, color = primaryText)
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onStartLiveCall()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Phone, null, tint = GeminiAzureAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "مباشر" else "Live", fontSize = 11.5.sp, color = primaryText)
                        }
                    }
                }

                // WIDGET 4: Interactive Companion Controls Widget (Persona + Model + Web Search + 3D)
                InteractiveWidgetCard(
                    title = if (isArabic) "4. ويدجت التحكم الذكي (الشخصية + النموذج + البحث)" else "4. Smart AI Control Deck Widget",
                    accent = GeminiElectricBlue,
                    onPinClick = { requestPinWidget(context, RamsesCompanionWidgetProvider::class.java, isArabic) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val nextGem = if (selectedGem == "RAMSES") "GEMINI_DEFAULT" else "RAMSES"
                                onSelectGem(nextGem)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = RoyalGold)
                        ) {
                            Text(
                                text = if (selectedGem == "RAMSES") "👑 رمسيس" else "✦ Gemini Blue",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = {
                                val models = listOf("gemini-4-hydrogen", "gemini-3.1-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash")
                                val next = models[(models.indexOf(selectedModel) + 1) % models.size]
                                onSelectModel(next)
                            },
                            modifier = Modifier.weight(1.2f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GeminiElectricBlue, contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(selectedModel.replace("gemini-", "G "), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) "البحث المباشر عبر الويب" else "Live Web Search",
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.5.sp,
                            color = primaryText
                        )
                        Switch(
                            checked = isSearchGroundingEnabled,
                            onCheckedChange = { onToggleSearchGrounding() },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RoyalGold)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) "عرض المجسم الملكي 3D" else "Royal 3D Stage",
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.5.sp,
                            color = primaryText
                        )
                        Switch(
                            checked = is3DViewMode,
                            onCheckedChange = { onToggle3DViewMode() },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = GeminiAzureAccent)
                        )
                    }
                }

                // WIDGET 5: Daily Pharaoh Wisdom + Speak Widget
                val wisdomText = wisdoms[wisdomIndex % wisdoms.size]
                InteractiveWidgetCard(
                    title = if (isArabic) "5. ويدجت حكمة اليوم التفاعلي + النطق" else "5. Daily Pharaoh Wisdom + Voice Widget",
                    accent = EgyptianCyan,
                    onPinClick = { requestPinWidget(context, RamsesWidgetProvider::class.java, isArabic) }
                ) {
                    Text(
                        text = wisdomText,
                        fontFamily = AmiriFontFamily,
                        fontSize = 13.sp,
                        color = primaryText,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { wisdomIndex = (wisdomIndex + 1) % wisdoms.size },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = accentGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "حكمة جديدة" else "Next Wisdom", fontSize = 12.sp, color = primaryText)
                        }
                        Button(
                            onClick = { onSpeakWisdom(wisdomText) },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EgyptianCyan, contentColor = PharaonicMidnight)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "استماع" else "Speak", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // WIDGET 6: Interactive Royal Study/Focus Timer + 3D & RAG Explorer Widget
                val mins = timerSeconds / 60
                val secs = timerSeconds % 60
                val timeFormatted = "%02d:%02d".format(mins, secs)
                InteractiveWidgetCard(
                    title = if (isArabic) "6. ويدجت مؤقت التركيز الملكي ومعرض 3D" else "6. Royal Focus Timer & 3D Explorer Widget",
                    accent = Color(0xFFA855F7),
                    onPinClick = null
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, null, tint = Color(0xFFC084FC), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = timeFormatted,
                                fontFamily = CinzelFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = primaryText
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { timerRunning = !timerRunning },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (timerRunning) Color(0xFFEF4444) else Color(0xFF10B981),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(if (timerRunning) Icons.Default.Stop else Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (timerRunning) (if (isArabic) "إيقاف" else "Pause") else (if (isArabic) "بدء" else "Start"),
                                    fontSize = 12.sp
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    timerRunning = false
                                    timerSeconds = if (timerSeconds == 25 * 60) 5 * 60 else 25 * 60
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (timerSeconds == 25 * 60) "5m" else "25m", fontSize = 12.sp, color = primaryText)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpen3DArtifacts()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ViewInAr, null, tint = accentGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "الآثار 3D" else "3D Relics", fontSize = 12.sp, color = primaryText)
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenRagDialog()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isArabic) "📚 الكتب RAG" else "📚 RAG Books", fontSize = 12.sp, color = primaryText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveWidgetCard(
    title: String,
    accent: Color,
    onPinClick: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    val primaryText = LiquidGlassPalette.primaryText()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = RoundedCornerShape(20.dp),
                tintColor = accent,
                topAlpha = 0.16f,
                bottomAlpha = 0.08f,
                borderWidth = 1.dp
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = accent,
                modifier = Modifier.weight(1f)
            )
            if (onPinClick != null) {
                IconButton(
                    onClick = onPinClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddToHomeScreen,
                        contentDescription = "Pin widget to home screen",
                        tint = primaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        content()
    }
}

private fun requestPinWidget(
    context: Context,
    providerClass: Class<*>,
    isArabic: Boolean
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, providerClass)
        if (appWidgetManager != null && appWidgetManager.isRequestPinAppWidgetSupported) {
            val requested = appWidgetManager.requestPinAppWidget(provider, null, null)
            if (requested) return
        }
    }
    Toast.makeText(
        context,
        if (isArabic) "يمكنك إضافة هذا الويدجت من شاشة الهاتف الرئيسية ← الويدجتس (Ask Ramses)"
        else "Long-press your Home Screen -> Widgets -> Ask Ramses to add this widget",
        Toast.LENGTH_LONG
    ).show()
}
