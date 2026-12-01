package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.PharaonicQuizBank
import com.example.data.model.PharaonicQuizQuestion
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.RoyalGold

@Composable
fun PharaonicQuizDialog(
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    onGenerateAiQuestions: ((List<PharaonicQuizQuestion>, String?) -> Unit) -> Unit,
    onAskRamsesMore: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isArabic = appLanguage == AppLanguage.ARABIC
    var roundQuestions by remember {
        mutableStateOf(PharaonicQuizBank.curatedQuestions.shuffled().take(5))
    }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOptionIndex by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var isCompleted by remember { mutableStateOf(false) }
    var isGeneratingAi by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onDismiss)

    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()
    val accentCyan = LiquidGlassPalette.accentCyan()

    fun restartRound(newPool: List<PharaonicQuizQuestion>) {
        roundQuestions = newPool
        currentIndex = 0
        selectedOptionIndex = null
        score = 0
        streak = 0
        isCompleted = false
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pharaonic_quiz_dialog"),
        color = Color.Transparent,
        contentColor = primaryText
    ) {
        LiquidGlassBackground(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 700.dp)
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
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
                                .size(44.dp)
                                .liquidGlassSurface(
                                    shape = CircleShape,
                                    tintColor = RoyalGold,
                                    topAlpha = 0.30f,
                                    bottomAlpha = 0.14f,
                                    elevated = true
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Quiz,
                                contentDescription = null,
                                tint = accentGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isArabic) "مسابقة رمسيس التفاعلية" else "Pharaonic Knowledge Quiz",
                                fontFamily = if (isArabic) AmiriFontFamily else CinzelFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = accentGold
                            )
                            Text(
                                text = if (isArabic) "اختبر معرفتك بتاريخ مصر وحضارة رمسيس الثاني" else "Test your Egyptology & King Ramses II mastery",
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
                            .testTag("quiz_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق المسابقة" else "Close Quiz",
                            tint = primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Score + Streak + AI Generate Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                tintColor = RoyalGold,
                                topAlpha = 0.20f,
                                bottomAlpha = 0.10f
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (isArabic) "🏆 النقاط: $score/${roundQuestions.size}  •  🔥 سلسلة: $streak" else "🏆 Score: $score/${roundQuestions.size}  •  🔥 Streak: $streak",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = accentGold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                tintColor = Color(0xFFF3F4F6),
                                topAlpha = 0.26f,
                                bottomAlpha = 0.12f,
                                elevated = true
                            )
                            .clickable(enabled = !isGeneratingAi) {
                                isGeneratingAi = true
                                statusNotice = null
                                onGenerateAiQuestions { aiQs, err ->
                                    isGeneratingAi = false
                                    if (aiQs.isNotEmpty()) {
                                        restartRound(aiQs.take(5))
                                        statusNotice = if (isArabic) "✨ تم توليد أسئلة جديدة بواسطة Gemini AI!" else "✨ Fresh questions generated by Gemini AI!"
                                    } else {
                                        statusNotice = err
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("quiz_generate_ai_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isGeneratingAi) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = accentCyan,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = accentCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isArabic) "تحدي AI جديد" else "AI Challenge",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = accentCyan
                                )
                            }
                        }
                    }
                }

                if (statusNotice != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = statusNotice!!,
                        fontFamily = AmiriFontFamily,
                        fontSize = 12.sp,
                        color = accentCyan,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isCompleted) {
                    // Royal Completion Rank Card
                    val rankTitle = PharaonicQuizBank.royalRankTitle(score, roundQuestions.size, isArabic)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(26.dp),
                                tintColor = RoyalGold,
                                topAlpha = 0.28f,
                                bottomAlpha = 0.14f,
                                elevated = true
                            )
                            .padding(22.dp)
                            .testTag("quiz_completed_card"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = accentGold,
                            modifier = Modifier.size(58.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = rankTitle,
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = accentGold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isArabic) {
                                "أجبت بشكل صحيح على $score من أصل ${roundQuestions.size} أسئلة!"
                            } else {
                                "You answered $score out of ${roundQuestions.size} questions correctly!"
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 15.sp,
                            color = primaryText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(16.dp),
                                    tintColor = Color(0xFFF3F4F6),
                                    topAlpha = 0.30f,
                                    bottomAlpha = 0.16f,
                                    elevated = true
                                )
                                .clickable {
                                    restartRound(PharaonicQuizBank.curatedQuestions.shuffled().take(5))
                                }
                                .padding(vertical = 12.dp)
                                .testTag("quiz_play_again_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = primaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isArabic) "جولة جديدة" else "Play New Round",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = primaryText
                                )
                            }
                        }
                    }
                } else {
                    val q = roundQuestions[currentIndex]
                    val options = if (isArabic) q.optionsAr else q.optionsEn
                    val answered = selectedOptionIndex != null

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = RoundedCornerShape(26.dp),
                                tintColor = Color(0xFFF3F4F6),
                                topAlpha = 0.24f,
                                bottomAlpha = 0.12f,
                                elevated = true
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isArabic) q.categoryAr else q.categoryEn,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentCyan
                            )
                            Text(
                                text = "${currentIndex + 1} / ${roundQuestions.size}",
                                fontFamily = CinzelFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = accentGold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (isArabic) q.questionAr else q.questionEn,
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            lineHeight = 26.sp,
                            color = primaryText
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        options.forEachIndexed { idx, optionLabel ->
                            val isSelected = selectedOptionIndex == idx
                            val isCorrect = idx == q.correctIndex
                            val optionTint = when {
                                !answered -> Color(0xFFF3F4F6)
                                isCorrect -> Color(0xFF10B981)
                                isSelected -> Color(0xFFEF4444)
                                else -> Color(0xFF71717A)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .heightIn(min = 48.dp)
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(16.dp),
                                        tintColor = optionTint,
                                        topAlpha = if (answered && (isCorrect || isSelected)) 0.34f else 0.16f,
                                        bottomAlpha = 0.08f,
                                        elevated = answered && (isCorrect || isSelected)
                                    )
                                    .clickable(enabled = !answered) {
                                        selectedOptionIndex = idx
                                        if (idx == q.correctIndex) {
                                            score += 1
                                            streak += 1
                                        } else {
                                            streak = 0
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("quiz_option_$idx"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = optionLabel,
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = if (isSelected || (answered && isCorrect)) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = primaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                if (answered && isCorrect) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF34D399),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (answered) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(LiquidGlassPalette.softChipBackground())
                                    .border(0.8.dp, accentGold.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = if (selectedOptionIndex == q.correctIndex) {
                                        if (isArabic) "✅ إجابة ملكية دقيقة!" else "✅ Royal precision!"
                                    } else {
                                        if (isArabic) "💡 الإجابة الصحيحة:" else "💡 Royal Fact:"
                                    },
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = accentGold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isArabic) q.explanationAr else q.explanationEn,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = primaryText
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(16.dp),
                                            tintColor = RoyalGold,
                                            topAlpha = 0.24f,
                                            bottomAlpha = 0.12f,
                                            elevated = true
                                        )
                                        .clickable {
                                            val askPrompt = if (isArabic) {
                                                "اشرح لي بتفصيل تاريخي شيق: ${q.questionAr}"
                                            } else {
                                                "Tell me more historical details about: ${q.questionEn}"
                                            }
                                            onDismiss()
                                            onAskRamsesMore(askPrompt)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("quiz_ask_ramses_more_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isArabic) "👑 اسأل رمسيس المزيد" else "👑 Ask Ramses More",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = accentGold
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(16.dp),
                                            tintColor = Color(0xFFF3F4F6),
                                            topAlpha = 0.30f,
                                            bottomAlpha = 0.16f,
                                            elevated = true
                                        )
                                        .clickable {
                                            if (currentIndex + 1 < roundQuestions.size) {
                                                currentIndex += 1
                                                selectedOptionIndex = null
                                            } else {
                                                isCompleted = true
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("quiz_next_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (currentIndex + 1 < roundQuestions.size) {
                                            if (isArabic) "السؤال التالي ←" else "Next Question →"
                                        } else {
                                            if (isArabic) "عرض النتيجة 🏆" else "View Rank 🏆"
                                        },
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = primaryText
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
