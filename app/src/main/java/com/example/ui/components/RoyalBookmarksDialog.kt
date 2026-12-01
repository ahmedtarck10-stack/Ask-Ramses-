package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppLanguage
import com.example.data.model.SavedBookmarkEntity
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.LiquidGlassPalette
import com.example.ui.theme.RoyalGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RoyalBookmarksDialog(
    bookmarks: List<SavedBookmarkEntity>,
    appLanguage: AppLanguage = AppLanguage.ARABIC,
    isSpeaking: Boolean = false,
    activeSpokenText: String? = null,
    onSpeakText: (String) -> Unit,
    onShareQuoteCard: (String, String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isArabic = appLanguage == AppLanguage.ARABIC
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(onBack = onDismiss)

    val filtered = remember(bookmarks, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) bookmarks else bookmarks.filter {
            it.text.contains(q, ignoreCase = true) || it.category.contains(q, ignoreCase = true)
        }
    }

    val dateFormatter = remember(isArabic) {
        SimpleDateFormat(
            "yyyy/MM/dd • hh:mm a",
            if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.US
        )
    }

    val primaryText = LiquidGlassPalette.primaryText()
    val secondaryText = LiquidGlassPalette.secondaryText()
    val accentGold = LiquidGlassPalette.accentGold()
    val accentCyan = LiquidGlassPalette.accentCyan()

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("royal_bookmarks_dialog"),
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
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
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
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = accentGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isArabic) "المحفوظات الملكية (${bookmarks.size})" else "Royal Bookmarks (${bookmarks.size})",
                                fontFamily = if (isArabic) AmiriFontFamily else CinzelFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = accentGold
                            )
                            Text(
                                text = if (isArabic) "أبرز الردود والحكم التي حفظتها للرجوع إليها" else "Your saved insights, answers, and royal wisdom",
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
                            .testTag("bookmarks_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = if (isArabic) "إغلاق المحفوظات" else "Close Bookmarks",
                            tint = primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Search bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            tintColor = Color(0xFFF3F4F6),
                            topAlpha = 0.18f,
                            bottomAlpha = 0.08f
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    text = if (isArabic) "ابحث في المحفوظات الملكية..." else "Search saved bookmarks...",
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 13.sp,
                                    color = secondaryText.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 14.sp,
                                    color = primaryText
                                ),
                                cursorBrush = SolidColor(accentGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bookmarks_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp)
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

                Spacer(modifier = Modifier.height(12.dp))

                if (filtered.isEmpty()) {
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
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = accentGold.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    if (isArabic) "لا توجد محفوظات مطابقة" else "No matching bookmarks"
                                } else {
                                    if (isArabic) "المحفوظات الملكية فارغة حالياً" else "No Royal Bookmarks Yet"
                                },
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = primaryText,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isArabic) {
                                    "اضغط على أيقونة الحفظ (🔖) أعلى أي رد من رمسيس أو Gemini لإضافته هنا."
                                } else {
                                    "Tap the bookmark icon (🔖) on any reply from Ramses or Gemini to save it here."
                                },
                                fontFamily = AmiriFontFamily,
                                fontSize = 13.sp,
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
                            .testTag("bookmarks_list"),
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            val isGemini = item.responderPersona == "GEMINI_DEFAULT" || item.responderPersona == "CODE"
                            val formattedDate = remember(item.timestamp, isArabic) {
                                runCatching { dateFormatter.format(Date(item.timestamp)) }.getOrDefault("")
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(22.dp),
                                        tintColor = Color(0xFFF3F4F6),
                                        topAlpha = 0.22f,
                                        bottomAlpha = 0.11f,
                                        elevated = true
                                    )
                                    .padding(14.dp)
                                    .testTag("bookmark_item_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.category.ifBlank {
                                                if (isGemini) "Google Gemini" else if (isArabic) "حكمة رمسيس" else "Ramses Wisdom"
                                            },
                                            fontFamily = AmiriFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (isGemini) accentCyan else accentGold
                                        )
                                        if (formattedDate.isNotEmpty()) {
                                            Text(
                                                text = formattedDate,
                                                fontSize = 10.5.sp,
                                                color = secondaryText
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val isItemSpeaking = isSpeaking && (activeSpokenText == null || activeSpokenText == item.text)
                                        IconButton(
                                            onClick = { onSpeakText(item.text) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(38.dp)
                                                .testTag("bookmark_speak_button_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (isItemSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = if (isItemSpeaking) {
                                                    if (isArabic) "إيقاف الكلام" else "Stop speaking"
                                                } else {
                                                    if (isArabic) "استماع" else "Speak"
                                                },
                                                tint = if (isItemSpeaking) Color(0xFFEF4444) else accentGold,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val personaTitle = if (isGemini) "Google Gemini" else if (isArabic) "الملك رمسيس الثاني" else "King Ramses II"
                                                onShareQuoteCard(item.text, personaTitle)
                                            },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = if (isArabic) "مشاركة كبطاقة" else "Share as card",
                                                tint = accentCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val copied = runCatching {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Ramses Bookmark", item.text)) != null
                                                }.getOrDefault(false)
                                                if (copied) {
                                                    Toast.makeText(
                                                        context,
                                                        if (isArabic) "تم نسخ النص" else "Copied text",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = if (isArabic) "نسخ" else "Copy",
                                                tint = secondaryText,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteBookmark(item.id) },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = if (isArabic) "إزالة من المحفوظات" else "Delete bookmark",
                                                tint = Color(0xFFF87171),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = item.text,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.sp,
                                    color = primaryText,
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
