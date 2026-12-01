package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.LiquidGlassSemiWhite
import com.example.ui.theme.RoyalGoldLight

@Composable
fun RamsesHeader(
    isOAuthAuthorized: Boolean = false,
    userProfile: com.example.data.model.UserProfile = com.example.data.model.UserProfile(),
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    selectedModelName: String = "gemini-3.1-flash-lite",
    onModelClick: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onProfileClick: () -> Unit,
    onVoiceCallClick: () -> Unit = {},
    onOpen3DArtifactsClick: () -> Unit = {},
    is3DAvatarMode: Boolean = true,
    onToggle3DAvatarMode: () -> Unit = {},
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isArabic = appLanguage == AppLanguage.ARABIC
    val isGeminiBlue = com.example.ui.theme.LocalGeminiBlueMode.current
    val capsuleTint = if (isGeminiBlue) com.example.ui.theme.GeminiAzureAccent else LiquidGlassSemiWhite
    val primaryText = com.example.ui.theme.LiquidGlassPalette.primaryText()
    val accentGold = com.example.ui.theme.LiquidGlassPalette.accentGold()
    val haptics = rememberRamsesHaptics()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Floating Liquid Glass 3-Bars Menu Pill
        IconButton(
            onClick = {
                haptics.performLightTap()
                onMenuClick()
            },
            modifier = Modifier
                .size(48.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    tintColor = capsuleTint,
                    topAlpha = 0.28f,
                    bottomAlpha = 0.14f,
                    borderWidth = 1.dp,
                    elevated = true
                )
                .testTag("menu_button")
        ) {
            Icon(
                imageVector = Icons.Default.Menu,
                contentDescription = if (isArabic) "القائمة والإعدادات" else "Menu & Settings",
                tint = primaryText,
                modifier = Modifier.size(22.dp)
            )
        }

        // 2. Center Floating Apple Liquid Glass Capsule ("اسأل رمسيس" + Interactive Model Pill)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 10.dp)
                .heightIn(min = 48.dp)
                .liquidGlassSurface(
                    shape = LiquidGlassDefaults.PillShape,
                    tintColor = capsuleTint,
                    topAlpha = 0.30f,
                    bottomAlpha = 0.15f,
                    borderWidth = 1.dp,
                    elevated = true
                )
                .clickable(onClick = {
                    haptics.performLightTap()
                    onModelClick()
                })
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = if (isArabic) {
                        "تبديل نموذج الذكاء الاصطناعي، النموذج الحالي $selectedModelName"
                    } else {
                        "Select AI model, current model $selectedModelName"
                    }
                }
                .testTag("header_model_selector_capsule")
        ) {
            Text(
                text = if (isArabic) "اسأل رمسيس" else "Ask Ramses",
                fontFamily = if (isArabic) AmiriFontFamily else CinzelFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.width(8.dp))

            Image(
                painter = painterResource(id = R.drawable.ramses_user_photo),
                contentDescription = null,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.2.dp,
                        color = LiquidGlassSemiWhite.copy(alpha = 0.72f),
                        shape = CircleShape
                    ),
                contentScale = ContentScale.Crop
            )
        }

        // 3. Floating Liquid Glass Profile Avatar Pill
        Box(
            modifier = Modifier
                .size(48.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    tintColor = LiquidGlassSemiWhite,
                    topAlpha = 0.22f,
                    bottomAlpha = 0.09f,
                    borderWidth = 1.dp,
                    elevated = true
                )
                .clickable(onClick = {
                    haptics.performLightTap()
                    onProfileClick()
                })
                .semantics {
                    role = Role.Button
                    contentDescription = if (isArabic) "الملف الشخصي والحسابات" else "Profile & Account"
                }
                .testTag("profile_button"),
            contentAlignment = Alignment.Center
        ) {
            UserAccountAvatar(
                userProfile = userProfile,
                hasOAuthSession = isOAuthAuthorized,
                size = 38.dp,
                contentDescription = if (isArabic) "الملف الشخصي والحسابات" else "Profile & Account"
            )
        }
    }
}
