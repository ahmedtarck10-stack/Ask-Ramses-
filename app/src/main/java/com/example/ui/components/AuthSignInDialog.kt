package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.AuthProvider
import com.example.data.model.UserProfile
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.EgyptianCyan
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.LocalLiquidGlassLightMode
import com.example.ui.theme.PharaonicMidnight
import com.example.ui.theme.RoyalGold

@Composable
fun GoogleLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            size = Size(w, h)
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = 0f,
            sweepAngle = 90f,
            useCenter = true,
            size = Size(w, h)
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 90f,
            sweepAngle = 90f,
            useCenter = true,
            size = Size(w, h)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.3f,
            center = Offset(w / 2f, h / 2f)
        )
        drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(w * 0.45f, h * 0.4f),
            size = Size(w * 0.5f, h * 0.2f)
        )
    }
}

@Composable
fun AuthSignInDialog(
    userProfile: UserProfile,
    isOAuthAuthorized: Boolean = false,
    savedGeminiApiKey: String = "",
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    onSaveGeminiApiKey: (String) -> Boolean = { false },
    onClearGeminiApiKey: () -> Unit = {},
    onSignInWithGoogle: (email: String, name: String) -> Unit,
    onSignInWithApple: (email: String, name: String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    isSigningIn: Boolean = false,
    authErrorMessage: String? = null,
    onGoogleSignInClick: () -> Unit = {},
    onAuthorizeOAuthClick: () -> Unit = {},
    onUpdateLocalProfile: (displayName: String, avatarUri: Uri?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val isArabic = appLanguage == AppLanguage.ARABIC
    var editableDisplayName by remember(userProfile.displayName) {
        mutableStateOf(
            if (userProfile.displayName == "زائر ملكي" || userProfile.displayName == "Royal Guest") "" else userProfile.displayName
        )
    }
    var apiKeyInput by remember(savedGeminiApiKey) { mutableStateOf(savedGeminiApiKey) }
    var isKeyVisible by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUpdateLocalProfile(editableDisplayName.ifBlank { userProfile.displayName }, uri)
            Toast.makeText(
                context,
                if (isArabic) "تم تحديث صورة الحساب بنجاح" else "Profile avatar updated",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val isLightMode = LocalLiquidGlassLightMode.current
    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()
    val hasPersonalKey = savedGeminiApiKey.isNotBlank() || isOAuthAuthorized

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyFrostedDialogWindowBlur()
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 620.dp)
                .imePadding()
                .padding(horizontal = 6.dp, vertical = 10.dp)
                .frostedModalSurface(
                    shape = RoundedCornerShape(24.dp),
                    tintColor = RoyalGold,
                    borderWidth = 1.25.dp,
                    shadowElevation = 20.dp
                )
                .testTag("auth_sign_in_dialog_card"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("auth_dialog_scroll")
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Compact Header + Inline Profile Avatar Bar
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
                                .clickable {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("change_profile_photo_button"),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            UserAccountAvatar(
                                userProfile = userProfile,
                                hasOAuthSession = userProfile.isSignedIn,
                                size = 46.dp,
                                contentDescription = if (isArabic) "صورة حساب المستخدم" else "User profile avatar"
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(RoyalGold)
                                    .border(1.dp, PharaonicMidnight, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddAPhoto,
                                    contentDescription = if (isArabic) "تغيير صورة الحساب" else "Change photo",
                                    tint = PharaonicMidnight,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile.displayName,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    hasPersonalKey -> if (isArabic) "✅ مفتاحك الشخصي نشط (1.5M/يوم)" else "✅ Personal key active (1.5M/day)"
                                    userProfile.email != null -> userProfile.email
                                    else -> if (isArabic) "تسجيل الدخول وتفعيل الحساب" else "Sign in & activate account"
                                },
                                fontFamily = AmiriFontFamily,
                                fontSize = 11.5.sp,
                                color = if (hasPersonalKey) Color(0xFF10B981) else accentGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق" else "Close",
                            tint = secondaryText
                        )
                    }
                }

                // 2. Wide, Compact Personal Google AI Studio Key Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (hasPersonalKey) Color(0x1810B981) else RoyalGold.copy(alpha = 0.11f)
                        )
                        .border(
                            1.1.dp,
                            if (hasPersonalKey) Color(0xFF10B981).copy(alpha = 0.50f) else RoyalGold.copy(alpha = 0.50f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("personal_api_key_section"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (hasPersonalKey) Icons.Default.VerifiedUser else Icons.Default.Key,
                                contentDescription = null,
                                tint = if (hasPersonalKey) Color(0xFF10B981) else accentGold,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (isArabic) "مفتاح Google AI Studio الشخصي" else "Personal Google AI Studio Key",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (isArabic) "1.5M/يوم بحسابك" else "1.5M/day yours",
                            fontFamily = AmiriFontFamily,
                            fontSize = 11.sp,
                            color = secondaryText,
                            maxLines = 1
                        )
                    }

                    // Side-by-side Step 1 & Step 2 buttons (reduces vertical height in half)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://aistudio.google.com/apikey")
                                    )
                                    context.startActivity(intent)
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        "https://aistudio.google.com/apikey",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_ai_studio_apikey_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalGold,
                                contentColor = PharaonicMidnight
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isArabic) "1. إنشاء مفتاح" else "1. Get Key",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = clipboard?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                                    .orEmpty()
                                if (clipText.isBlank()) {
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "الحافظة فارغة — انسخ المفتاح أولاً" else "Clipboard empty — copy key first",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else if (onSaveGeminiApiKey(clipText)) {
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "✅ تم لصق وتفعيل المفتاح بنجاح!" else "✅ Personal key activated!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                } else {
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "لم يتم العثور على مفتاح AIza صالح" else "No valid AIza key found",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clipboard_auto_paste_key_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isArabic) "2. لصق وتفعيل" else "2. Auto-Paste",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Inline Manual Input + Save & Clear in a single horizontal Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_api_key_input"),
                            singleLine = true,
                            visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            placeholder = {
                                Text(
                                    text = if (isArabic) "أو الصق AIza..." else "Or paste AIza...",
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 12.sp,
                                    color = secondaryText.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                    Icon(
                                        imageVector = if (isKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (isArabic) "إظهار/إخفاء المفتاح" else "Toggle key visibility",
                                        tint = secondaryText
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accentGold,
                                unfocusedBorderColor = if (isLightMode) Color(0x4D18181B) else Color.White.copy(alpha = 0.25f),
                                focusedTextColor = primaryText,
                                unfocusedTextColor = primaryText,
                                focusedContainerColor = if (isLightMode) Color(0xE6FFFFFF) else Color(0xD91E1E26),
                                unfocusedContainerColor = if (isLightMode) Color(0xCCF4F4F6) else Color(0xBF17171D)
                            )
                        )

                        Button(
                            onClick = {
                                if (onSaveGeminiApiKey(apiKeyInput)) {
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "✅ تم حفظ المفتاح وتفعيله" else "✅ Personal API key saved",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                } else {
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "أدخل مفتاح AIza صالح" else "Enter valid AIza key",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("save_api_key_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF18181B),
                                contentColor = Color(0xFFF3F4F6)
                            )
                        ) {
                            Text(
                                text = if (isArabic) "حفظ" else "Save",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        if (savedGeminiApiKey.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    apiKeyInput = ""
                                    onClearGeminiApiKey()
                                    Toast.makeText(
                                        context,
                                        if (isArabic) "تم مسح المفتاح" else "Key cleared",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("clear_api_key_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = if (isArabic) "مسح المفتاح" else "Clear key",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 3. Compact Name Input + Google Cloud Sync Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = editableDisplayName,
                        onValueChange = { editableDisplayName = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_name_input"),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = if (isArabic) "الاسم..." else "Name...",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.5.sp,
                                color = secondaryText.copy(alpha = 0.7f)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = accentGold,
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentGold,
                            unfocusedBorderColor = if (isLightMode) Color(0x4D18181B) else Color.White.copy(alpha = 0.25f),
                            focusedTextColor = primaryText,
                            unfocusedTextColor = primaryText,
                            focusedContainerColor = if (isLightMode) Color(0xE6FFFFFF) else Color(0xD91E1E26),
                            unfocusedContainerColor = if (isLightMode) Color(0xCCF4F4F6) else Color(0xBF17171D)
                        )
                    )

                    Button(
                        onClick = {
                            if (editableDisplayName.isNotBlank()) {
                                onUpdateLocalProfile(editableDisplayName.trim(), null)
                                Toast.makeText(
                                    context,
                                    if (isArabic) "تم حفظ الاسم" else "Name saved",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                avatarPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("save_local_profile_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF18181B),
                            contentColor = Color(0xFFF3F4F6)
                        )
                    ) {
                        Text(
                            text = if (editableDisplayName.isNotBlank()) (if (isArabic) "حفظ" else "Save") else (if (isArabic) "صورة" else "Photo"),
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                if (userProfile.isSignedIn) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(LiquidGlassPalette.softChipBackground())
                            .border(1.dp, EgyptianCyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = userProfile.email ?: (if (isArabic) "مزامنة السحابة نشطة" else "Cloud Sync Active"),
                            fontFamily = AmiriFontFamily,
                            fontSize = 12.sp,
                            color = primaryText,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(
                            onClick = {
                                onSignOut()
                                Toast.makeText(
                                    context,
                                    if (isArabic) "تم تسجيل الخروج" else "Signed out",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sign_out_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isArabic) "خروج" else "Out",
                                fontFamily = AmiriFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    if (!authErrorMessage.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x26EF4444))
                                .border(1.dp, Color(0x80EF4444), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("google_signin_error_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = authErrorMessage,
                                fontFamily = AmiriFontFamily,
                                fontSize = 11.5.sp,
                                color = primaryText,
                                lineHeight = 16.sp
                            )
                        }
                    }
                    Button(
                        onClick = onGoogleSignInClick,
                        enabled = !isSigningIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("google_signin_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF1F1F1F),
                            disabledContainerColor = Color.White.copy(alpha = 0.72f),
                            disabledContentColor = Color(0xFF1F1F1F)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(17.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF1F1F1F)
                                )
                            } else {
                                GoogleLogo(modifier = Modifier.size(17.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isSigningIn && isArabic -> "جاري تسجيل الدخول بـ Google..."
                                    isSigningIn -> "Signing in with Google..."
                                    isArabic -> "تسجيل دخول Google (مزامنة اختيارية)"
                                    else -> "Sign in with Google (Optional Sync)"
                                },
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = Color(0xFF1F1F1F),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

