package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.model.CloudRagBook
import com.example.data.model.CloudRagChunk
import com.example.data.model.CloudRagFolder
import com.example.data.model.FileSearchDefaults
import com.example.data.model.PdfConversionOutcome
import com.example.data.model.SeedRagBookBundle
import com.example.data.repository.FirestoreRagRepository
import com.example.security.SecureKeyStoreHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Standalone In-App PDF -> Small Folders -> Cited RAG Chunks Converter.
 *
 * Works completely independently inside the app (without needing Google AI Studio):
 * 1. Copies the PDF into `filesDir/rag_pdfs/{bookId}.pdf` (up to 64 MB) so verified page images can always be rendered later.
 * 2. Extracts digital page text across ALL pages via streaming [PdfTextExtractor] and segments pages into Small Folders
 *    (6 pages each) and 2–4 self-contained, page-cited RAG chunks per folder.
 * 3. For scanned/image-only batches (< 50 extracted chars), uses `PdfRenderer` + optional Gemini Vision extraction via the
 *    user's OAuth 2.0 Bearer access token when signed in, or falls back cleanly to an indexed page-reference entry.
 * 4. Persists the resulting RAG book immediately into the persistent local calibrated cache (`upsertCalibratedBundle` +
 *    compressed backup snapshot) AND uploads to Cloud Firestore whenever the user is signed in.
 */
class PdfToCloudRagConverter(
    private val appContext: Context,
    private val ragRepository: FirestoreRagRepository,
    private val oauthTokenProvider: () -> String? = { null }
) {
    companion object {
        private const val TAG = "PdfToCloudRagConverter"
        private const val PAGES_PER_BATCH = 6
        private const val VISION_SUB_BATCH_PAGES = 2
        private const val MAX_RENDER_WIDTH_PX = 768
        private const val MAX_REFERENCE_PDF_BYTES = 64L * 1024L * 1024L
        private const val STREAM_COPY_BUFFER_BYTES = 32 * 1024
        private const val RAG_PDFS_DIR = "rag_pdfs"

        fun resolveStoredPdfFile(context: Context, bookId: String): File? {
            if (bookId.isBlank()) return null
            val safeId = bookId.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            val file = File(File(context.filesDir, RAG_PDFS_DIR), "$safeId.pdf")
            return file.takeIf { it.exists() && it.isFile && it.length() > 0L }
        }

        fun saveReferencePdfFile(context: Context, bookId: String, sourceFile: File): File? {
            if (bookId.isBlank() || !sourceFile.exists() || !sourceFile.isFile) return null
            if (sourceFile.length() > MAX_REFERENCE_PDF_BYTES) {
                Log.w(TAG, "Skipping large PDF reference copy (${sourceFile.length()} bytes) to preserve storage & stability.")
                return null
            }
            return runCatching {
                val safeId = bookId.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
                val dir = File(context.filesDir, RAG_PDFS_DIR).apply { mkdirs() }
                val dest = File(dir, "$safeId.pdf")
                val buffer = ByteArray(STREAM_COPY_BUFFER_BYTES)
                sourceFile.inputStream().use { input ->
                    FileOutputStream(dest).use { output ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                dest
            }.onFailure {
                Log.w(TAG, "Reference PDF copy skipped: ${it.message}")
            }.getOrNull()
        }
    }

    private val ocrHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun convertAndIndexPdfUris(
        uris: List<Uri>,
        isSignedIn: Boolean,
        enableAiEnrichment: Boolean = true,
        onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }
    ): Result<PdfConversionOutcome> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext Result.success(
                PdfConversionOutcome(
                    convertedBundles = emptyList(),
                    syncedToCloudCount = 0,
                    savedLocallyOnlyCount = 0
                )
            )
        }
        val createdBundles = mutableListOf<SeedRagBookBundle>()
        var syncedCount = 0
        var localOnlyCount = 0

        try {
            for ((bookIdx, uri) in uris.withIndex()) {
                val displayName = resolveDisplayName(uri)
                val cleanTitle = displayName.substringBeforeLast(".").replace("_", " ")
                    .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
                    .trim()
                    .ifBlank { "كتاب مرفوع رقم ${bookIdx + 1}" }

                onProgress(
                    "جارٍ قراءة وتقسيم «$cleanTitle» (${bookIdx + 1}/${uris.size})...",
                    bookIdx + 1,
                    uris.size
                )

                val tempPdf = File(appContext.cacheDir, "tmp_rag_${UUID.randomUUID()}.pdf")
                try {
                    val copyBuffer = ByteArray(STREAM_COPY_BUFFER_BYTES)
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempPdf).use { output ->
                            var n: Int
                            while (input.read(copyBuffer).also { n = it } != -1) {
                                output.write(copyBuffer, 0, n)
                            }
                            output.flush()
                        }
                    } ?: throw IllegalArgumentException("تعذر فتح ملف الـ PDF المختار.")

                    val bundle = convertPdfFileToBundle(
                        pdfFile = tempPdf,
                        bookTitle = cleanTitle,
                        enableAiEnrichment = enableAiEnrichment,
                        onBatchProgress = { batchNum, totalBatches ->
                            onProgress(
                                "تحويل «$cleanTitle» داخل التطبيق إلى مجلدات صغيرة ونسخ RAG: دفعة $batchNum من $totalBatches...",
                                bookIdx + 1,
                                uris.size
                            )
                        }
                    )

                    // 1. Always persist locally first so converted RAG & PDF page image rendering work offline too
                    ragRepository.upsertCalibratedBundle(bundle)
                    createdBundles.add(bundle)

                    // 2. Optionally upload to Firebase Cloud Firestore when signed in
                    if (isSignedIn) {
                        onProgress(
                            "جارٍ رفع نسخة RAG «$cleanTitle» إلى Firebase Store...",
                            bookIdx + 1,
                            uris.size
                        )
                        val uploadRes = ragRepository.uploadBookBundle(bundle)
                        if (uploadRes.isSuccess) {
                            syncedCount++
                        } else {
                            Log.w(TAG, "Cloud upload failed after local conversion; kept locally", uploadRes.exceptionOrNull())
                            localOnlyCount++
                        }
                    } else {
                        localOnlyCount++
                    }
                } finally {
                    if (tempPdf.exists()) tempPdf.delete()
                }
            }

            runCatching { ragRepository.writeLocalBackupSnapshot() }

            Result.success(
                PdfConversionOutcome(
                    convertedBundles = createdBundles,
                    syncedToCloudCount = syncedCount,
                    savedLocallyOnlyCount = localOnlyCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (t is OutOfMemoryError) {
                runCatching { System.gc() }
            }
            Log.e(TAG, "Standalone PDF to RAG conversion failed safely without crash", t)
            val errMsg = if (t is OutOfMemoryError) {
                IllegalStateException("الملف كبير جداً على الذاكرة المتاحة؛ يرجى تقسيمه أو المحاولة بملف أصغر.")
            } else {
                t
            }
            Result.failure(errMsg)
        }
    }

    /**
     * Backward-compatible wrapper preserving previous signature.
     */
    suspend fun convertAndUploadPdfUris(
        uris: List<Uri>,
        onProgress: (String, Int, Int) -> Unit
    ): Result<Int> = convertAndIndexPdfUris(
        uris = uris,
        isSignedIn = true,
        enableAiEnrichment = true,
        onProgress = onProgress
    ).map { it.totalConverted }

    /**
     * Converts a local PDF [File] into a complete [SeedRagBookBundle] using:
     * - [PdfTextExtractor] for fast full-book digital text extraction across all pages
     * - Deterministic Arabic/English Small-Folder + Chunk structuring (works 100% standalone/offline)
     * - Optional AI Vision OCR via `PdfRenderer` + Firebase AI ONLY when scanned pages lack digital text
     * Also saves a copy of [pdfFile] in `filesDir/rag_pdfs/{bookSlug}.pdf` for instant verified page-image answers.
     */
    suspend fun convertPdfFileToBundle(
        pdfFile: File,
        bookTitle: String,
        enableAiEnrichment: Boolean = true,
        onBatchProgress: (Int, Int) -> Unit = { _, _ -> }
    ): SeedRagBookBundle = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() == 0L) {
            throw IllegalArgumentException("ملف الـ PDF غير موجود أو فارغ.")
        }

        val bookSlug = "book_usr_" + UUID.randomUUID().toString().replace("-", "").take(12)
        // Store reference PDF immediately for verified page rendering in VerifiedImageFetcher
        saveReferencePdfFile(appContext, bookSlug, pdfFile)

        // Step 1: Extract digital text across the entire PDF
        val extractedDoc = PdfTextExtractor.extractTextFromPdfFile(pdfFile)
        val extractedByPageNum = extractedDoc.pages.associateBy { it.pageNumber }

        // Step 2: Confirm authoritative total page count via PdfRenderer when available
        val rendererPageCount = runCatching {
            android.os.ParcelFileDescriptor.open(pdfFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrDefault(0)

        val totalPageCount = maxOf(rendererPageCount, extractedDoc.totalPagesDetected, extractedDoc.pages.size)
        if (totalPageCount <= 0) {
            throw IllegalArgumentException("ملف الـ PDF لا يحتوي على صفحات صالحة للقراءة.")
        }

        val allPageNumbers = (1..totalPageCount).toList()
        val pageBatches = allPageNumbers.chunked(PAGES_PER_BATCH)

        val folders = mutableListOf<CloudRagFolder>()
        val chunks = mutableListOf<CloudRagChunk>()
        val bookKeywords = linkedSetOf<String>()
        var detectedAuthor = ""
        var detectedCategory = "كتاب PDF محوّل إلى RAG"
        var globalChunkIdx = 1
        val safeBookTitle = sanitizeControlChars(bookTitle).ifBlank { "كتاب PDF مرفوع" }.take(290)

        for ((bIdx, batchPageNums) in pageBatches.withIndex()) {
            yield()
            onBatchProgress(bIdx + 1, pageBatches.size)
            val firstPageNum = batchPageNums.first()
            val lastPageNum = batchPageNums.last()
            val batchRangeLabel = if (firstPageNum == lastPageNum) {
                "ص $firstPageNum"
            } else {
                "ص $firstPageNum - $lastPageNum"
            }.take(75)

            val batchExtractedPages = batchPageNums.map { pNum ->
                pNum to sanitizeControlChars(extractedByPageNum[pNum]?.text.orEmpty())
            }
            val combinedBatchText = batchExtractedPages
                .filter { it.second.isNotBlank() }
                .joinToString("\n\n") { (pNum, txt) -> "[ص $pNum]\n$txt" }

            val folderId = "${bookSlug}_f${(bIdx + 1).toString().padStart(3, '0')}"

            if (combinedBatchText.length >= 50) {
                // Digital PDF path: works 100% standalone without Google AI Studio dependency
                val deterministicFolder = buildDeterministicFolderAndChunks(
                    bookSlug = bookSlug,
                    bookTitle = safeBookTitle,
                    folderId = folderId,
                    folderIndex = folders.size + 1,
                    batchRangeLabel = batchRangeLabel,
                    category = detectedCategory,
                    extractedPages = batchExtractedPages,
                    startingGlobalChunkIdx = globalChunkIdx
                )
                folders.add(deterministicFolder.first)
                chunks.addAll(deterministicFolder.second)
                bookKeywords.addAll(deterministicFolder.first.keywords)
                globalChunkIdx += deterministicFolder.second.size
            } else {
                // Scanned / image-only pages path: try optional Vision extraction (2 pages/sub-batch), else safe page-ref fallback
                var visionJson: JSONObject? = null
                if (enableAiEnrichment && rendererPageCount > 0 && bIdx < 16) {
                    visionJson = tryExtractScannedBatchWithAi(
                        pdfFile = pdfFile,
                        bookTitle = safeBookTitle,
                        pageNumbersOneBased = batchPageNums,
                        batchRangeLabel = batchRangeLabel
                    )
                }

                if (visionJson != null) {
                    val authorCand = sanitizeControlChars(visionJson.optString("detectedBookAuthor", "")).take(190)
                    if (detectedAuthor.isBlank() && authorCand.isNotBlank()) detectedAuthor = authorCand
                    val catCand = sanitizeControlChars(visionJson.optString("detectedEraCategory", "")).take(110)
                    if (bIdx == 0 && catCand.isNotBlank()) detectedCategory = catCand

                    val fTitle = sanitizeControlChars(visionJson.optString("folderTitle", ""))
                        .ifBlank { "المجلد ${bIdx + 1} ($batchRangeLabel)" }.take(290)
                    val fSummary = sanitizeControlChars(visionJson.optString("topicSummary", ""))
                        .ifBlank { fTitle }.take(3900)
                    val fKeywords = visionJson.optJSONArray("keywords")?.let { arr ->
                        (0 until arr.length()).mapNotNull {
                            sanitizeControlChars(arr.optString(it, "")).take(95).takeIf { s -> s.isNotBlank() }
                        }
                    }?.distinct() ?: emptyList()

                    val chunksJson = visionJson.optJSONArray("chunks")
                    var addedHere = 0
                    if (chunksJson != null && chunksJson.length() > 0) {
                        for (c in 0 until chunksJson.length()) {
                            val cObj = chunksJson.optJSONObject(c) ?: continue
                            val cBody = sanitizeControlChars(cObj.optString("content", "")).take(24000)
                            if (cBody.isBlank()) continue
                            val cTitle = sanitizeControlChars(cObj.optString("title", ""))
                                .ifBlank { fTitle }.take(290)
                            val cPages = sanitizeControlChars(cObj.optString("pageRange", ""))
                                .ifBlank { batchRangeLabel }.take(75)
                            val cKws = (chunksJson.optJSONObject(c)?.optJSONArray("keywords")?.let { arr ->
                                (0 until arr.length()).mapNotNull {
                                    sanitizeControlChars(arr.optString(it, "")).take(95).takeIf { s -> s.isNotBlank() }
                                }
                            } ?: fKeywords).distinct().take(25)
                            val chunkId = "${folderId}_c${globalChunkIdx.toString().padStart(3, '0')}"
                            chunks.add(
                                CloudRagChunk(
                                    docId = chunkId,
                                    chunkId = chunkId,
                                    bookId = bookSlug,
                                    bookTitle = safeBookTitle,
                                    folderId = folderId,
                                    folderTitle = fTitle,
                                    isShared = true,
                                    chunkIndex = globalChunkIdx,
                                    pageRange = cPages,
                                    title = cTitle,
                                    content = cBody,
                                    keywords = cKws
                                )
                            )
                            globalChunkIdx++
                            addedHere++
                        }
                    }

                    if (addedHere > 0) {
                        bookKeywords.addAll(fKeywords)
                        folders.add(
                            CloudRagFolder(
                                docId = folderId,
                                folderId = folderId,
                                bookId = bookSlug,
                                bookTitle = safeBookTitle,
                                isShared = true,
                                folderIndex = folders.size + 1,
                                folderTitle = fTitle,
                                category = detectedCategory.take(110),
                                pageRange = batchRangeLabel,
                                topicSummary = fSummary,
                                chunkCount = addedHere,
                                keywords = fKeywords.take(30)
                            )
                        )
                        continue
                    }
                }

                // Offline/fallback page-reference indexing for scanned pages so the stored PDF pages can still be served
                val fallbackChunkId = "${folderId}_c${globalChunkIdx.toString().padStart(3, '0')}"
                val fallbackTitle = "$safeBookTitle ($batchRangeLabel)".take(290)
                val pageKws = FirestoreRagRepository.extractSearchTokens("$safeBookTitle $batchRangeLabel")
                    .map { sanitizeControlChars(it).take(95) }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(12)
                chunks.add(
                    CloudRagChunk(
                        docId = fallbackChunkId,
                        chunkId = fallbackChunkId,
                        bookId = bookSlug,
                        bookTitle = safeBookTitle,
                        folderId = folderId,
                        folderTitle = fallbackTitle,
                        isShared = true,
                        chunkIndex = globalChunkIdx,
                        pageRange = batchRangeLabel,
                        title = "صفحات مصوّرة من المرجع ($batchRangeLabel)".take(290),
                        content = "مرجع PDF محفوظ داخل التطبيق ($safeBookTitle — $batchRangeLabel). يحتوي هذا الجزء على صفحات مصوّرة ويمكن عرض صورة الصفحة الموثقة مباشرة عند السؤال عنها.",
                        keywords = pageKws
                    )
                )
                globalChunkIdx++
                bookKeywords.addAll(pageKws)
                folders.add(
                    CloudRagFolder(
                        docId = folderId,
                        folderId = folderId,
                        bookId = bookSlug,
                        bookTitle = safeBookTitle,
                        isShared = true,
                        folderIndex = folders.size + 1,
                        folderTitle = fallbackTitle,
                        category = detectedCategory.take(110),
                        pageRange = batchRangeLabel,
                        topicSummary = "مجلد صفحات مرجعية ($batchRangeLabel) من كتاب «$safeBookTitle».",
                        chunkCount = 1,
                        keywords = pageKws
                    )
                )
            }
        }

        if (folders.isEmpty() || chunks.isEmpty()) {
            throw IllegalStateException("تعذر إنشاء مجلدات RAG من ملف الـ PDF.")
        }

        val summaryPreview = folders.take(4).joinToString(" • ") { it.folderTitle }
        val sanitizedBookKeywords = bookKeywords
            .map { sanitizeControlChars(it).take(95) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(35)
        val book = CloudRagBook(
            docId = bookSlug,
            bookId = bookSlug,
            isShared = true,
            title = safeBookTitle,
            author = detectedAuthor.ifBlank { "مكتبة المستخدم داخل التطبيق" }.take(190),
            eraCategory = detectedCategory.take(110),
            summary = sanitizeControlChars("كتاب PDF محوّل ذاتياً إلى ${folders.size} مجلدات صغيرة و${chunks.size} فقرة RAG: $summaryPreview").take(2900),
            pageCount = totalPageCount,
            folderCount = folders.size,
            chunkCount = chunks.size,
            keywords = sanitizedBookKeywords
        )
        SeedRagBookBundle(book = book, folders = folders, chunks = chunks)
    }

    private fun sanitizeControlChars(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]"), " ")
            .replace('\r', ' ')
            .trim()
    }

    private fun buildDeterministicFolderAndChunks(
        bookSlug: String,
        bookTitle: String,
        folderId: String,
        folderIndex: Int,
        batchRangeLabel: String,
        category: String,
        extractedPages: List<Pair<Int, String>>,
        startingGlobalChunkIdx: Int
    ): Pair<CloudRagFolder, List<CloudRagChunk>> {
        val nonEmptyPages = extractedPages.filter { it.second.isNotBlank() }
        val allText = nonEmptyPages.joinToString("\n") { it.second }

        // Infer natural heading from first non-trivial line of the batch
        val inferredHeading = allText
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { line -> line.length in 5..95 && !line.all { it.isDigit() || it == '-' || it == 'ص' } }
            ?.take(120)
            ?: "القسم $folderIndex"

        val folderTitle = "$inferredHeading ($batchRangeLabel)".take(290)
        val topTokens = computeFrequentKeywords(allText, limit = 15)

        // Group pages into 2–3 balanced chunks (2 pages per chunk when batch has 6 pages)
        val pageGroups = nonEmptyPages.chunked(2)
        val createdChunks = mutableListOf<CloudRagChunk>()
        var cIdx = startingGlobalChunkIdx

        for (group in pageGroups) {
            val gFirst = group.first().first
            val gLast = group.last().first
            val gPageRange = if (gFirst == gLast) "ص $gFirst" else "ص $gFirst - $gLast"
            val chunkBody = group.joinToString("\n\n") { (pNum, pText) ->
                if (group.size > 1) "[صفحة $pNum]\n$pText" else pText
            }.trim().take(24_000)
            if (chunkBody.isBlank()) continue

            val chunkSubHeading = chunkBody
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { line -> line.length in 5..90 && !line.startsWith("[صفحة") }
                ?.take(140)
                ?: "$inferredHeading • $gPageRange"
            val chunkKws = (computeFrequentKeywords(chunkBody, limit = 12) + topTokens.take(4)).distinct().take(20)

            val chunkId = "${folderId}_c${cIdx.toString().padStart(3, '0')}"
            createdChunks.add(
                CloudRagChunk(
                    docId = chunkId,
                    chunkId = chunkId,
                    bookId = bookSlug,
                    bookTitle = bookTitle,
                    folderId = folderId,
                    folderTitle = folderTitle,
                    isShared = true,
                    chunkIndex = cIdx,
                    pageRange = gPageRange.take(75),
                    title = chunkSubHeading.take(290),
                    content = chunkBody,
                    keywords = chunkKws
                )
            )
            cIdx++
        }

        val topicSummary = createdChunks.firstOrNull()?.content
            ?.replace(Regex("\\s+"), " ")
            ?.take(380)
            ?.trim()
            ?.ifBlank { folderTitle }
            ?: folderTitle

        val folder = CloudRagFolder(
            docId = folderId,
            folderId = folderId,
            bookId = bookSlug,
            bookTitle = bookTitle,
            isShared = true,
            folderIndex = folderIndex,
            folderTitle = folderTitle,
            category = category.take(110),
            pageRange = batchRangeLabel,
            topicSummary = topicSummary,
            chunkCount = createdChunks.size,
            keywords = topTokens.take(25)
        )
        return folder to createdChunks
    }

    private fun computeFrequentKeywords(text: String, limit: Int): List<String> {
        val tokens = FirestoreRagRepository.extractSearchTokens(text)
        if (tokens.isEmpty()) return emptyList()
        val counts = HashMap<String, Int>()
        for (tok in tokens) {
            counts[tok] = (counts[tok] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .map { it.key.take(95) }
            .take(limit)
    }

    private suspend fun tryExtractScannedBatchWithAi(
        pdfFile: File,
        bookTitle: String,
        pageNumbersOneBased: List<Int>,
        batchRangeLabel: String
    ): JSONObject? {
        val mergedChunks = org.json.JSONArray()
        val mergedKeywords = org.json.JSONArray()
        var detectedAuthor = ""
        var detectedCategory = ""
        var detectedFolderTitle = ""
        val summaryBuilder = StringBuilder()

        for (subPages in pageNumbersOneBased.chunked(VISION_SUB_BATCH_PAGES)) {
            yield()
            val bitmaps = mutableListOf<Bitmap>()
            try {
                android.os.ParcelFileDescriptor.open(pdfFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (pNum in subPages) {
                            val idx = (pNum - 1).coerceIn(0, renderer.pageCount - 1)
                            renderer.openPage(idx).use { page ->
                                val scale = (MAX_RENDER_WIDTH_PX.toFloat() / page.width.coerceAtLeast(1)).coerceAtMost(1.4f)
                                val w = (page.width * scale).toInt().coerceIn(1, MAX_RENDER_WIDTH_PX)
                                val h = (page.height * scale).toInt().coerceIn(1, (MAX_RENDER_WIDTH_PX * 2))
                                val bmp = try {
                                    Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
                                } catch (_: OutOfMemoryError) {
                                    runCatching { System.gc() }
                                    Bitmap.createBitmap(
                                        (w / 2).coerceAtLeast(1),
                                        (h / 2).coerceAtLeast(1),
                                        Bitmap.Config.RGB_565
                                    )
                                }
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmaps.add(bmp)
                            }
                        }
                    }
                }
                if (bitmaps.isEmpty()) continue
                val accessToken = oauthTokenProvider()?.trim().orEmpty()
                if (accessToken.isBlank()) continue
                val subRange = if (subPages.size == 1) "ص ${subPages.first()}" else "ص ${subPages.first()} - ${subPages.last()}"
                val subJson = withTimeout(35_000L) {
                    val partsArray = JSONArray()
                    for ((i, bmp) in bitmaps.withIndex()) {
                        partsArray.put(JSONObject().put("text", "صفحة رقم ${subPages[i]} من كتاب «$bookTitle»:") )
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                        val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
                        partsArray.put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject().put("mimeType", "image/jpeg").put("data", b64)
                            )
                        )
                    }
                    partsArray.put(
                        JSONObject().put(
                            "text",
                            "حلل هذه الصفحات ($subRange من الدفعة $batchRangeLabel) من كتاب «$bookTitle» وحوّلها إلى كائن JSON يحتوي على: detectedBookAuthor, detectedEraCategory, folderTitle, topicSummary, keywords (مصفوفة نصوص), chunks (مصفوفة كائنات بها pageRange, title, content, keywords)."
                        )
                    )
                    val reqJson = JSONObject().apply {
                        put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", partsArray)))
                        put(
                            "generationConfig",
                            JSONObject()
                                .put("responseMimeType", "application/json")
                                .put("temperature", 0.2)
                        )
                    }
                    val req = Request.Builder()
                        .url("https://generativelanguage.googleapis.com/v1beta/models/${FileSearchDefaults.DEFAULT_VERTEX_GEMINI_MODEL}:generateContent")
                        .addHeader("x-goog-api-key", accessToken)
                        .post(reqJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()

                    ocrHttpClient.newCall(req).execute().use { resp ->
                        val respBody = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            Log.w(TAG, "PDF vision extract HTTP ${resp.code}: ${SecureKeyStoreHelper.redactSecret(respBody.take(160), accessToken)}")
                            return@use null
                        }
                        val root = JSONObject(respBody)
                        val raw = root.optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                            ?.optJSONObject(0)
                            ?.optString("text")
                            ?.trim()
                            ?: return@use null
                        JSONObject(raw)
                    }
                } ?: continue

                if (detectedAuthor.isBlank()) {
                    detectedAuthor = subJson.optString("detectedBookAuthor", "").trim()
                }
                if (detectedCategory.isBlank()) {
                    detectedCategory = subJson.optString("detectedEraCategory", "").trim()
                }
                if (detectedFolderTitle.isBlank()) {
                    detectedFolderTitle = subJson.optString("folderTitle", "").trim()
                }
                val subSummary = subJson.optString("topicSummary", "").trim()
                if (subSummary.isNotBlank()) {
                    if (summaryBuilder.isNotEmpty()) summaryBuilder.append(" ")
                    summaryBuilder.append(subSummary)
                }
                subJson.optJSONArray("keywords")?.let { arr ->
                    for (k in 0 until arr.length()) {
                        mergedKeywords.put(arr.optString(k, ""))
                    }
                }
                subJson.optJSONArray("chunks")?.let { arr ->
                    for (c in 0 until arr.length()) {
                        mergedChunks.put(arr.optJSONObject(c) ?: continue)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Scanned PDF sub-batch Vision timeout ($batchRangeLabel): ${e.message}")
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (t is OutOfMemoryError) {
                    runCatching { System.gc() }
                }
                Log.w(TAG, "Scanned PDF sub-batch Vision fallback ($batchRangeLabel): ${t.message}")
            } finally {
                bitmaps.forEach { runCatching { it.recycle() } }
                bitmaps.clear()
            }
        }

        if (mergedChunks.length() == 0) return null
        return JSONObject().apply {
            put("detectedBookAuthor", detectedAuthor)
            put("detectedEraCategory", detectedCategory)
            put("folderTitle", detectedFolderTitle)
            put("topicSummary", summaryBuilder.toString())
            put("keywords", mergedKeywords)
            put("chunks", mergedChunks)
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            } ?: uri.lastPathSegment ?: "كتاب_PDF"
        } catch (_: Exception) {
            "كتاب_PDF"
        }
    }
}
