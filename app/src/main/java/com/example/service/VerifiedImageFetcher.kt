package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.api.EverydayKnowledgeHelper
import com.example.data.api.GeminiApiClient
import com.example.data.model.AppLanguage
import com.example.data.model.GroundingSource
import com.example.data.model.RagDocument
import com.example.data.model.RetrievedRagPassage
import com.example.data.repository.FirestoreRagRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Fetches verified, factual images strictly from:
 * 1) Local/user-uploaded Reference PDF books (`filesDir/rag_pdfs/{bookId}.pdf`) via `PdfRenderer` at the cited page, OR
 * 2) Verified Internet sources (Arabic & English Wikipedia PageImages + Wikimedia Commons API),
 *    validating MIME types, dimensions, and topic relevance — never hallucinating synthetic artwork.
 */
class VerifiedImageFetcher(
    private val appContext: Context,
    private val httpClient: OkHttpClient = defaultHttpClient
) {
    data class VerifiedImageReply(
        val bitmap: Bitmap?,
        val captionText: String,
        val groundingSources: List<GroundingSource>,
        val originLabel: String,
        val isSuccess: Boolean
    )

    data class WebImageCandidate(
        val title: String,
        val imageUrl: String,
        val pageUrl: String,
        val mimeType: String,
        val width: Int,
        val height: Int,
        val description: String,
        val sourceName: String,
        val relevanceScore: Double
    )

    companion object {
        private const val TAG = "VerifiedImageFetcher"
        private const val MAX_IMAGE_BYTES = 8 * 1024 * 1024 // 8 MB safety ceiling
        private const val MAX_DECODED_DIM = 1280
        private const val MIN_VALID_WIDTH = 160
        private const val MIN_VALID_HEIGHT = 140
        private const val USER_AGENT = "AskRamesesAndroid/2.0 (Educational Egyptology & Research)"

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        private const val ARABIC_PHOTO_WORD = "(?:صورة|صوره|صور|شكل)"
        private const val ARABIC_LINK_PREP = "(?:\\s+(?:حقيقية|حقيقيه|موثقة|موثقه|جميلة|جميله|واضحة|واضحه|بتاعة|بتاعت|بتاع))?(?:\\s+(?:عن|من|إلى|الى|لـ|على))?"

        private val IMAGE_COMMAND_PREFIXES = Regex(
            pattern = "(?i)^\\s*(?:" +
                "(?:عايزك|ممكن|تقدر|لو\\s+سمحت|من\\s+فضلك|هل\\s+يمكن(?:ك)?)\\s+(?:ان(?:ك)?\\s+)?(?:تجيب(?:ي)?\\s*لي|يجيب\\s*لي|جيب\\s*لي|تجيبلي|يجيبلي|ترد\\s+عليا\\s+ب|توريني|تفرجني(?:\\s+على)?|تعرض(?:ي)?\\s*لي|تبعت(?:ي)?\\s*لي|تحضر\\s*لي|تبحث(?:\\s+لي)?\\s+عن|تدور(?:\\s+لي)?\\s+على)\\s*$ARABIC_PHOTO_WORD$ARABIC_LINK_PREP|" +
                "(?:عايز\\s+اشوف|نفسي\\s+اشوف|فرجني\\s+على|فرجني|دور\\s+على|دورلي\\s+على|ابحث\\s+عن|ابحث\\s+لي\\s+عن|تجيب(?:ي)?\\s*لي|يجيب\\s*لي|جيب\\s*لي|تجيبلي|يجيبلي|جيبلي|هات\\s*لي|هاتلي|وريني|ورينا|اعرض(?:ي)?\\s*لي|اعرض|ابعت\\s*لي|ابعتلي|ابعت|اديني|اعطني|ارسل\\s*لي|حطلي|حط\\s+لي)\\s*$ARABIC_PHOTO_WORD$ARABIC_LINK_PREP|" +
                "ارسملي\\s*$ARABIC_PHOTO_WORD|ارسم\\s*$ARABIC_PHOTO_WORD|ارسم|" +
                "اعمللي\\s*$ARABIC_PHOTO_WORD|اعمل\\s*$ARABIC_PHOTO_WORD|" +
                "ولد\\s*$ARABIC_PHOTO_WORD|ولّد\\s*$ARABIC_PHOTO_WORD|توليد\\s*$ARABIC_PHOTO_WORD|" +
                "$ARABIC_PHOTO_WORD$ARABIC_LINK_PREP|" +
                "show\\s+me\\s+(?:a\\s+|the\\s+)?(?:verified\\s+)?(?:real\\s+)?(?:photo|picture|image)\\s+(?:of|for|about)?|" +
                "reply\\s+with\\s+(?:an\\s+)?(?:image|photo|picture)\\s+(?:of|for|about)?|" +
                "search\\s+(?:for\\s+)?(?:an\\s+)?(?:image|photo|picture)\\s+(?:of|for|about)?|" +
                "find\\s+(?:an\\s+)?(?:image|photo|picture)\\s+(?:of|for|about)?|" +
                "get\\s+(?:me\\s+)?(?:an\\s+)?(?:image|photo|picture)\\s+(?:of|for|about)?|" +
                "bring\\s+(?:me\\s+)?(?:an\\s+)?(?:image|photo|picture)\\s+(?:of|for|about)?|" +
                "generate\\s+(?:an\\s+)?image\\s+(?:of|for|about)?|" +
                "image\\s+of|photo\\s+of|picture\\s+of" +
                ")\\s*"
        )

        private val IMAGE_FLUFF_WORDS = Regex(
            "(?i)(?:من\\s+المرجع|من\\s+الكتب|من\\s+النت|على\\s+النت|من\\s+الانترنت|من\\s+الإنترنت|على\\s+الإنترنت|من\\s+جوجل|على\\s+جوجل|من\\s+الويب|وقت\\s+الغروب|بالله\\s+عليك|لو\\s+سمحت|من\\s+فضلك|داخل\\s+البرنامج|في\\s+البرنامج|بتاعة|بتاعت|بتاع|حقيقية|حقيقيه|موثقة|موثقه|الشهير|المعروف|\\bplease\\b|\\bverified\\b|\\breal\\b|\\bauthentic\\b|from\\s+book|from\\s+the\\s+internet|from\\s+internet|from\\s+the\\s+web|from\\s+google)"
        )

        private val REJECTED_FILE_PATTERNS = listOf(
            "commons-logo", "wikidata-logo", "wikipedia-logo", "wikipedia_logo",
            "wikimedia-logo", "wikimedia_logo", "nuvola", "crystal_clear",
            "ambox", "padlock", "question_book", "edit-clear", "disambig", "folder_hex",
            "symbol_", "icon_", "stub", "blue_pencil", "red_pencil", "gnome-", "gtk-",
            "flag_of_", "location_map", "locator_map", "map_of_"
        )

        private val ALLOWED_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

        fun cleanImageSearchQuery(rawPrompt: String): String {
            var cleaned = rawPrompt
                .replace("🖼️", " ")
                .replace("🎨", " ")
                .replace("🏛️", " ")
                .trim()
            repeat(4) {
                cleaned = IMAGE_COMMAND_PREFIXES.replace(cleaned, "").trim()
            }
            cleaned = IMAGE_FLUFF_WORDS.replace(cleaned, " ")
            cleaned = cleaned
                .replace(Regex("^(?:لـ|عن|من|بـ|على)\\s+"), "")
                .replace(Regex("^(?:الشخص\\s+اللي\\s+اسمه|شخص\\s+اسمه|اسمه)\\s+"), "")
                .replace(Regex("^لل(?=\\S{2,})"), "ال")
                .replace(Regex("^ل(?=(?:معبد|تمثال|مقبر|هرم|اهرام|أهرام|متحف|مسل|ملك|ابو|أبو|قصر|وادي|رمسيس|توت|نفرتاري|نفرتيتي|حتشبسوت|خوفو|خفرع|منقرع|اخناتون|أخناتون|تحتمس|سيتي|حورس|أنوبيس|إيزيس|أوزوريس))"), "")
                .replace(Regex("[؟?!.,،؛:\"'«»()\\[\\]{}]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned
        }

        fun expandSearchQueryVariants(cleanedQuery: String): List<String> {
            val variants = linkedSetOf<String>()
            if (cleanedQuery.length < 2) return emptyList()
            variants.add(cleanedQuery)

            // Handle Arabic prepositional 'ل' attached to any person's name (e.g., "لمحمد صلاح" -> "محمد صلاح", "لأحمد زويل" -> "أحمد زويل")
            if (cleanedQuery.startsWith("ل") && !cleanedQuery.startsWith("لل") && cleanedQuery.length >= 4) {
                val withoutLam = cleanedQuery.drop(1).trim()
                if (withoutLam.length >= 2) {
                    variants.add(withoutLam)
                }
            }

            // Strip Arabic/English role or royal prefixes so exact Wikipedia/Wikidata titles match cleanly
            val rolePrefixRegex = Regex(
                "(?i)^(?:الملك|الملكة|الفرعون|الرئيس|الزعيم|الامير|الأمير|الاميرة|الأميرة|اللاعب|الكابتن|النجم|الفنان|الفنانة|الممثل|الممثلة|المطرب|المطربة|العالم|الدكتور|الدكتورة|دكتور|المهندس|الشيخ|الامام|الإمام|الشخص|king|queen|pharaoh|president|player|artist|doctor|dr\\.?|sir)\\s+"
            )
            for (base in variants.toList()) {
                val stripped = rolePrefixRegex.replace(base, "").trim()
                if (stripped.length >= 2 && stripped != base) {
                    variants.add(stripped)
                }
            }
            return variants.toList()
        }

        fun parseWikidataImageTitle(jsonBody: String): String? {
            if (jsonBody.isBlank()) return null
            val entities = JSONObject(jsonBody).optJSONObject("entities") ?: return null
            val keys = entities.keys()
            while (keys.hasNext()) {
                val entityObj = entities.optJSONObject(keys.next()) ?: continue
                val claims = entityObj.optJSONObject("claims") ?: continue
                val p18Arr = claims.optJSONArray("P18") ?: continue
                if (p18Arr.length() == 0) continue
                val fileName = p18Arr.optJSONObject(0)
                    ?.optJSONObject("mainsnak")
                    ?.optJSONObject("datavalue")
                    ?.optString("value")
                    ?.trim()
                    .orEmpty()
                if (fileName.isNotBlank()) return fileName
            }
            return null
        }

        fun parseStartPageNumber(rawPageRange: String?): Int? {
            if (rawPageRange.isNullOrBlank()) return null
            val asciiDigits = rawPageRange
                .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3')
                .replace('٤', '4').replace('٥', '5').replace('٦', '6').replace('٧', '7')
                .replace('٨', '8').replace('٩', '9')
            val match = Regex("\\d+").find(asciiDigits) ?: return null
            return match.value.toIntOrNull()?.takeIf { it >= 1 }
        }

        fun isAcceptableMediaUrl(url: String, mimeType: String, queryText: String = ""): Boolean {
            val lowerUrl = url.lowercase()
            if (!lowerUrl.startsWith("https://") && !lowerUrl.startsWith("http://")) return false
            val pathWithoutQuery = lowerUrl.substringBefore('?')
            if (pathWithoutQuery.endsWith(".svg") || pathWithoutQuery.endsWith(".pdf") ||
                pathWithoutQuery.endsWith(".djvu") || pathWithoutQuery.endsWith(".ogg") ||
                pathWithoutQuery.endsWith(".ogv") || pathWithoutQuery.endsWith(".webm")
            ) {
                return false
            }
            val lowerMime = mimeType.lowercase().trim()
            if (lowerMime.isNotBlank() && lowerMime !in ALLOWED_MIMES) {
                return false
            }
            val fileName = pathWithoutQuery.substringAfterLast('/')
            val lowerQuery = queryText.lowercase()
            val wantsMapOrFlag = lowerQuery.contains("خريطة") || lowerQuery.contains("map") ||
                lowerQuery.contains("علم ") || lowerQuery.contains("flag")
            for (bad in REJECTED_FILE_PATTERNS) {
                if (wantsMapOrFlag && (bad.contains("map") || bad.contains("flag"))) continue
                if (fileName.contains(bad)) return false
            }
            return true
        }

        fun parseWikipediaImageCandidates(
            jsonBody: String,
            query: String,
            wikiLang: String
        ): List<WebImageCandidate> {
            if (jsonBody.isBlank()) return emptyList()
            val pages = JSONObject(jsonBody).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val queryTokens = FirestoreRagRepository.extractSearchTokens(query)
            val candidates = mutableListOf<WebImageCandidate>()

            val keys = pages.keys()
            while (keys.hasNext()) {
                val pageObj = pages.optJSONObject(keys.next()) ?: continue
                val title = pageObj.optString("title").trim()
                if (title.isBlank()) continue
                val extract = pageObj.optString("extract").trim()
                val fullUrl = pageObj.optString("fullurl").trim().ifBlank {
                    "https://$wikiLang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                }

                val origObj = pageObj.optJSONObject("original")
                val thumbObj = pageObj.optJSONObject("thumbnail")
                // Prefer thumb (<= 1280px reliable PNG/JPG rendering on Wikimedia even if original is huge) then original
                val imageUrl = thumbObj?.optString("source")?.takeIf { it.isNotBlank() }
                    ?: origObj?.optString("source")?.takeIf { it.isNotBlank() }
                    ?: continue
                val width = thumbObj?.optInt("width", 0)?.takeIf { it > 0 } ?: origObj?.optInt("width", 0) ?: 0
                val height = thumbObj?.optInt("height", 0)?.takeIf { it > 0 } ?: origObj?.optInt("height", 0) ?: 0

                if (width in 1 until MIN_VALID_WIDTH || height in 1 until MIN_VALID_HEIGHT) continue
                val inferredMime = when {
                    imageUrl.lowercase().contains(".png") -> "image/png"
                    imageUrl.lowercase().contains(".webp") -> "image/webp"
                    imageUrl.lowercase().contains(".svg") -> "image/svg+xml"
                    else -> "image/jpeg"
                }
                if (!isAcceptableMediaUrl(imageUrl, inferredMime, query)) continue

                val rankIdx = pageObj.optInt("index", 10)
                val normTitle = FirestoreRagRepository.normalizeSearchText(title)
                val normExtract = FirestoreRagRepository.normalizeSearchText(extract)
                var score = (10 - rankIdx).coerceAtLeast(1) * 2.0
                if (normTitle.contains(FirestoreRagRepository.normalizeSearchText(query))) score += 12.0
                for (tok in queryTokens) {
                    if (normTitle.contains(tok)) score += 6.0
                    if (normExtract.contains(tok)) score += 2.5
                }
                if (width >= 600) score += 2.0

                candidates.add(
                    WebImageCandidate(
                        title = title,
                        imageUrl = imageUrl,
                        pageUrl = fullUrl,
                        mimeType = inferredMime,
                        width = width,
                        height = height,
                        description = extract.take(420),
                        sourceName = if (wikiLang == "ar") "ويكيبيديا العربية" else "Wikipedia",
                        relevanceScore = score
                    )
                )
            }
            return candidates.sortedByDescending { it.relevanceScore }
        }

        fun parseCommonsImageCandidates(
            jsonBody: String,
            query: String
        ): List<WebImageCandidate> {
            if (jsonBody.isBlank()) return emptyList()
            val pages = JSONObject(jsonBody).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val queryTokens = FirestoreRagRepository.extractSearchTokens(query)
            val candidates = mutableListOf<WebImageCandidate>()

            val keys = pages.keys()
            while (keys.hasNext()) {
                val pageObj = pages.optJSONObject(keys.next()) ?: continue
                val fileTitle = pageObj.optString("title").removePrefix("File:").trim()
                val fullUrl = pageObj.optString("fullurl").trim().ifBlank {
                    "https://commons.wikimedia.org/wiki/File:${URLEncoder.encode(fileTitle.replace(' ', '_'), "UTF-8")}"
                }
                val imgInfo = pageObj.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = imgInfo.optString("mime").trim().lowercase()
                val imageUrl = imgInfo.optString("thumburl").takeIf { it.isNotBlank() }
                    ?: imgInfo.optString("url").takeIf { it.isNotBlank() }
                    ?: continue
                val width = imgInfo.optInt("thumbwidth", 0).takeIf { it > 0 } ?: imgInfo.optInt("width", 0)
                val height = imgInfo.optInt("thumbheight", 0).takeIf { it > 0 } ?: imgInfo.optInt("height", 0)

                val urlPathLower = imageUrl.lowercase().substringBefore('?')
                val effectiveMime = when {
                    urlPathLower.endsWith(".jpg") || urlPathLower.endsWith(".jpeg") -> "image/jpeg"
                    urlPathLower.endsWith(".png") -> "image/png"
                    urlPathLower.endsWith(".webp") -> "image/webp"
                    urlPathLower.endsWith(".svg") -> "image/svg+xml"
                    else -> mime
                }

                if (width in 1 until MIN_VALID_WIDTH || height in 1 until MIN_VALID_HEIGHT) continue
                if (!isAcceptableMediaUrl(imageUrl, effectiveMime, query)) continue

                val extMeta = imgInfo.optJSONObject("extmetadata")
                val rawDesc = extMeta?.optJSONObject("ImageDescription")?.optString("value").orEmpty()
                val objName = extMeta?.optJSONObject("ObjectName")?.optString("value").orEmpty()
                val cleanDesc = (if (objName.isNotBlank()) "$objName — $rawDesc" else rawDesc)
                    .replace(Regex("<[^>]+>"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(360)

                val normCombined = FirestoreRagRepository.normalizeSearchText("$fileTitle $cleanDesc")
                var score = 4.0
                for (tok in queryTokens) {
                    if (normCombined.contains(tok)) score += 5.0
                }
                if (width >= 700) score += 2.0

                candidates.add(
                    WebImageCandidate(
                        title = fileTitle.substringBeforeLast('.').replace('_', ' '),
                        imageUrl = imageUrl,
                        pageUrl = fullUrl,
                        mimeType = effectiveMime.ifBlank { "image/jpeg" },
                        width = width,
                        height = height,
                        description = cleanDesc,
                        sourceName = "Wikimedia Commons",
                        relevanceScore = score
                    )
                )
            }
            return candidates.sortedByDescending { it.relevanceScore }
        }
    }

    suspend fun fetchVerifiedImageReply(
        prompt: String,
        matchedPassages: List<RetrievedRagPassage>,
        ragDocuments: List<RagDocument>,
        appLanguage: AppLanguage = AppLanguage.ARABIC
    ): VerifiedImageReply = withContext(Dispatchers.IO) {
        val isArabic = appLanguage == AppLanguage.ARABIC
        val cleanedQuery = cleanImageSearchQuery(prompt)
        val prefersBookRef = prompt.contains("مرجع") || prompt.contains("الكتاب") ||
            prompt.contains("صفحة") || prompt.contains("PDF", ignoreCase = true) ||
            prompt.contains("reference", ignoreCase = true) || prompt.contains("book page", ignoreCase = true)

        // 1. Only render Reference Book PDF page first when user explicitly asks for a book/PDF page
        val referenceReply = tryRenderMatchingPdfPage(
            passages = matchedPassages,
            isArabic = isArabic
        )
        if (prefersBookRef && referenceReply != null && referenceReply.bitmap != null) {
            return@withContext referenceReply
        }

        // 2. Build expanded search queries for verified Wikipedia / Wikidata P18 / Wikimedia Commons photographs
        val searchQueries = linkedSetOf<String>()
        if (cleanedQuery.length >= 2) {
            searchQueries.add(cleanedQuery)
        }
        resolveVerifiedEgyptologyAlias(cleanedQuery)?.let { alias ->
            searchQueries.add(alias)
        }
        searchQueries.addAll(expandSearchQueryVariants(cleanedQuery))
        if (matchedPassages.isNotEmpty() && cleanedQuery.length < 10) {
            val topPassage = matchedPassages.first().chunk
            searchQueries.add(cleanImageSearchQuery(topPassage.folderTitle))
        }

        val candidates = mutableListOf<WebImageCandidate>()
        for (q in searchQueries.take(5)) {
            candidates.addAll(queryWikipediaByTitle(q, if (isArabic) "ar" else "en"))
            candidates.addAll(queryWikipediaWithImages(q, if (isArabic) "ar" else "en"))
            candidates.addAll(queryWikipediaByTitle(q, if (isArabic) "en" else "ar"))
            candidates.addAll(queryWikipediaWithImages(q, if (isArabic) "en" else "ar"))
            if (candidates.size < 4) {
                queryWikidataEntityImage(q, if (isArabic) "ar" else "en")?.let { candidates.add(it) }
                if (candidates.size < 3) {
                    queryWikidataEntityImage(q, if (isArabic) "en" else "ar")?.let { candidates.add(it) }
                }
            }
            if (candidates.size < 4) {
                candidates.addAll(queryWikimediaCommons(q))
            }
            if (candidates.size < 2) {
                queryWikipediaRestSummary(q, if (isArabic) "ar" else "en")?.let { candidates.add(it) }
                queryWikipediaRestSummary(q, if (isArabic) "en" else "ar")?.let { candidates.add(it) }
            }
            if (candidates.size >= 4) break
        }

        val rankedCandidates = candidates
            .distinctBy { it.imageUrl }
            .sortedByDescending { it.relevanceScore }

        for (candidate in rankedCandidates.take(6)) {
            val downloaded = downloadAndVerifyBitmap(candidate.imageUrl) ?: continue
            val ragNote = matchedPassages.firstOrNull()?.let { p ->
                "\n\n📖 **ارتباط بالمرجع:** ${p.chunk.bookTitle} (${p.chunk.folderTitle} • ص ${p.chunk.formattedPageNumber()})\n${p.chunk.content.take(260).trim()}"
            }.orEmpty()
            val caption = buildString {
                if (isArabic) {
                    append("🖼️ **صورة موثقة: ${candidate.title}**\n")
                    append("📌 **المصدر:** ${candidate.sourceName}\n")
                    if (candidate.description.isNotBlank()) {
                        append("\n${candidate.description}")
                    }
                    append(ragNote)
                } else {
                    append("🖼️ **Verified Image: ${candidate.title}**\n")
                    append("📌 **Source:** ${candidate.sourceName}\n")
                    if (candidate.description.isNotBlank()) {
                        append("\n${candidate.description}")
                    }
                    if (matchedPassages.isNotEmpty()) {
                        val p = matchedPassages.first()
                        append("\n\n📖 **Reference Match:** ${p.chunk.bookTitle} (${p.chunk.folderTitle} • p. ${p.chunk.formattedPageNumber()})")
                    }
                }
            }.trim()

            val webSource = GroundingSource(
                title = "🖼️ ${candidate.sourceName}: ${candidate.title}",
                uri = candidate.pageUrl
            )
            val ragSources = matchedPassages.take(2).map {
                GroundingSource(title = it.toCitationTitle(), uri = it.toCitationUri())
            }
            return@withContext VerifiedImageReply(
                bitmap = downloaded,
                captionText = caption,
                groundingSources = (listOf(webSource) + ragSources).distinctBy { it.uri },
                originLabel = candidate.sourceName,
                isSuccess = true
            )
        }

        // 3. Fallback to PDF page render if online lookup returned no usable image, else honest offline note
        if (referenceReply != null && referenceReply.bitmap != null) {
            return@withContext referenceReply
        }
        val passageFallback = matchedPassages.firstOrNull()
        val offlineMsg = if (isArabic) {
            buildString {
                append("لم أتمكن من تحميل صورة موثقة لـ «${cleanedQuery.ifBlank { prompt }}» الآن (قد يكون الاتصال بالإنترنت غير متاح أو لا توجد صورة موثقة لهذا المفهوم في ويكيبيديا/المراجع المرفوعة).")
                if (passageFallback != null) {
                    append("\n\n📖 **لكن إليك المعلومة الموثقة من المرجع (${passageFallback.chunk.bookTitle} • ص ${passageFallback.chunk.formattedPageNumber()}):**\n")
                    append(passageFallback.chunk.content.take(700))
                }
            }
        } else {
            buildString {
                append("I could not load a verified image for \"${cleanedQuery.ifBlank { prompt }}\" right now (internet may be unavailable or no verified encyclopedia/reference image matched).")
                if (passageFallback != null) {
                    append("\n\n📖 **Verified text from reference (${passageFallback.chunk.bookTitle} • p. ${passageFallback.chunk.formattedPageNumber()}):**\n")
                    append(passageFallback.chunk.content.take(700))
                }
            }
        }

        val fallbackSources = matchedPassages.take(2).map {
            GroundingSource(title = it.toCitationTitle(), uri = it.toCitationUri())
        }
        return@withContext VerifiedImageReply(
            bitmap = null,
            captionText = offlineMsg,
            groundingSources = fallbackSources,
            originLabel = "",
            isSuccess = false
        )
    }

    private fun tryRenderMatchingPdfPage(
        passages: List<RetrievedRagPassage>,
        isArabic: Boolean
    ): VerifiedImageReply? {
        for (passage in passages) {
            val pdfFile = PdfToCloudRagConverter.resolveStoredPdfFile(appContext, passage.chunk.bookId)
                ?: continue
            val targetPageOneBased = parseStartPageNumber(passage.chunk.formattedPageNumber()) ?: 1
            val rendered = renderPdfPageBitmap(pdfFile, targetPageOneBased - 1) ?: continue

            val pageNumLabel = passage.chunk.formattedPageNumber()
            val caption = if (isArabic) {
                """📖 **صورة موثقة مباشرة من المرجع: «${passage.chunk.bookTitle}»**
📑 **الفصل / المجلد:** ${passage.chunk.folderTitle} • **صفحة:** $pageNumLabel

${passage.chunk.content.take(420).trim()}"""
            } else {
                """📖 **Verified Page from Reference: "${passage.chunk.bookTitle}"**
📑 **Folder / Section:** ${passage.chunk.folderTitle} • **Page:** $pageNumLabel

${passage.chunk.content.take(420).trim()}"""
            }
            return VerifiedImageReply(
                bitmap = rendered,
                captionText = caption,
                groundingSources = listOf(
                    GroundingSource(
                        title = "📖 ${passage.chunk.bookTitle} • ص $pageNumLabel",
                        uri = passage.toCitationUri()
                    )
                ),
                originLabel = passage.chunk.bookTitle,
                isSuccess = true
            )
        }
        return null
    }

    fun renderPdfPageBitmap(pdfFile: File, zeroBasedPageIndex: Int): Bitmap? {
        if (!pdfFile.exists() || !pdfFile.isFile) return null
        return runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    val safeIdx = zeroBasedPageIndex.coerceIn(0, renderer.pageCount - 1)
                    renderer.openPage(safeIdx).use { page ->
                        val scale = (MAX_DECODED_DIM.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1)).coerceIn(1f, 2f)
                        val w = (page.width * scale).toInt().coerceAtLeast(MIN_VALID_WIDTH)
                        val h = (page.height * scale).toInt().coerceAtLeast(MIN_VALID_HEIGHT)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed rendering PDF reference page: ${it.message}")
        }.getOrNull()
    }

    private fun resolveVerifiedEgyptologyAlias(cleaned: String): String? {
        val norm = EverydayKnowledgeHelper.normalizeArabic(cleaned)
        return when {
            norm.contains("ابو سمبل") || norm.contains("abu simbel") -> "Abu Simbel temples"
            norm.contains("تمثال رمسيس") || norm.contains("statue of ramses") || norm.contains("المتحف المصري الكبير") ->
                "Colossus of Ramesses II Grand Egyptian Museum"
            norm.contains("الرامسيوم") || norm.contains("ramesseum") -> "Ramesseum"
            norm.contains("الكرنك") || norm.contains("karnak") -> "Karnak Temple Complex"
            norm.contains("معبد الاقصر") || norm.contains("luxor temple") -> "Luxor Temple"
            norm.contains("قادش") || norm.contains("kadesh") -> "Battle of Kadesh relief"
            norm.contains("نفرتاري") || norm.contains("nefertari") -> "Nefertari temple Abu Simbel"
            norm.contains("نفرتيتي") || norm.contains("nefertiti") -> "Nefertiti bust"
            norm.contains("حتشبسوت") || norm.contains("hatshepsut") -> "Hatshepsut"
            norm.contains("توت عنخ") || norm.contains("tutankhamun") || norm.contains("tutankhamen") -> "Mask of Tutankhamun"
            norm.contains("خوفو") || norm.contains("khufu") -> "Great Pyramid of Giza"
            norm.contains("خفرع") || norm.contains("khafre") -> "Pyramid of Khafre"
            norm.contains("منقرع") || norm.contains("menkaure") -> "Pyramid of Menkaure"
            norm.contains("اخناتون") || norm.contains("akhenaten") -> "Akhenaten"
            norm.contains("تحتمس") || norm.contains("thutmose") -> "Thutmose III"
            norm.contains("سيتي") || norm.contains("seti") -> "Seti I"
            norm.contains("حورس") || norm.contains("horus") -> "Horus"
            norm.contains("انوبيس") || norm.contains("anubis") -> "Anubis"
            norm.contains("ايزيس") || norm.contains("isis") -> "Isis"
            norm.contains("اوزوريس") || norm.contains("osiris") -> "Osiris"
            norm.contains("ابو الهول") || norm.contains("sphinx") -> "Great Sphinx of Giza"
            norm.contains("الاهرامات") || norm.contains("اهرام") || norm.contains("pyramids") -> "Giza pyramid complex"
            norm.contains("رمسيس") || norm.contains("rameses") || norm.contains("ramses") -> "Ramesses II"
            else -> null
        }
    }

    private fun queryWikipediaByTitle(query: String, wikiLang: String): List<WebImageCandidate> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val apiUrl = "https://$wikiLang.wikipedia.org/w/api.php" +
                "?action=query&titles=$encoded&redirects=1" +
                "&prop=pageimages|extracts|info&piprop=original|thumbnail&pithumbsize=1080" +
                "&inprop=url&exintro=1&explaintext=1&format=json"
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                parseWikipediaImageCandidates(body, query, wikiLang).map {
                    it.copy(relevanceScore = it.relevanceScore + 10.0)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia direct title lookup error ($wikiLang): ${e.message}")
            emptyList()
        }
    }

    private fun queryWikipediaRestSummary(query: String, wikiLang: String): WebImageCandidate? {
        return try {
            val slug = URLEncoder.encode(query.trim().replace(' ', '_'), "UTF-8").replace("+", "%20")
            val apiUrl = "https://$wikiLang.wikipedia.org/api/rest_v1/page/summary/$slug"
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val title = json.optString("title").trim().ifBlank { return null }
                val extract = json.optString("extract").trim()
                val pageUrl = json.optJSONObject("content_urls")
                    ?.optJSONObject("desktop")
                    ?.optString("page")
                    ?.takeIf { it.isNotBlank() }
                    ?: "https://$wikiLang.wikipedia.org/wiki/$slug"
                val thumb = json.optJSONObject("thumbnail") ?: json.optJSONObject("originalimage") ?: return null
                val imgUrl = thumb.optString("source").takeIf { it.isNotBlank() } ?: return null
                val w = thumb.optInt("width", 0)
                val h = thumb.optInt("height", 0)
                if (w in 1 until MIN_VALID_WIDTH || h in 1 until MIN_VALID_HEIGHT) return null
                val mime = when {
                    imgUrl.lowercase().contains(".png") -> "image/png"
                    imgUrl.lowercase().contains(".webp") -> "image/webp"
                    else -> "image/jpeg"
                }
                if (!isAcceptableMediaUrl(imgUrl, mime, query)) return null
                WebImageCandidate(
                    title = title,
                    imageUrl = imgUrl,
                    pageUrl = pageUrl,
                    mimeType = mime,
                    width = w,
                    height = h,
                    description = extract.take(420),
                    sourceName = if (wikiLang == "ar") "ويكيبيديا العربية" else "Wikipedia",
                    relevanceScore = 18.0
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia REST summary lookup error ($wikiLang): ${e.message}")
            null
        }
    }

    private fun queryWikipediaWithImages(query: String, wikiLang: String): List<WebImageCandidate> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val apiUrl = "https://$wikiLang.wikipedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$encoded&gsrlimit=5" +
                "&prop=pageimages|extracts|info&piprop=original|thumbnail&pithumbsize=1080" +
                "&inprop=url&exintro=1&explaintext=1&format=json"
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                parseWikipediaImageCandidates(body, query, wikiLang)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia image lookup error ($wikiLang): ${e.message}")
            emptyList()
        }
    }

    private fun queryWikimediaCommons(query: String): List<WebImageCandidate> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val apiUrl = "https://commons.wikimedia.org/w/api.php" +
                "?action=query&generator=search&gsrnamespace=6&gsrsearch=$encoded&gsrlimit=8" +
                "&prop=imageinfo|info&iiprop=url|mime|size|extmetadata&iiurlwidth=1080" +
                "&inprop=url&format=json"
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                parseCommonsImageCandidates(body, query)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikimedia Commons image lookup error: ${e.message}")
            emptyList()
        }
    }

    private fun queryWikidataEntityImage(query: String, lang: String): WebImageCandidate? {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://www.wikidata.org/w/api.php" +
                "?action=wbsearchentities&search=$encoded&language=$lang&uselang=$lang&type=item&limit=3&format=json"
            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            var qId = ""
            var entityLabel = query
            var entityDesc = ""
            httpClient.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("search") ?: return null
                if (arr.length() == 0) return null
                val first = arr.optJSONObject(0) ?: return null
                qId = first.optString("id").trim()
                entityLabel = first.optString("label").trim().ifBlank { query }
                entityDesc = first.optString("description").trim()
            }
            if (qId.isBlank()) return null

            val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$qId&props=claims&format=json"
            val entityReq = Request.Builder()
                .url(entityUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            var fileName: String? = null
            httpClient.newCall(entityReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                fileName = parseWikidataImageTitle(resp.body?.string().orEmpty())
            }
            val cleanFile = fileName?.takeIf { it.isNotBlank() } ?: return null
            val encodedFile = URLEncoder.encode(cleanFile.replace(' ', '_'), "UTF-8").replace("+", "%20")
            val imageUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/$encodedFile?width=1080"
            val mime = when {
                cleanFile.lowercase().endsWith(".png") -> "image/png"
                cleanFile.lowercase().endsWith(".webp") -> "image/webp"
                cleanFile.lowercase().endsWith(".svg") -> "image/svg+xml"
                else -> "image/jpeg"
            }
            if (!isAcceptableMediaUrl(imageUrl, mime, query)) return null
            WebImageCandidate(
                title = entityLabel,
                imageUrl = imageUrl,
                pageUrl = "https://www.wikidata.org/wiki/$qId",
                mimeType = mime,
                width = 1080,
                height = 1080,
                description = entityDesc,
                sourceName = if (lang == "ar") "ويكي بيانات (Wikidata)" else "Wikidata",
                relevanceScore = 20.0
            )
        } catch (e: Exception) {
            Log.w(TAG, "Wikidata P18 lookup error ($lang): ${e.message}")
            null
        }
    }

    private fun downloadAndVerifyBitmap(imageUrl: String): Bitmap? {
        return try {
            val req = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                if (contentType.isNotBlank() && !contentType.startsWith("image/")) return null
                if (contentType == "image/svg+xml") return null

                val bytes = resp.body?.bytes() ?: return null
                if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return null

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth < MIN_VALID_WIDTH || bounds.outHeight < MIN_VALID_HEIGHT) {
                    return null
                }

                var sample = 1
                while (bounds.outWidth / sample > MAX_DECODED_DIM || bounds.outHeight / sample > MAX_DECODED_DIM) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.takeIf {
                    it.width >= MIN_VALID_WIDTH && it.height >= MIN_VALID_HEIGHT
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed downloading verified image ($imageUrl): ${e.message}")
            null
        }
    }
}
