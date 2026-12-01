package com.example.ui.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.AppSelfDevConfig
import com.example.data.model.DevStudioStatus
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.GeminiAzureAccent
import com.example.ui.theme.GeminiElectricBlue
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.LocalLiquidGlassLightMode
import com.example.ui.theme.RoyalGold

@Composable
fun AppDevStudioDialog(
    currentConfig: AppSelfDevConfig,
    savedGithubToken: String,
    hasAiCredentials: Boolean,
    status: DevStudioStatus,
    appLanguage: AppLanguage,
    onAnalyzeIssuesWithTokens: (String) -> Unit,
    onApplyLiveConfig: (AppSelfDevConfig) -> Unit,
    onResetLiveConfig: () -> Unit,
    onSaveGithubSettings: (repo: String, branch: String, workflow: String, token: String) -> Unit,
    onPublishPatchToGithub: (issuesText: String, patchContent: String, diagnosis: String, triggerBuild: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isArabic = appLanguage == AppLanguage.ARABIC
    val isLight = LocalLiquidGlassLightMode.current
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val haptics = rememberRamsesHaptics()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = AI Solver & Live Tuning, 1 = GitHub Publish & CI Build
    var issuesInput by remember { mutableStateOf("") }

    var draftBookWeight by remember(currentConfig) { mutableStateOf(currentConfig.deepResearchBookWeightPercent.toFloat()) }
    var draftMaxChunks by remember(currentConfig) { mutableStateOf(currentConfig.deepResearchMaxChunks.toFloat()) }
    var draftBlueIntensity by remember(currentConfig) { mutableStateOf(currentConfig.geminiBlueIntensity) }
    var draftCustomDirective by remember(currentConfig) { mutableStateOf(currentConfig.customSystemPromptAppend) }

    var repoInput by remember(currentConfig) { mutableStateOf(currentConfig.githubOwnerRepo) }
    var branchInput by remember(currentConfig) { mutableStateOf(currentConfig.githubBranch) }
    var workflowInput by remember(currentConfig) { mutableStateOf(currentConfig.githubWorkflowFile) }
    var tokenInput by remember(savedGithubToken) { mutableStateOf(savedGithubToken) }

    val inputSurfaceColor = if (isLight) Color(0xFFE7EEF9) else Color(0xFF0A1428)
    val inputBorderColor = if (isLight) Color(0xFF93C5FD) else Color(0xFF3B82F6).copy(alpha = 0.55f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyFrostedDialogWindowBlur(blurRadiusPx = 42, dimAmount = 0.80f)

        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .imePadding()
                .frostedModalSurface(
                    shape = RoundedCornerShape(28.dp),
                    tintColor = GeminiAzureAccent,
                    borderWidth = 1.4.dp,
                    shadowElevation = 24.dp
                )
                .testTag("dev_studio_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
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
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(GeminiElectricBlue.copy(alpha = 0.24f))
                                .border(1.2.dp, GeminiAzureAccent.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                tint = GeminiAzureAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isArabic) "استوديو تطوير البرنامج بالذكاء" else "In-App AI Self-Dev Studio",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isArabic) {
                                    "إصلاح فوري بالتوكنز • تعديل مباشر • نشر عبر GitHub"
                                } else {
                                    "Fix issues with AI tokens • Live tuning • GitHub CI Publish"
                                },
                                fontFamily = AmiriFontFamily,
                                fontSize = 11.sp,
                                color = secondaryText
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.performLightTap()
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dev_studio_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق" else "Close",
                            tint = primaryText
                        )
                    }
                }

                // Navigation Tabs (pinned cleanly above scroll area)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .denseOptionCardSurface(
                                accentColor = GeminiElectricBlue,
                                isSelected = selectedTab == 0,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .testTag("dev_studio_tab_solver")
                            .clickable {
                                haptics.performToggleTick()
                                selectedTab = 0
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (selectedTab == 0) GeminiAzureAccent else secondaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (isArabic) "التطوير الفوري بالتوكنز" else "Live AI Solver",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .denseOptionCardSurface(
                                accentColor = RoyalGold,
                                isSelected = selectedTab == 1,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .testTag("dev_studio_tab_github")
                            .clickable {
                                haptics.performToggleTick()
                                selectedTab = 1
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RocketLaunch,
                                contentDescription = null,
                                tint = if (selectedTab == 1) RoyalGold else secondaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (isArabic) "البناء والنشر (GitHub)" else "GitHub Build & Publish",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (selectedTab == 0) {
                    // Status Badge if updates were applied previously
                    if (currentConfig.appliedUpdatesCount > 0 || currentConfig.lastDevLogSummary.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .denseOptionCardSurface(
                                    accentColor = Color(0xFF10B981),
                                    isSelected = true,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isArabic) {
                                        "تم تطبيق ${currentConfig.appliedUpdatesCount} تطوير مباشر على البرنامج • ${currentConfig.lastDevLogSummary.take(80)}"
                                    } else {
                                        "${currentConfig.appliedUpdatesCount} live updates active • ${currentConfig.lastDevLogSummary.take(80)}"
                                    },
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 11.5.sp,
                                    color = primaryText
                                )
                            }
                        }
                    }

                    // 1. Issue Input Area ("مشكلة 1 2 3 اشتغل وصلحها")
                    Text(
                        text = if (isArabic) {
                            "اكتب المشكلات أو التحسينات المطلوبة (مثال: 1.. 2.. 3..):"
                        } else {
                            "Describe issues 1, 2, 3 or new improvements to engineer:"
                        },
                        fontFamily = AmiriFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = primaryText
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(inputSurfaceColor)
                            .border(1.2.dp, inputBorderColor, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        if (issuesInput.isEmpty()) {
                            Text(
                                text = if (isArabic) {
                                    "1. اجعل تقارير البحث العميق أطول مع اعتماد 90% على الكتب\n2. أضف توجيه أكاديمي مخصص للردود\n3. زوّد حدة اللون الأزرق في وضع جيمناي"
                                } else {
                                    "1. Prioritize uploaded books (90%) in Deep Research\n2. Add custom academic system prompt rules\n3. Boost Gemini cobalt-blue visual intensity"
                                },
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                        BasicTextField(
                            value = issuesInput,
                            onValueChange = { issuesInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dev_studio_issues_input"),
                            textStyle = TextStyle(
                                fontFamily = AmiriFontFamily,
                                fontSize = 13.5.sp,
                                color = primaryText
                            ),
                            cursorBrush = SolidColor(GeminiAzureAccent)
                        )
                    }

                    Button(
                        onClick = {
                            if (issuesInput.isBlank()) {
                                Toast.makeText(
                                    context,
                                    if (isArabic) "اكتب المشكلة أو التعديل المطلوب أولاً" else "Enter the issues or requested improvements first",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                haptics.performSendPulse()
                                onAnalyzeIssuesWithTokens(issuesInput)
                            }
                        },
                        enabled = status !is DevStudioStatus.Analyzing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dev_studio_analyze_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GeminiElectricBlue,
                            contentColor = Color.White
                        )
                    ) {
                        if (status is DevStudioStatus.Analyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = status.message,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isArabic) {
                                    if (hasAiCredentials) "تحليل وحل المشاكل بالتوكنز (Gemini)" else "تحليل وإعداد خطة الإصلاح (AI)"
                                } else {
                                    "Analyze & Fix Using Tokens (Gemini)"
                                },
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }

                    // Show AI Result Card if Ready or Error
                    when (status) {
                        is DevStudioStatus.Ready -> {
                            val res = status.result
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = GeminiAzureAccent,
                                        isSelected = true,
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                    .padding(14.dp)
                                    .testTag("dev_studio_analysis_result")
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isArabic) "خطة الإصلاح والتعديل البرمجي الجاهزة:" else "Generated Fix Plan & Code Patch:",
                                        fontFamily = AmiriFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = GeminiAzureAccent
                                    )
                                    Text(
                                        text = res.diagnosisSummary,
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 12.5.sp,
                                        color = primaryText,
                                        lineHeight = 19.sp
                                    )

                                    if (res.kotlinCodePatch.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFF060B16))
                                                .border(0.9.dp, GeminiAzureAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = res.kotlinCodePatch.take(1200),
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.5.sp,
                                                color = Color(0xFFBAE6FD),
                                                lineHeight = 15.sp
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (res.suggestedConfig != null) {
                                            Button(
                                                onClick = {
                                                    haptics.performSendPulse()
                                                    val cfg = res.suggestedConfig.copy(
                                                        githubOwnerRepo = repoInput.trim(),
                                                        githubBranch = branchInput.trim().ifBlank { "main" },
                                                        githubWorkflowFile = workflowInput.trim().ifBlank { "android.yml" },
                                                        lastDevLogSummary = issuesInput.trim().take(120),
                                                        appliedUpdatesCount = currentConfig.appliedUpdatesCount + 1
                                                    )
                                                    onApplyLiveConfig(cfg)
                                                    Toast.makeText(
                                                        context,
                                                        if (isArabic) "تم تطبيق التطوير الفوري على التطبيق!" else "Live development changes applied!",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("dev_studio_apply_live_button"),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF10B981),
                                                    contentColor = Color.White
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Build,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (isArabic) "تطبيق التعديلات فوراً" else "Apply Live Now",
                                                    fontFamily = AmiriFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                haptics.performLightTap()
                                                selectedTab = 1
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, RoyalGold.copy(alpha = 0.7f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Code,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isArabic) "دفع وبناء APK" else "Push & Build",
                                                fontFamily = AmiriFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        is DevStudioStatus.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = Color(0xFFEF4444),
                                        isSelected = true,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = status.message,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFFFCA5A5)
                                )
                            }
                        }
                        else -> Unit
                    }

                    HorizontalDivider(color = LiquidGlassPalette.subtleDivider())

                    // 2. Direct Live Tunable Controls (Always Accessible)
                    Text(
                        text = if (isArabic) "ضبط خصائص الذكاء والواجهة مباشرة (Live Engine)" else "Live Behavior & Theme Overrides",
                        fontFamily = AmiriFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = primaryText
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isArabic) {
                                "أولوية الاعتماد على الكتب في البحث العميق: ${draftBookWeight.toInt()}%"
                            } else {
                                "Deep Research Book-First Priority: ${draftBookWeight.toInt()}%"
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.sp,
                            color = primaryText
                        )
                        Slider(
                            value = draftBookWeight,
                            onValueChange = { draftBookWeight = it },
                            valueRange = 50f..95f,
                            colors = SliderDefaults.colors(
                                thumbColor = GeminiAzureAccent,
                                activeTrackColor = GeminiElectricBlue
                            )
                        )

                        Text(
                            text = if (isArabic) {
                                "عدد فقرات الكتب في البحث العميق: ${draftMaxChunks.toInt()} فقرة"
                            } else {
                                "Deep Research Book Passages Depth: ${draftMaxChunks.toInt()} chunks"
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.sp,
                            color = primaryText
                        )
                        Slider(
                            value = draftMaxChunks,
                            onValueChange = { draftMaxChunks = it },
                            valueRange = 8f..32f,
                            colors = SliderDefaults.colors(
                                thumbColor = GeminiAzureAccent,
                                activeTrackColor = GeminiElectricBlue
                            )
                        )

                        Text(
                            text = if (isArabic) {
                                "درجة زرقة وضع Gemini: ${(draftBlueIntensity * 100).toInt()}%"
                            } else {
                                "Gemini Blue Theme Intensity: ${(draftBlueIntensity * 100).toInt()}%"
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.sp,
                            color = primaryText
                        )
                        Slider(
                            value = draftBlueIntensity,
                            onValueChange = { draftBlueIntensity = it },
                            valueRange = 0.3f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = GeminiAzureAccent,
                                activeTrackColor = GeminiElectricBlue
                            )
                        )

                        Text(
                            text = if (isArabic) "توجيه برمجي/أكاديمي مضاف لكل ردود الذكاء:" else "Custom Live System Prompt Directive:",
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.sp,
                            color = primaryText
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(inputSurfaceColor)
                                .border(1.dp, inputBorderColor, RoundedCornerShape(14.dp))
                                .padding(10.dp)
                        ) {
                            if (draftCustomDirective.isEmpty()) {
                                Text(
                                    text = if (isArabic) "مثال: اختم كل تحليل بجدول مقارنة وأدلة تاريخية موثقة" else "e.g., Always end deep answers with a comparison matrix",
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 11.5.sp,
                                    color = secondaryText
                                )
                            }
                            BasicTextField(
                                value = draftCustomDirective,
                                onValueChange = { draftCustomDirective = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_studio_custom_directive_input"),
                                textStyle = TextStyle(
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 12.5.sp,
                                    color = primaryText
                                ),
                                cursorBrush = SolidColor(GeminiAzureAccent)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.performSendPulse()
                                onApplyLiveConfig(
                                    currentConfig.copy(
                                        deepResearchBookWeightPercent = draftBookWeight.toInt(),
                                        deepResearchMaxChunks = draftMaxChunks.toInt(),
                                        geminiBlueIntensity = draftBlueIntensity,
                                        customSystemPromptAppend = draftCustomDirective.trim(),
                                        lastDevLogSummary = if (isArabic) "تحديث يدوي مباشر للمعاملات" else "Manual live tuning update",
                                        appliedUpdatesCount = currentConfig.appliedUpdatesCount + 1
                                    )
                                )
                                Toast.makeText(
                                    context,
                                    if (isArabic) "تم حفظ وتطبيق التعديلات فوراً!" else "Live config saved and applied!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dev_studio_save_tunables_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GeminiElectricBlue,
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = if (isArabic) "حفظ وتطبيق مباشر" else "Save & Apply Live",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                haptics.performToggleTick()
                                onResetLiveConfig()
                                Toast.makeText(
                                    context,
                                    if (isArabic) "تمت استعادة الإعدادات الافتراضية" else "Restored default config",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .testTag("dev_studio_reset_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, secondaryText.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = null,
                                tint = primaryText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isArabic) "افتراضي" else "Reset",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                color = primaryText
                            )
                        }
                    }
                } else {
                    // TAB 1: GitHub Self-Commit & CI APK Build Dispatch
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .denseOptionCardSurface(
                                accentColor = RoyalGold,
                                isSelected = false,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = if (isArabic) {
                                "للامتثال لأمان أندرويد، يتم تطبيق تعديلات الذكاء والواجهة والبحث العميق لحظياً داخل التطبيق، بينما تُرفع تعديلات الكود البرمجي (Kotlin/Compose) إلى مستودع GitHub لتشغيل بناء APK جديد ونشره دون الحاجة للرجوع إلى Google AI Studio."
                            } else {
                                "To comply with Android security & Play policies, behavioral/UI tuning applies instantaneously on-device, while Kotlin/Compose code patches push to your GitHub repo and trigger GitHub Actions CI to compile & publish updated APKs."
                            },
                            fontFamily = AmiriFontFamily,
                            fontSize = 11.5.sp,
                            color = secondaryText,
                            lineHeight = 18.sp
                        )
                    }

                    @Composable
                    fun StudioField(
                        label: String,
                        value: String,
                        onValueChange: (String) -> Unit,
                        placeholder: String,
                        isSecret: Boolean = false,
                        tag: String
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = label,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = primaryText
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(inputSurfaceColor)
                                    .border(1.dp, inputBorderColor, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (value.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = secondaryText
                                    )
                                }
                                BasicTextField(
                                    value = value,
                                    onValueChange = onValueChange,
                                    singleLine = true,
                                    visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 24.dp)
                                        .testTag(tag),
                                    textStyle = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.5.sp,
                                        color = primaryText
                                    ),
                                    cursorBrush = SolidColor(GeminiAzureAccent)
                                )
                            }
                        }
                    }

                    StudioField(
                        label = if (isArabic) "مستودع GitHub (owner/repo):" else "GitHub Repository (owner/repo):",
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        placeholder = "username/ramses-ai-android",
                        tag = "dev_studio_github_repo_input"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            StudioField(
                                label = if (isArabic) "الفرع (Branch):" else "Branch:",
                                value = branchInput,
                                onValueChange = { branchInput = it },
                                placeholder = "main",
                                tag = "dev_studio_github_branch_input"
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            StudioField(
                                label = if (isArabic) "ملف البناء (Workflow):" else "Workflow File:",
                                value = workflowInput,
                                onValueChange = { workflowInput = it },
                                placeholder = "android.yml",
                                tag = "dev_studio_github_workflow_input"
                            )
                        }
                    }

                    StudioField(
                        label = if (isArabic) "رمز وصول GitHub (مشفر محلياً):" else "GitHub Personal Access Token (Encrypted):",
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        placeholder = "ghp_xxxxxxxxxxxxxxxxxxxx",
                        isSecret = true,
                        tag = "dev_studio_github_token_input"
                    )

                    OutlinedButton(
                        onClick = {
                            haptics.performLightTap()
                            onSaveGithubSettings(repoInput, branchInput, workflowInput, tokenInput)
                            Toast.makeText(
                                context,
                                if (isArabic) "تم حفظ إعدادات GitHub مشفرة بنجاح" else "Saved encrypted GitHub settings",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dev_studio_save_github_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GeminiAzureAccent.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = if (isArabic) "حفظ ربط المستودع والتوكن المشفر" else "Save Encrypted Repo Credentials",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = primaryText
                        )
                    }

                    val readyPatch = (status as? DevStudioStatus.Ready)?.result?.kotlinCodePatch.orEmpty()
                    val readySummary = (status as? DevStudioStatus.Ready)?.result?.diagnosisSummary
                        ?: currentConfig.lastDevLogSummary.ifBlank { "Manual Dev Patch" }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.performSendPulse()
                                onSaveGithubSettings(repoInput, branchInput, workflowInput, tokenInput)
                                onPublishPatchToGithub(
                                    issuesInput.ifBlank { readySummary },
                                    readyPatch.ifBlank { "// Tuned Live Config Snapshot:\n${currentConfig.toJsonString()}" },
                                    readySummary,
                                    false
                                )
                            },
                            enabled = status !is DevStudioStatus.Publishing,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dev_studio_push_github_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GeminiElectricBlue,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "رفع التعديل" else "Push Patch",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }

                        Button(
                            onClick = {
                                haptics.performSendPulse()
                                onSaveGithubSettings(repoInput, branchInput, workflowInput, tokenInput)
                                onPublishPatchToGithub(
                                    issuesInput.ifBlank { readySummary },
                                    readyPatch.ifBlank { "// Build & Publish Trigger\n${currentConfig.toJsonString()}" },
                                    readySummary,
                                    true
                                )
                            },
                            enabled = status !is DevStudioStatus.Publishing,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dev_studio_publish_apk_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = Color(0xFF09090B)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.RocketLaunch,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) "بناء ونشر APK" else "Build & Publish",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    when (status) {
                        is DevStudioStatus.Publishing -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = GeminiAzureAccent,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = status.message,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 12.sp,
                                    color = primaryText
                                )
                            }
                        }

                        is DevStudioStatus.Published -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = Color(0xFF10B981),
                                        isSelected = true,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = status.message,
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 12.5.sp,
                                        color = primaryText
                                    )
                                    if (status.htmlUrl.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(status.htmlUrl)))
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34D399))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInBrowser,
                                                contentDescription = null,
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isArabic) "فتح GitHub Releases / Actions" else "Open GitHub Releases / Actions",
                                                fontFamily = CinzelFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = Color(0xFF34D399)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        is DevStudioStatus.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .denseOptionCardSurface(
                                        accentColor = Color(0xFFEF4444),
                                        isSelected = true,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = status.message,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFFFCA5A5)
                                )
                            }
                        }
                        else -> Unit
                    }
                }
                }
            }
        }
    }
}
