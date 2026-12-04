package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.CloudRagBook
import com.example.data.model.CloudRagChunk
import com.example.data.model.CloudRagFolder
import com.example.data.model.RagCalibrationReport
import com.example.data.model.RetrievedRagPassage
import com.example.data.model.SeedRagBookBundle
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class FirestoreRagRepository(
    private val db: FirebaseFirestore?,
    private val appContext: Context? = null,
    private val authProvider: () -> String? = {
        runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
    }
) {
    constructor(context: Context) : this(
        db = resolveDefaultFirestore(context),
        appContext = context.applicationContext ?: context
    )

    private val instanceCloudChunksCache = java.util.concurrent.ConcurrentHashMap<String, List<IndexedChunk>>()

    fun warmUpLocalIndexes() {
        loadBundledFiveBooks()
        loadCalibratedCacheBundles()
    }

    companion object {
        private const val TAG = "FirestoreRagRepo"
        const val SEED_ASSET_PATH = "rag/ramses_5books_rag.pack"

        private fun resolveDefaultFirestore(context: Context): FirebaseFirestore? {
            return try {
                val appCtx = context.applicationContext ?: context
                if (!com.example.firebase.ensureFirebaseInitialized(appCtx)) {
                    Log.w(TAG, "FirebaseApp unavailable; FirestoreRagRepository using local bundled/calibrated RAG only.")
                    return null
                }
                val dbIdRes = appCtx.resources.getIdentifier("firestore_database_id", "string", appCtx.packageName)
                val dbId = if (dbIdRes != 0) appCtx.getString(dbIdRes).trim() else ""
                if (dbId.isNotBlank()) {
                    FirebaseFirestore.getInstance(dbId)
                } else {
                    FirebaseFirestore.getInstance()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Cloud Firestore unavailable (${t.message}); falling back to offline RAG corpus.")
                null
            }
        }

        private const val MAX_FOLDER_BATCH_OPS = 15
        private const val MAX_CHUNK_BATCH_OPS = 9
        private const val MAX_DELETE_BATCH_OPS = 380
        private const val MAX_BOOK_IN_QUERY_SIZE = 8
        private val SEED_LOCK = Any()

        private val ARABIC_STOPWORDS = setOf(
            "من", "في", "فى", "على", "علي", "الى", "إلى", "عن", "مع", "هو", "هي",
            "هم", "هذا", "هذه", "ذلك", "تلك", "التي", "الذي", "الذين", "ما", "ماذا",
            "كيف", "متى", "أين", "اين", "هل", "كان", "كانت", "بين", "كل", "بعد",
            "قبل", "عند", "او", "أو", "ثم", "يا", "حدثني", "اشرح", "اذكر", "قولي",
            "عايز", "اعرف", "the", "of", "and", "in", "to", "what", "who", "how", "tell", "me", "about"
        )

        private val DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670\u0640]")
        private val ALEF_REGEX = Regex("[أإآٱ]")
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
        private val WHITESPACE_REGEX = Regex("\\s+")

        private data class IndexedFolder(
            val folder: CloudRagFolder,
            val titleNorm: String,
            val summaryNorm: String,
            val bookNorm: String,
            val kwNorm: List<String>,
            val stems: Set<String>,
            val trigrams: Set<String>
        )

        private data class IndexedChunk(
            val chunk: CloudRagChunk,
            val titleNorm: String,
            val contentNorm: String,
            val kwNorm: List<String>,
            val stems: Set<String>
        )

        @Volatile
        private var cachedSeedBundles: List<SeedRagBookBundle>? = null

        @Volatile
        private var cachedSeedFolderIndex: Map<String, IndexedFolder>? = null

        @Volatile
        private var cachedSeedChunkIndexByFolder: Map<String, List<IndexedChunk>>? = null

        @Volatile
        private var cachedCalibratedBundles: List<SeedRagBookBundle>? = null

        @Volatile
        private var cachedCalibratedFolderIndex: Map<String, IndexedFolder>? = null

        @Volatile
        private var cachedCalibratedChunkIndexByFolder: Map<String, List<IndexedChunk>>? = null

        private const val CALIBRATED_CACHE_FILE = "ramses_calibrated_cache.json.gz"

        internal fun resetSeedCacheForTesting() {
            synchronized(SEED_LOCK) {
                cachedSeedBundles = null
                cachedSeedFolderIndex = null
                cachedSeedChunkIndexByFolder = null
                cachedCalibratedBundles = null
                cachedCalibratedFolderIndex = null
                cachedCalibratedChunkIndexByFolder = null
            }
        }

        private fun decodePossiblyGzippedUtf8(rawStream: InputStream): String {
            val buffered = BufferedInputStream(rawStream)
            buffered.mark(2)
            val b0 = buffered.read()
            val b1 = buffered.read()
            buffered.reset()
            val isGzip = (b0 == 0x1f && b1 == 0x8b)
            val effectiveStream: InputStream = if (isGzip) GZIPInputStream(buffered) else buffered
            return effectiveStream.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            }
        }

        private fun indexFolder(folder: CloudRagFolder): IndexedFolder {
            val titleNorm = normalizeSearchText(folder.folderTitle)
            val summaryNorm = normalizeSearchText(folder.topicSummary)
            val bookNorm = normalizeSearchText("${folder.bookTitle} ${folder.category}")
            val kwNorm = folder.keywords.map { normalizeSearchText(it) }
            val combined = "$titleNorm $summaryNorm ${kwNorm.joinToString(" ")} $bookNorm"
            return IndexedFolder(
                folder = folder,
                titleNorm = titleNorm,
                summaryNorm = summaryNorm,
                bookNorm = bookNorm,
                kwNorm = kwNorm,
                stems = extractSearchStems(combined),
                trigrams = buildCharTrigrams("$titleNorm ${kwNorm.joinToString(" ")}")
            )
        }

        private fun indexChunk(chunk: CloudRagChunk): IndexedChunk {
            val titleNorm = normalizeSearchText(chunk.title)
            val contentNorm = normalizeSearchText(chunk.content)
            val kwNorm = chunk.keywords.map { normalizeSearchText(it) }
            return IndexedChunk(
                chunk = chunk,
                titleNorm = titleNorm,
                contentNorm = contentNorm,
                kwNorm = kwNorm,
                stems = extractSearchStems("$titleNorm ${kwNorm.joinToString(" ")} $contentNorm")
            )
        }

        fun loadBundledFiveBooks(context: Context?): List<SeedRagBookBundle> {
            cachedSeedBundles?.let { return it }
            val ctx = context ?: return emptyList()
            return synchronized(SEED_LOCK) {
                cachedSeedBundles?.let { return@synchronized it }
                try {
                    val jsonText = decodePossiblyGzippedUtf8(ctx.assets.open(SEED_ASSET_PATH))
                    val root = JSONObject(jsonText)
                    val booksArr = root.getJSONArray("books")
                    val parsed = mutableListOf<SeedRagBookBundle>()

                    for (i in 0 until booksArr.length()) {
                        val itemObj = booksArr.getJSONObject(i)
                        val bObj = itemObj.getJSONObject("book")
                        val bookKws = bObj.optJSONArray("keywords")?.let { arr ->
                            (0 until arr.length()).map { arr.getString(it) }
                        } ?: emptyList()

                        val book = CloudRagBook(
                            docId = bObj.getString("bookId"),
                            bookId = bObj.getString("bookId"),
                            isShared = true,
                            title = bObj.getString("title"),
                            author = bObj.optString("author", ""),
                            eraCategory = bObj.optString("eraCategory", "تاريخ مصر"),
                            summary = bObj.optString("summary", ""),
                            pageCount = bObj.optInt("pageCount", 0),
                            folderCount = bObj.optInt("folderCount", 0),
                            chunkCount = bObj.optInt("chunkCount", 0),
                            keywords = bookKws
                        )

                        val foldersArr = itemObj.getJSONArray("folders")
                        val folders = (0 until foldersArr.length()).map { fIdx ->
                            val fObj = foldersArr.getJSONObject(fIdx)
                            val fKws = fObj.optJSONArray("keywords")?.let { arr ->
                                (0 until arr.length()).map { arr.getString(it) }
                            } ?: emptyList()
                            CloudRagFolder(
                                docId = fObj.getString("folderId"),
                                folderId = fObj.getString("folderId"),
                                bookId = fObj.getString("bookId"),
                                bookTitle = fObj.getString("bookTitle"),
                                isShared = true,
                                folderIndex = fObj.optInt("folderIndex", fIdx + 1),
                                folderTitle = fObj.getString("folderTitle"),
                                category = fObj.optString("category", ""),
                                pageRange = fObj.optString("pageRange", ""),
                                topicSummary = fObj.optString("topicSummary", ""),
                                chunkCount = fObj.optInt("chunkCount", 0),
                                keywords = fKws
                            )
                        }

                        val chunksArr = itemObj.getJSONArray("chunks")
                        val chunks = (0 until chunksArr.length()).map { cIdx ->
                            val cObj = chunksArr.getJSONObject(cIdx)
                            val cKws = cObj.optJSONArray("keywords")?.let { arr ->
                                (0 until arr.length()).map { arr.getString(it) }
                            } ?: emptyList()
                            CloudRagChunk(
                                docId = cObj.getString("chunkId"),
                                chunkId = cObj.getString("chunkId"),
                                bookId = cObj.getString("bookId"),
                                bookTitle = cObj.getString("bookTitle"),
                                folderId = cObj.getString("folderId"),
                                folderTitle = cObj.getString("folderTitle"),
                                isShared = true,
                                chunkIndex = cObj.optInt("chunkIndex", cIdx + 1),
                                pageRange = cObj.optString("pageRange", ""),
                                title = cObj.getString("title"),
                                content = cObj.getString("content"),
                                keywords = cKws
                            )
                        }

                        parsed.add(SeedRagBookBundle(book = book, folders = folders, chunks = chunks))
                    }
                    cachedSeedFolderIndex = parsed.flatMap { it.folders }
                        .associate { it.folderId to indexFolder(it) }
                    cachedSeedChunkIndexByFolder = parsed.flatMap { it.chunks }
                        .groupBy({ it.folderId }, { indexChunk(it) })
                    cachedSeedBundles = parsed
                    parsed
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to read compressed RAG seed pack", e)
                    emptyList()
                }
            }
        }

        private fun parseBundlesFromJsonText(jsonText: String): List<SeedRagBookBundle> {
            val root = JSONObject(jsonText)
            val booksArr = root.optJSONArray("books") ?: return emptyList()
            val parsed = mutableListOf<SeedRagBookBundle>()
            for (i in 0 until booksArr.length()) {
                val itemObj = booksArr.getJSONObject(i)
                val bObj = itemObj.getJSONObject("book")
                val bookKws = bObj.optJSONArray("keywords")?.let { arr ->
                    (0 until arr.length()).mapNotNull { idx -> arr.optString(idx)?.takeIf { it.isNotBlank() } }
                } ?: emptyList()

                val book = CloudRagBook(
                    docId = bObj.getString("bookId"),
                    bookId = bObj.getString("bookId"),
                    ownerId = bObj.optString("ownerId", ""),
                    isShared = bObj.optBoolean("isShared", true),
                    title = bObj.getString("title"),
                    author = bObj.optString("author", ""),
                    eraCategory = bObj.optString("eraCategory", "تاريخ مصر"),
                    summary = bObj.optString("summary", ""),
                    pageCount = bObj.optInt("pageCount", 0),
                    folderCount = bObj.optInt("folderCount", 0),
                    chunkCount = bObj.optInt("chunkCount", 0),
                    keywords = bookKws
                )

                val foldersArr = itemObj.optJSONArray("folders") ?: JSONArray()
                val folders = (0 until foldersArr.length()).map { fIdx ->
                    val fObj = foldersArr.getJSONObject(fIdx)
                    val fKws = fObj.optJSONArray("keywords")?.let { arr ->
                        (0 until arr.length()).mapNotNull { idx -> arr.optString(idx)?.takeIf { it.isNotBlank() } }
                    } ?: emptyList()
                    CloudRagFolder(
                        docId = fObj.getString("folderId"),
                        folderId = fObj.getString("folderId"),
                        bookId = fObj.getString("bookId"),
                        bookTitle = fObj.getString("bookTitle"),
                        ownerId = fObj.optString("ownerId", ""),
                        isShared = fObj.optBoolean("isShared", true),
                        folderIndex = fObj.optInt("folderIndex", fIdx + 1),
                        folderTitle = fObj.getString("folderTitle"),
                        category = fObj.optString("category", ""),
                        pageRange = fObj.optString("pageRange", ""),
                        topicSummary = fObj.optString("topicSummary", ""),
                        chunkCount = fObj.optInt("chunkCount", 0),
                        keywords = fKws
                    )
                }

                val chunksArr = itemObj.optJSONArray("chunks") ?: JSONArray()
                val chunks = (0 until chunksArr.length()).map { cIdx ->
                    val cObj = chunksArr.getJSONObject(cIdx)
                    val cKws = cObj.optJSONArray("keywords")?.let { arr ->
                        (0 until arr.length()).mapNotNull { idx -> arr.optString(idx)?.takeIf { it.isNotBlank() } }
                    } ?: emptyList()
                    CloudRagChunk(
                        docId = cObj.getString("chunkId"),
                        chunkId = cObj.getString("chunkId"),
                        bookId = cObj.getString("bookId"),
                        bookTitle = cObj.getString("bookTitle"),
                        folderId = cObj.getString("folderId"),
                        folderTitle = cObj.getString("folderTitle"),
                        ownerId = cObj.optString("ownerId", ""),
                        isShared = cObj.optBoolean("isShared", true),
                        chunkIndex = cObj.optInt("chunkIndex", cIdx + 1),
                        pageRange = cObj.optString("pageRange", ""),
                        title = cObj.getString("title"),
                        content = cObj.getString("content"),
                        keywords = cKws
                    )
                }

                parsed.add(
                    SeedRagBookBundle(
                        book = book.copy(
                            folderCount = folders.size.coerceAtLeast(book.folderCount),
                            chunkCount = chunks.size.coerceAtLeast(book.chunkCount)
                        ),
                        folders = folders,
                        chunks = chunks
                    )
                )
            }
            return parsed
        }

        private fun serializeBundlesToJsonText(
            bundles: List<SeedRagBookBundle>,
            prettyPrint: Boolean = false
        ): String {
            val booksJsonArray = JSONArray()
            for (bundle in bundles) {
                val b = bundle.book
                val bookJson = JSONObject().apply {
                    put("bookId", b.bookId)
                    put("ownerId", b.ownerId)
                    put("title", b.title)
                    put("author", b.author)
                    put("eraCategory", b.eraCategory)
                    put("summary", b.summary)
                    put("pageCount", b.pageCount)
                    put("folderCount", bundle.folders.size)
                    put("chunkCount", bundle.chunks.size)
                    put("isShared", b.isShared)
                    put("keywords", JSONArray(b.keywords))
                }
                val foldersJson = JSONArray()
                for (f in bundle.folders) {
                    foldersJson.put(
                        JSONObject().apply {
                            put("folderId", f.folderId)
                            put("bookId", f.bookId)
                            put("bookTitle", f.bookTitle)
                            put("ownerId", f.ownerId)
                            put("folderIndex", f.folderIndex)
                            put("folderTitle", f.folderTitle)
                            put("category", f.category)
                            put("pageRange", f.pageRange)
                            put("topicSummary", f.topicSummary)
                            put("chunkCount", f.chunkCount)
                            put("isShared", f.isShared)
                            put("keywords", JSONArray(f.keywords))
                        }
                    )
                }
                val chunksJson = JSONArray()
                for (c in bundle.chunks) {
                    chunksJson.put(
                        JSONObject().apply {
                            put("chunkId", c.chunkId)
                            put("bookId", c.bookId)
                            put("bookTitle", c.bookTitle)
                            put("ownerId", c.ownerId)
                            put("folderId", c.folderId)
                            put("folderTitle", c.folderTitle)
                            put("chunkIndex", c.chunkIndex)
                            put("pageRange", c.pageRange)
                            put("title", c.title)
                            put("content", c.content)
                            put("isShared", c.isShared)
                            put("keywords", JSONArray(c.keywords))
                        }
                    )
                }
                booksJsonArray.put(
                    JSONObject().apply {
                        put("book", bookJson)
                        put("folders", foldersJson)
                        put("chunks", chunksJson)
                    }
                )
            }
            val root = JSONObject().apply {
                put("backupSchemaVersion", 3)
                put("generatedAtIso", runCatching { Instant.now().toString() }.getOrDefault(""))
                put("totalBooks", bundles.size)
                put("totalFolders", bundles.sumOf { it.folders.size })
                put("totalChunks", bundles.sumOf { it.chunks.size })
                put("books", booksJsonArray)
            }
            return if (prettyPrint) root.toString(2) else root.toString()
        }

        fun normalizeSearchText(input: String): String {
            if (input.isBlank()) return ""
            return input
                .lowercase()
                .replace(DIACRITICS_REGEX, "")
                .replace(ALEF_REGEX, "ا")
                .replace('ة', 'ه')
                .replace('ى', 'ي')
                .replace('ؤ', 'و')
                .replace('ئ', 'ي')
                .replace(NON_ALNUM_REGEX, " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
        }

        fun stemArabicToken(rawToken: String): String {
            var t = rawToken
            when {
                t.length >= 5 && (t.startsWith("وال") || t.startsWith("بال") || t.startsWith("كال") || t.startsWith("فال")) ->
                    t = t.drop(3)
                t.length >= 4 && (t.startsWith("ال") || t.startsWith("لل")) ->
                    t = t.drop(2)
                t.length >= 5 && (t.startsWith("و") || t.startsWith("ف") || t.startsWith("ب") || t.startsWith("ل")) ->
                    t = t.drop(1)
            }
            when {
                t.length >= 6 && (t.endsWith("ات") || t.endsWith("ون") || t.endsWith("ين") || t.endsWith("ها") || t.endsWith("هم") || t.endsWith("كم") || t.endsWith("هن") || t.endsWith("ان")) ->
                    t = t.dropLast(2)
                t.length >= 5 && (t.endsWith("يه") || t.endsWith("ها")) ->
                    t = t.dropLast(2)
                t.length >= 5 && (t.endsWith("ه") || t.endsWith("ي")) ->
                    t = t.dropLast(1)
            }
            return t
        }

        fun extractSearchTokens(input: String): List<String> {
            val normalized = normalizeSearchText(input)
            if (normalized.isBlank()) return emptyList()
            return normalized.split(" ")
                .map { token ->
                    when {
                        token.length >= 5 && (token.startsWith("وال") || token.startsWith("بال") || token.startsWith("كال") || token.startsWith("فال")) ->
                            token.drop(3)
                        token.length >= 4 && (token.startsWith("ال") || token.startsWith("لل")) ->
                            token.drop(2)
                        else -> token
                    }
                }
                .filter { it.length >= 2 && it !in ARABIC_STOPWORDS }
                .distinct()
        }

        fun extractSearchStems(input: String): Set<String> {
            return extractSearchTokens(input)
                .map { stemArabicToken(it) }
                .filter { it.length >= 2 && it !in ARABIC_STOPWORDS }
                .toSet()
        }

        private fun buildCharTrigrams(normalized: String): Set<String> {
            val compact = normalized.replace(" ", "")
            if (compact.length < 3) return if (compact.isEmpty()) emptySet() else setOf(compact)
            val result = HashSet<String>(compact.length)
            for (i in 0..compact.length - 3) {
                result.add(compact.substring(i, i + 3))
            }
            return result
        }

        private fun diceSimilarity(a: Set<String>, b: Set<String>): Double {
            if (a.isEmpty() || b.isEmpty()) return 0.0
            var overlap = 0
            val smaller = if (a.size <= b.size) a else b
            val larger = if (a.size <= b.size) b else a
            for (gram in smaller) {
                if (gram in larger) overlap++
            }
            return (2.0 * overlap) / (a.size + b.size)
        }

        private fun countOccurrences(haystack: String, needle: String): Int {
            if (haystack.isEmpty() || needle.isEmpty()) return 0
            var count = 0
            var idx = haystack.indexOf(needle, 0)
            while (idx >= 0) {
                count++
                idx = haystack.indexOf(needle, idx + needle.length)
            }
            return count
        }
    }

    private fun requireAuthenticatedUid(): String {
        return authProvider()
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً للوصول إلى سحابة Firebase.")
    }

    /**
     * Loads the bundled pre-indexed books from the compressed APK asset.
     */
    fun loadBundledFiveBooks(): List<SeedRagBookBundle> = loadBundledFiveBooks(appContext)

    /**
     * Loads locally cached calibrated & user-converted PDF RAG bundles from `rag_backups/ramses_calibrated_cache.json.gz`.
     */
    fun loadCalibratedCacheBundles(): List<SeedRagBookBundle> {
        cachedCalibratedBundles?.let { return it }
        val ctx = appContext ?: return emptyList()
        return synchronized(SEED_LOCK) {
            cachedCalibratedBundles?.let { return@synchronized it }
            val cacheFile = File(File(ctx.filesDir, "rag_backups"), CALIBRATED_CACHE_FILE)
            val parsed = if (cacheFile.exists() && cacheFile.length() > 0L) {
                runCatching {
                    val text = decodePossiblyGzippedUtf8(cacheFile.inputStream())
                    parseBundlesFromJsonText(text)
                }.onFailure {
                    Log.w(TAG, "Calibrated cache read notice: ${it.message}")
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            rebuildCalibratedIndexesLocked(parsed)
            parsed
        }
    }

    private fun rebuildCalibratedIndexesLocked(bundles: List<SeedRagBookBundle>) {
        cachedCalibratedBundles = bundles
        cachedCalibratedFolderIndex = bundles.flatMap { it.folders }.associate { it.folderId to indexFolder(it) }
        cachedCalibratedChunkIndexByFolder = bundles.flatMap { it.chunks }.groupBy({ it.folderId }, { indexChunk(it) })
    }

    fun saveCalibratedCacheBundles(bundles: List<SeedRagBookBundle>) {
        val ctx = appContext ?: return
        synchronized(SEED_LOCK) {
            val distinct = bundles.distinctBy { it.book.bookId }
            rebuildCalibratedIndexesLocked(distinct)
            runCatching {
                val backupDir = File(ctx.filesDir, "rag_backups").apply { mkdirs() }
                val outFile = File(backupDir, CALIBRATED_CACHE_FILE)
                val payload = serializeBundlesToJsonText(distinct)
                GZIPOutputStream(outFile.outputStream().buffered()).use { gz ->
                    gz.write(payload.toByteArray(Charsets.UTF_8))
                }
            }.onFailure {
                Log.w(TAG, "Calibrated cache write notice: ${it.message}")
            }
        }
    }

    fun upsertCalibratedBundle(bundle: SeedRagBookBundle) {
        val current = loadCalibratedCacheBundles().associateBy { it.book.bookId }.toMutableMap()
        current[bundle.book.bookId] = bundle
        saveCalibratedCacheBundles(current.values.toList())
    }

    fun removeCalibratedBundle(bookId: String) {
        val current = loadCalibratedCacheBundles().filterNot { it.book.bookId == bookId }
        saveCalibratedCacheBundles(current)
        appContext?.let { ctx ->
            val pdfFile = File(File(ctx.filesDir, "rag_pdfs"), "$bookId.pdf")
            if (pdfFile.exists()) pdfFile.delete()
        }
    }

    /**
     * Merges the bundled APK corpus with all user-converted PDFs and cloud-pulled books stored in the calibrated cache.
     */
    fun loadAllLocalAndCalibratedBundles(): List<SeedRagBookBundle> {
        val bundled = loadBundledFiveBooks()
        val cached = loadCalibratedCacheBundles()
        val merged = LinkedHashMap<String, SeedRagBookBundle>(bundled.size + cached.size)
        for (b in bundled) merged[b.book.bookId] = b
        for (c in cached) {
            val existing = merged[c.book.bookId]
            if (existing == null || c.chunks.size >= existing.chunks.size) {
                merged[c.book.bookId] = c
            }
        }
        return merged.values.toList()
    }

    /**
     * Real-time stream of shared Cloud Firebase books (`/rag_books` where `isShared == true`).
     * Call ONLY when authenticated.
     */
    fun observeSharedBooks(): Flow<List<CloudRagBook>> {
        val firestore = db ?: return flowOf(emptyList())
        return firestore.collection("rag_books")
            .whereEqualTo("isShared", true)
            .snapshots()
            .map { snapshot -> snapshot.documents.map { CloudRagBook.fromSnapshot(it) } }
    }

    /**
     * Real-time stream of book-scoped shared small folders (`/rag_folders` where `isShared == true`
     * AND parent `bookId` is in currently shared `/rag_books`).
     * Aligned with `canReadRagFolder()` security rules (`<= 8` `get()` lookups per slice).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSharedFolders(): Flow<List<CloudRagFolder>> {
        val firestore = db ?: return flowOf(emptyList())
        return observeSharedBooks().flatMapLatest { sharedBooks ->
            val sharedBookIds = sharedBooks
                .filter { it.isShared }
                .map { it.bookId }
                .filter { it.isNotBlank() }
                .distinct()
            if (sharedBookIds.isEmpty()) {
                flowOf(emptyList())
            } else {
                val sliceFlows = sharedBookIds.chunked(MAX_BOOK_IN_QUERY_SIZE).map { slice ->
                    firestore.collection("rag_folders")
                        .whereEqualTo("isShared", true)
                        .whereIn("bookId", slice)
                        .snapshots()
                        .map { snapshot -> snapshot.documents.map { CloudRagFolder.fromSnapshot(it) } }
                        .catch { err ->
                            val fsEx = err as? FirebaseFirestoreException
                                ?: (err.cause as? FirebaseFirestoreException)
                            if (fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && authProvider() != null) {
                                // Mid-revocation race before observeSharedBooks emits updated slice
                                emit(emptyList())
                            } else {
                                throw err
                            }
                        }
                }
                combine(sliceFlows) { slices ->
                    slices.flatMap { it }.distinctBy { it.folderId }
                }
            }
        }
    }

    /**
     * Real-time stream of all Cloud RAG books accessible to the current user (owned private + shared).
     */
    fun observeAccessibleBooks(): Flow<List<CloudRagBook>> {
        val firestore = db ?: return flowOf(emptyList())
        val uid = authProvider()
        if (uid.isNullOrBlank()) return observeSharedBooks()
        val ownedFlow = firestore.collection("rag_books")
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { snapshot -> snapshot.documents.map { CloudRagBook.fromSnapshot(it) } }
        return combine(observeSharedBooks(), ownedFlow) { shared, owned ->
            (owned + shared).distinctBy { it.bookId }
        }
    }

    /**
     * Real-time stream of all Cloud RAG folders accessible to the current user (owned private + shared).
     */
    fun observeAccessibleFolders(): Flow<List<CloudRagFolder>> {
        val firestore = db ?: return flowOf(emptyList())
        val uid = authProvider()
        if (uid.isNullOrBlank()) return observeSharedFolders()
        val ownedFlow = firestore.collection("rag_folders")
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { snapshot -> snapshot.documents.map { CloudRagFolder.fromSnapshot(it) } }
        return combine(observeSharedFolders(), ownedFlow) { shared, owned ->
            (owned + shared).distinctBy { it.folderId }
        }
    }

    private suspend fun getWithOptionalServer(
        query: com.google.firebase.firestore.Query,
        forceServer: Boolean
    ): com.google.firebase.firestore.QuerySnapshot {
        if (!forceServer) return query.get().await()
        return try {
            query.get(Source.SERVER).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsEx = e as? FirebaseFirestoreException ?: (e.cause as? FirebaseFirestoreException)
            if (fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            query.get(Source.DEFAULT).await()
        }
    }

    suspend fun getSharedBooks(forceServer: Boolean = false): Result<List<CloudRagBook>> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud Firestore is unavailable in offline build."))
        return try {
            val sharedSnap = getWithOptionalServer(
                firestore.collection("rag_books").whereEqualTo("isShared", true),
                forceServer
            )
            val sharedList = sharedSnap.documents.map { CloudRagBook.fromSnapshot(it) }
            val uid = authProvider()
            val ownedList = if (!uid.isNullOrBlank()) {
                try {
                    getWithOptionalServer(
                        firestore.collection("rag_books").whereEqualTo("ownerId", uid),
                        forceServer
                    ).documents.map { CloudRagBook.fromSnapshot(it) }
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            Result.success((ownedList + sharedList).distinctBy { it.bookId })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "rag_books")
            Result.failure(e)
        }
    }

    suspend fun getSharedFolders(forceServer: Boolean = false): Result<List<CloudRagFolder>> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud Firestore is unavailable in offline build."))
        return try {
            val accessibleBooks = getSharedBooks(forceServer = forceServer).getOrThrow()
            val uid = authProvider()
            val ownedList = if (!uid.isNullOrBlank()) {
                try {
                    getWithOptionalServer(
                        firestore.collection("rag_folders").whereEqualTo("ownerId", uid),
                        forceServer
                    ).documents.map { CloudRagFolder.fromSnapshot(it) }
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }

            val otherSharedBookIds = accessibleBooks
                .filter { it.isShared && it.ownerId != uid }
                .map { it.bookId }
                .filter { it.isNotBlank() }
                .distinct()

            val sharedOtherList = mutableListOf<CloudRagFolder>()
            for (slice in otherSharedBookIds.chunked(MAX_BOOK_IN_QUERY_SIZE)) {
                try {
                    val snap = getWithOptionalServer(
                        firestore.collection("rag_folders")
                            .whereEqualTo("isShared", true)
                            .whereIn("bookId", slice),
                        forceServer
                    )
                    sharedOtherList.addAll(snap.documents.map { CloudRagFolder.fromSnapshot(it) })
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        for (bid in slice) {
                            try {
                                val singleSnap = getWithOptionalServer(
                                    firestore.collection("rag_folders")
                                        .whereEqualTo("isShared", true)
                                        .whereEqualTo("bookId", bid),
                                    forceServer
                                )
                                sharedOtherList.addAll(singleSnap.documents.map { CloudRagFolder.fromSnapshot(it) })
                            } catch (inner: FirebaseFirestoreException) {
                                if (inner.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw inner
                            }
                        }
                    } else {
                        throw e
                    }
                }
            }

            Result.success((ownedList + sharedOtherList).distinctBy { it.folderId })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "rag_folders")
            Result.failure(e)
        }
    }

    suspend fun getBookById(bookId: String): Result<CloudRagBook?> {
        val firestore = db ?: return Result.success(null)
        return try {
            val snap = firestore.collection("rag_books").document(bookId).get().await()
            Result.success(if (snap.exists()) CloudRagBook.fromSnapshot(snap) else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "rag_books/$bookId")
            Result.failure(e)
        }
    }

    suspend fun getChunksForFolder(folderId: String): Result<List<CloudRagChunk>> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud Firestore is unavailable in offline build."))
        return try {
            val uid = authProvider()
            if (uid.isNullOrBlank()) {
                // Unauthenticated callers must hit Firestore rules directly and fail with PERMISSION_DENIED
                val unauthSnap = firestore.collection("rag_chunks")
                    .whereEqualTo("isShared", true)
                    .whereEqualTo("folderId", folderId)
                    .get()
                    .await()
                return Result.success(
                    unauthSnap.documents.map { CloudRagChunk.fromSnapshot(it) }.sortedBy { it.chunkIndex }
                )
            }

            // 1. Query owner's chunks first (0 rule get() lookups; succeeds for both shared and private owner folders)
            val ownedChunks = try {
                firestore.collection("rag_chunks")
                    .whereEqualTo("ownerId", uid)
                    .whereEqualTo("folderId", folderId)
                    .get()
                    .await()
                    .documents
                    .map { CloudRagChunk.fromSnapshot(it) }
            } catch (_: Exception) {
                emptyList()
            }
            if (ownedChunks.isNotEmpty()) {
                return Result.success(ownedChunks.distinctBy { it.chunkId }.sortedBy { it.chunkIndex })
            }

            // 2. Otherwise query shared chunks for non-owned folder (rules enforce parent folder & parent book isShared == true)
            val rawSharedChunks = try {
                firestore.collection("rag_chunks")
                    .whereEqualTo("isShared", true)
                    .whereEqualTo("folderId", folderId)
                    .get()
                    .await()
                    .documents
                    .map { CloudRagChunk.fromSnapshot(it) }
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    emptyList()
                } else {
                    throw e
                }
            }

            val nonOwnerBookIds = rawSharedChunks
                .filter { it.ownerId != uid }
                .map { it.bookId }
                .distinct()
            val verifiedSharedBookIds = if (nonOwnerBookIds.isEmpty()) {
                emptySet()
            } else {
                nonOwnerBookIds.filter { bid ->
                    val book = getBookById(bid).getOrNull()
                    book != null && book.isShared
                }.toSet()
            }
            val sharedChunks = rawSharedChunks.filter { chunk ->
                chunk.ownerId == uid || chunk.bookId in verifiedSharedBookIds
            }
            Result.success(sharedChunks.distinctBy { it.chunkId }.sortedBy { it.chunkIndex })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "rag_chunks?folderId=$folderId")
            Result.failure(e)
        }
    }

    private suspend fun commitBatchWithRetry(
        buildBatch: (com.google.firebase.firestore.WriteBatch) -> Unit
    ) {
        val firestore = db ?: throw IllegalStateException("Cloud Firestore is unavailable in offline build.")
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                val batch = firestore.batch()
                buildBatch(batch)
                batch.commit().await()
                return
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
                if (attempt == 0) {
                    delay(350L)
                }
            }
        }
        throw lastError ?: IllegalStateException("Firestore batch commit failed")
    }

    /**
     * Uploads a structured book (metadata + small folders + cited chunks) to Cloud Firestore
     * in parent-first batches sized within Firestore's 20-getAfter-calls-per-batch rule ceiling.
     */
    suspend fun uploadBookBundle(bundle: SeedRagBookBundle): Result<Unit> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Cloud Firestore is unavailable in offline build."))
        try {
            val uid = requireAuthenticatedUid()
            val normalizedShared = bundle.book.isShared
            val bookPayload = bundle.book.copy(isShared = normalizedShared).toCreateMap(uid)
            val folderEntries = bundle.folders.map { folder ->
                folder.folderId to folder.copy(
                    bookId = bundle.book.bookId,
                    isShared = normalizedShared
                ).toCreateMap(uid)
            }
            val chunkEntries = bundle.chunks.map { chunk ->
                chunk.chunkId to chunk.copy(
                    bookId = bundle.book.bookId,
                    isShared = normalizedShared
                ).toCreateMap(uid)
            }

            // Stage 1: Commit parent book + first slice of folders (<= 15 getAfter calls per batch)
            val folderSlices = folderEntries.chunked(MAX_FOLDER_BATCH_OPS)
            if (folderSlices.isEmpty()) {
                commitBatchWithRetry { batch ->
                    batch.set(firestore.collection("rag_books").document(bundle.book.bookId), bookPayload)
                }
            } else {
                for ((idx, slice) in folderSlices.withIndex()) {
                    commitBatchWithRetry { batch ->
                        if (idx == 0) {
                            batch.set(firestore.collection("rag_books").document(bundle.book.bookId), bookPayload)
                        }
                        for ((docId, payload) in slice) {
                            batch.set(firestore.collection("rag_folders").document(docId), payload)
                        }
                    }
                }
            }

            // Stage 2: Commit chunks in slices of <= 9 (2 getAfter calls/chunk = <= 18 calls/batch)
            for (slice in chunkEntries.chunked(MAX_CHUNK_BATCH_OPS)) {
                commitBatchWithRetry { batch ->
                    for ((docId, payload) in slice) {
                        batch.set(firestore.collection("rag_chunks").document(docId), payload)
                    }
                }
            }
            instanceCloudChunksCache.clear()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rag_books/${bundle.book.bookId}")
            Result.failure(e)
        }
    }

    /**
     * Updates sharing state (`isShared`) consistently across a book, all its folders, and all its chunks
     * owned by the currently authenticated user.
     */
    suspend fun setBookShared(bookId: String, isShared: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Cloud Firestore is unavailable in offline build."))
        try {
            val uid = requireAuthenticatedUid()
            val bookRef = firestore.collection("rag_books").document(bookId)
            val bookSnap = bookRef.get().await()
            if (!bookSnap.exists()) {
                return@withContext Result.failure(NoSuchElementException("Book '$bookId' does not exist."))
            }
            val ownerId = bookSnap.getString("ownerId").orEmpty()
            if (ownerId != uid) {
                return@withContext Result.failure(SecurityException("Only the book owner can change sharing permissions."))
            }

            val folderRefs = firestore.collection("rag_folders")
                .whereEqualTo("ownerId", uid)
                .whereEqualTo("bookId", bookId)
                .get()
                .await()
                .documents
                .map { it.reference }

            val chunkRefs = firestore.collection("rag_chunks")
                .whereEqualTo("ownerId", uid)
                .whereEqualTo("bookId", bookId)
                .get()
                .await()
                .documents
                .map { it.reference }

            val updatePayload = mapOf(
                "isShared" to isShared,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Update book + folders first so getAfter(book) & getAfter(folder) match incoming isShared
            val folderSlices = folderRefs.chunked(MAX_FOLDER_BATCH_OPS)
            if (folderSlices.isEmpty()) {
                val batch = firestore.batch()
                batch.update(bookRef, updatePayload)
                batch.commit().await()
            } else {
                for ((idx, slice) in folderSlices.withIndex()) {
                    val batch = firestore.batch()
                    if (idx == 0) {
                        batch.update(bookRef, updatePayload)
                    }
                    for (ref in slice) {
                        batch.update(ref, updatePayload)
                    }
                    batch.commit().await()
                }
            }

            for (slice in chunkRefs.chunked(MAX_CHUNK_BATCH_OPS)) {
                val batch = firestore.batch()
                for (ref in slice) {
                    batch.update(ref, updatePayload)
                }
                batch.commit().await()
            }

            instanceCloudChunksCache.clear()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rag_books/$bookId")
            Result.failure(e)
        }
    }

    /**
     * Deletes a book and cascades deletion across all child chunks and folders so no orphaned records remain.
     */
    suspend fun deleteBookBundle(bookId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val ctx = appContext
            if (ctx != null) {
                runCatching { com.example.service.PdfToCloudRagConverter.resolveStoredPdfFile(ctx, bookId)?.delete() }
            }
            val uid = authProvider()
            val firestore = db
            if (firestore == null || uid.isNullOrBlank()) {
                removeCalibratedBundle(bookId)
                runCatching { writeLocalBackupSnapshot() }
                return@withContext Result.success(Unit)
            }
            val bookRef = firestore.collection("rag_books").document(bookId)
            val bookSnap = bookRef.get().await()
            if (!bookSnap.exists()) {
                removeCalibratedBundle(bookId)
                return@withContext Result.success(Unit)
            }
            if (bookSnap.getString("ownerId") != uid) {
                return@withContext Result.failure(SecurityException("Only the book owner can delete this book."))
            }

            val chunkRefs = firestore.collection("rag_chunks")
                .whereEqualTo("ownerId", uid)
                .whereEqualTo("bookId", bookId)
                .get()
                .await()
                .documents
                .map { it.reference }

            val folderRefs = firestore.collection("rag_folders")
                .whereEqualTo("ownerId", uid)
                .whereEqualTo("bookId", bookId)
                .get()
                .await()
                .documents
                .map { it.reference }

            // Delete leaves first (chunks -> folders -> book) so non-owners never see dangling children
            val allDeletes = chunkRefs + folderRefs + bookRef
            for (slice in allDeletes.chunked(MAX_DELETE_BATCH_OPS)) {
                val batch = firestore.batch()
                for (ref in slice) {
                    batch.delete(ref)
                }
                batch.commit().await()
            }
            removeCalibratedBundle(bookId)
            instanceCloudChunksCache.clear()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "rag_books/$bookId")
            Result.failure(e)
        }
    }

    /**
     * Full bidirectional Old-vs-New Calibration with Cloud Firebase Store (`rag_books`, `rag_folders`, `rag_chunks`).
     * - Forces live server fetch (`Source.SERVER`) so older APK installs (e.g., 6 books) immediately discover all 17–18+ remote books.
     * - Pulls new or richer remote cloud books (including user PDFs uploaded from other sessions/devices) into local calibrated cache.
     * - Pushes missing bundled or locally converted PDF books up to Firebase Store.
     * - Repairs/re-calibrates owned outdated remote books whose folderCount/chunkCount/title diverges from canonical local bundles.
     */
    suspend fun calibrateWithFirebaseStore(
        onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }
    ): Result<RagCalibrationReport> = withContext(Dispatchers.IO) {
        if (db == null) {
            return@withContext Result.failure(IllegalStateException("Cloud Firestore is unavailable in offline build."))
        }
        try {
            val uid = requireAuthenticatedUid()
            val localMergedBefore = loadAllLocalAndCalibratedBundles()
            val localById = localMergedBefore.associateBy { it.book.bookId }.toMutableMap()
            val bundledCount = loadBundledFiveBooks().size

            onProgress("جارٍ فحص الكتب المتاحة على Firebase Store (المعايرة السحابية)...", 1, 4)
            val remoteBooks = getSharedBooks(forceServer = true).getOrThrow()
            val remoteFolders = getSharedFolders(forceServer = true).getOrThrow()
            val remoteById = remoteBooks.associateBy { it.bookId }
            val remoteFoldersByBook = remoteFolders.groupBy { it.bookId }

            var pulledFromCloud = 0
            var pushedToCloud = 0
            var updatedOwned = 0

            // 1. Pull new or updated remote cloud books down into persistent local calibrated cache
            val booksToPull = remoteBooks.filter { rBook ->
                val localMatch = localById[rBook.bookId]
                val rFolderCount = remoteFoldersByBook[rBook.bookId]?.size ?: rBook.folderCount
                localMatch == null ||
                    (rBook.ownerId != uid && (rBook.chunkCount > localMatch.chunks.size || rFolderCount > localMatch.folders.size))
            }
            for ((idx, rBook) in booksToPull.withIndex()) {
                onProgress(
                    "تنزيل كتاب سحابي جديد «${rBook.title}» من Firebase Store (${idx + 1}/${booksToPull.size})...",
                    idx + 1,
                    booksToPull.size.coerceAtLeast(1)
                )
                val rFolders = remoteFoldersByBook[rBook.bookId].orEmpty().sortedBy { it.folderIndex }
                val rChunks = rFolders.flatMap { folder ->
                    getChunksForFolder(folder.folderId).getOrNull().orEmpty()
                }
                if (rFolders.isNotEmpty() || rBook.folderCount == 0) {
                    val pulledBundle = SeedRagBookBundle(
                        book = rBook.copy(
                            folderCount = rFolders.size.coerceAtLeast(rBook.folderCount),
                            chunkCount = rChunks.size.coerceAtLeast(rBook.chunkCount)
                        ),
                        folders = rFolders,
                        chunks = rChunks
                    )
                    localById[rBook.bookId] = pulledBundle
                    upsertCalibratedBundle(pulledBundle)
                    pulledFromCloud++
                }
            }

            // 2. Push missing local/bundled/converted books AND re-calibrate outdated owned remote books
            val missingOnCloud = localById.values.filter { it.book.bookId !in remoteById }
            val outdatedOwnedOnCloud = localById.values.filter { localBundle ->
                val remote = remoteById[localBundle.book.bookId] ?: return@filter false
                if (remote.ownerId != uid) return@filter false
                val rFolderCount = remoteFoldersByBook[localBundle.book.bookId]?.size ?: remote.folderCount
                remote.chunkCount != localBundle.chunks.size ||
                    remote.folderCount != localBundle.folders.size ||
                    rFolderCount != localBundle.folders.size ||
                    remote.title != localBundle.book.title
            }

            val totalPushOps = missingOnCloud.size + outdatedOwnedOnCloud.size
            var opStep = 0

            for (bundle in missingOnCloud) {
                opStep++
                onProgress(
                    "رفع كتاب «${bundle.book.title}» إلى Firebase Store ($opStep/${totalPushOps.coerceAtLeast(1)})...",
                    opStep,
                    totalPushOps.coerceAtLeast(1)
                )
                uploadBookBundle(bundle).getOrThrow()
                pushedToCloud++
            }

            for (bundle in outdatedOwnedOnCloud) {
                opStep++
                onProgress(
                    "تحديث ومعايرة «${bundle.book.title}» بين النسخة القديمة والجديدة ($opStep/${totalPushOps.coerceAtLeast(1)})...",
                    opStep,
                    totalPushOps.coerceAtLeast(1)
                )
                // Re-create cleanly so createdAt/affectedKeys rules remain 100% compliant and stale chunks are removed
                deleteBookBundle(bundle.book.bookId).getOrThrow()
                uploadBookBundle(bundle).getOrThrow()
                if (!loadBundledFiveBooks().any { it.book.bookId == bundle.book.bookId }) {
                    upsertCalibratedBundle(bundle)
                }
                updatedOwned++
            }

            instanceCloudChunksCache.clear()
            val finalAllBundles = loadAllLocalAndCalibratedBundles()
            runCatching { writeLocalBackupSnapshot() }

            val totalBooks = finalAllBundles.size
            val totalFolders = finalAllBundles.sumOf { it.folders.size }
            val totalChunks = finalAllBundles.sumOf { it.chunks.size }
            val summary = buildString {
                append("تمت المعايرة الكاملة مع Firebase Store • $totalBooks كتاباً و$totalFolders مجلداً صغيراً")
                val deltas = mutableListOf<String>()
                if (pulledFromCloud > 0) deltas.add("تنزيل $pulledFromCloud من السحابة")
                if (pushedToCloud > 0) deltas.add("رفع $pushedToCloud للسحابة")
                if (updatedOwned > 0) deltas.add("معايرة وتحديث $updatedOwned")
                if (deltas.isNotEmpty()) {
                    append(" (${deltas.joinToString(" • ")})")
                }
            }

            Result.success(
                RagCalibrationReport(
                    bundledBooksCount = bundledCount,
                    cloudBooksBeforeCount = remoteBooks.size,
                    pulledFromCloudCount = pulledFromCloud,
                    pushedToCloudCount = pushedToCloud,
                    updatedCount = updatedOwned,
                    totalBooksAfterCount = totalBooks,
                    totalFoldersAfterCount = totalFolders,
                    totalChunksAfterCount = totalChunks,
                    statusSummary = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud RAG calibration error", e)
            Result.failure(e)
        }
    }

    /**
     * Backward-compatible entry point delegating to bidirectional [calibrateWithFirebaseStore].
     */
    suspend fun ensureFiveSeedBooksSynced(
        onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }
    ): Result<Int> {
        return calibrateWithFirebaseStore(onProgress).map { it.totalBooksAfterCount }
    }

    /**
     * Builds a complete, versioned JSON backup of all indexed RAG books (all bundled books,
     * locally converted PDF books, plus any Cloud Firestore books).
     */
    suspend fun buildLibraryBackupJson(): String = withContext(Dispatchers.IO) {
        val localMerged = loadAllLocalAndCalibratedBundles()
        val seedByBookId = localMerged.associateBy { it.book.bookId }.toMutableMap()

        val uid = authProvider()
        if (!uid.isNullOrBlank()) {
            val cloudBooks = getSharedBooks().getOrNull().orEmpty()
            val cloudFolders = getSharedFolders().getOrNull().orEmpty()
            for (cBook in cloudBooks) {
                if (!seedByBookId.containsKey(cBook.bookId)) {
                    val bFolders = cloudFolders.filter { it.bookId == cBook.bookId }.sortedBy { it.folderIndex }
                    val bChunks = bFolders.flatMap { f ->
                        getChunksForFolder(f.folderId).getOrNull().orEmpty()
                    }
                    seedByBookId[cBook.bookId] = SeedRagBookBundle(
                        book = cBook,
                        folders = bFolders,
                        chunks = bChunks
                    )
                }
            }
        }

        serializeBundlesToJsonText(seedByBookId.values.toList())
    }

    /**
     * Writes an automatic compressed local backup snapshot (`rag_backups/ramses_books_rag_backup.json.gz`)
     * inside app internal storage so the partitioned book library is always safely backed up on device.
     */
    suspend fun writeLocalBackupSnapshot(): File? = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext null
        try {
            val backupDir = File(ctx.filesDir, "rag_backups").apply { mkdirs() }
            val outFile = File(backupDir, "ramses_books_rag_backup.json.gz")
            val jsonPayload = buildLibraryBackupJson()
            GZIPOutputStream(outFile.outputStream().buffered()).use { gz ->
                gz.write(jsonPayload.toByteArray(Charsets.UTF_8))
            }
            outFile
        } catch (e: Exception) {
            Log.w(TAG, "Local RAG backup snapshot notice: ${e.message}")
            null
        }
    }

    /**
     * Two-stage Small-Folder -> Cited-Chunk hybrid lexical + Arabic morphological stem + IDF + 3-gram RAG retrieval.
     * Searches across bundled books, user-converted PDFs, calibrated cache, and live Cloud Firestore.
     */
    suspend fun retrieveRelevantPassages(
        query: String,
        cachedCloudFolders: List<CloudRagFolder> = emptyList(),
        topFoldersLimit: Int = 4,
        topChunksLimit: Int = 5,
        prioritizeUserBooks: Boolean = false
    ): List<RetrievedRagPassage> = withContext(Dispatchers.IO) {
        val tokens = extractSearchTokens(query)
        val queryStems = extractSearchStems(query)
        val normQuery = normalizeSearchText(query)
        if (tokens.isEmpty() && normQuery.length < 3) return@withContext emptyList()
        val queryTrigrams = buildCharTrigrams(normQuery)

        loadBundledFiveBooks()
        loadCalibratedCacheBundles()
        val seedFolderIdxMap = cachedSeedFolderIndex.orEmpty()
        val seedChunksIdxByFolder = cachedSeedChunkIndexByFolder.orEmpty()
        val calibratedFolderIdxMap = cachedCalibratedFolderIndex.orEmpty()
        val calibratedChunksIdxByFolder = cachedCalibratedChunkIndexByFolder.orEmpty()

        val uid = authProvider()
        val isSignedIn = !uid.isNullOrBlank()
        val cloudFolders = if (cachedCloudFolders.isNotEmpty()) {
            if (isSignedIn && cachedCloudFolders.all { it.ownerId.isBlank() }) {
                (getSharedFolders().getOrNull().orEmpty() + cachedCloudFolders).distinctBy { it.folderId }
            } else {
                cachedCloudFolders
            }
        } else if (isSignedIn) {
            getSharedFolders().getOrNull().orEmpty()
        } else {
            emptyList()
        }

        // Priority: live Cloud / Calibrated folders override static seed folders with matching folderId
        val mergedIndexedFolders: List<IndexedFolder> = buildMap {
            putAll(seedFolderIdxMap)
            putAll(calibratedFolderIdxMap)
            for (cf in cloudFolders) {
                val cachedSeed = calibratedFolderIdxMap[cf.folderId] ?: seedFolderIdxMap[cf.folderId]
                if (cachedSeed != null &&
                    cachedSeed.folder.folderTitle == cf.folderTitle &&
                    cachedSeed.folder.topicSummary == cf.topicSummary
                ) {
                    put(cf.folderId, cachedSeed.copy(folder = cf))
                } else {
                    put(cf.folderId, indexFolder(cf))
                }
            }
        }.values.toList()

        if (mergedIndexedFolders.isEmpty()) return@withContext emptyList()

        // Compute inverse document frequency (IDF) weights per query token across folders
        val totalFolders = mergedIndexedFolders.size.coerceAtLeast(1)
        val tokenIdf = tokens.associateWith { tok ->
            val df = mergedIndexedFolders.count { idxF ->
                idxF.titleNorm.contains(tok) ||
                    idxF.summaryNorm.contains(tok) ||
                    idxF.kwNorm.any { it.contains(tok) }
            }
            1.0 + kotlin.math.ln((totalFolders + 1.0) / (df + 1.0))
        }

        // Stage 1: Score & rank small thematic folders
        val rankedFolders = mergedIndexedFolders
            .map { idxF ->
                var score = 0.0
                val exactPhraseHit = normQuery.length >= 4 && (idxF.titleNorm.contains(normQuery) || idxF.summaryNorm.contains(normQuery))
                if (exactPhraseHit) {
                    score += 8.5
                }
                var lexicalHits = 0
                for (tok in tokens) {
                    val idf = tokenIdf[tok] ?: 1.0
                    var matchedToken = false
                    if (idxF.titleNorm.contains(tok)) {
                        score += 3.2 * idf
                        matchedToken = true
                    }
                    if (idxF.kwNorm.any { it.contains(tok) || tok.contains(it) }) {
                        score += 2.9 * idf
                        matchedToken = true
                    }
                    if (idxF.summaryNorm.contains(tok)) {
                        score += 1.6 * idf
                        matchedToken = true
                    }
                    if (idxF.bookNorm.contains(tok)) {
                        score += 1.0 * idf
                        matchedToken = true
                    }
                    if (matchedToken) lexicalHits++
                }
                // Arabic light-stem morphological overlap (catches plurals/possessives/clitics)
                val stemHits = queryStems.count { it in idxF.stems }
                if (stemHits > 0) {
                    score += stemHits * 2.1
                }
                // Character 3-gram similarity bonus ONLY when at least one lexical/stem/phrase match exists
                if (exactPhraseHit || lexicalHits > 0 || stemHits > 0) {
                    val trigramSim = diceSimilarity(queryTrigrams, idxF.trigrams)
                    if (trigramSim >= 0.18) {
                        score += trigramSim * 4.5
                    }
                    if (prioritizeUserBooks && idxF.folder.bookId.startsWith("book_usr_")) {
                        score *= 1.35
                        score += 2.5
                    }
                }
                idxF.folder to score
            }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(topFoldersLimit)

        if (rankedFolders.isEmpty()) return@withContext emptyList()

        // Stage 2: Resolve chunks instantly from pre-indexed local/calibrated cache, fetching missing cloud-only folders in parallel
        val missingCloudFolderIds = rankedFolders
            .map { it.first.folderId }
            .filter { fid ->
                val hasLocal = !(calibratedChunksIdxByFolder[fid] ?: seedChunksIdxByFolder[fid]).isNullOrEmpty()
                !hasLocal && isSignedIn && !instanceCloudChunksCache.containsKey(fid)
            }

        if (missingCloudFolderIds.isNotEmpty()) {
            coroutineScope {
                missingCloudFolderIds.map { fid ->
                    async {
                        val cloudChunks = withTimeoutOrNull(1800L) {
                            getChunksForFolder(fid).getOrNull()
                        }
                        if (!cloudChunks.isNullOrEmpty()) {
                            instanceCloudChunksCache[fid] = cloudChunks.map { indexChunk(it) }
                        }
                    }
                }.awaitAll()
            }
        }

        val candidateChunks = mutableListOf<Pair<CloudRagChunk, Double>>()
        for ((folder, folderScore) in rankedFolders) {
            val localChunksForFolder = (calibratedChunksIdxByFolder[folder.folderId]
                ?: seedChunksIdxByFolder[folder.folderId]).orEmpty()
            val indexedChunks: List<IndexedChunk> = if (localChunksForFolder.isNotEmpty()) {
                localChunksForFolder
            } else {
                instanceCloudChunksCache[folder.folderId].orEmpty()
            }

            for (idxC in indexedChunks) {
                var cScore = folderScore * 0.35
                val exactChunkHit = normQuery.length >= 4 && idxC.contentNorm.contains(normQuery)
                if (exactChunkHit) {
                    cScore += 9.5
                }
                var chunkLexicalHits = 0
                for (tok in tokens) {
                    val idf = tokenIdf[tok] ?: 1.0
                    var hit = false
                    if (idxC.titleNorm.contains(tok)) {
                        cScore += 3.0 * idf
                        hit = true
                    }
                    if (idxC.kwNorm.any { it.contains(tok) }) {
                        cScore += 2.5 * idf
                        hit = true
                    }
                    val occurrences = countOccurrences(idxC.contentNorm, tok)
                    if (occurrences > 0) {
                        cScore += minOf(occurrences * 1.6 * idf, 7.5)
                        hit = true
                    }
                    if (hit) chunkLexicalHits++
                }
                val chunkStemHits = queryStems.count { it in idxC.stems }
                if (chunkStemHits > 0) {
                    cScore += chunkStemHits * 1.8
                }
                if ((exactChunkHit || chunkLexicalHits > 0 || chunkStemHits > 0) && cScore > 1.2) {
                    val finalChunkScore = if (prioritizeUserBooks && idxC.chunk.bookId.startsWith("book_usr_")) {
                        (cScore * 1.35) + 2.5
                    } else {
                        cScore
                    }
                    candidateChunks.add(idxC.chunk to finalChunkScore)
                }
            }
        }

        candidateChunks
            .sortedByDescending { it.second }
            .distinctBy { it.first.chunkId }
            .take(topChunksLimit)
            .map { (chunk, score) -> RetrievedRagPassage(chunk = chunk, score = score) }
    }

    /**
     * Scalable Book-First multi-angle retrieval for heavy Deep Research.
     * Balances chunks across multiple relevant books (including user-uploaded PDFs)
     * so large libraries with dozens of books all contribute proportionally.
     */
    suspend fun retrieveDeepResearchBookPassages(
        query: String,
        cachedCloudFolders: List<CloudRagFolder> = emptyList(),
        maxPassages: Int = 24,
        perBookCap: Int = 5
    ): List<RetrievedRagPassage> = withContext(Dispatchers.IO) {
        val primaryHits = retrieveRelevantPassages(
            query = query,
            cachedCloudFolders = cachedCloudFolders,
            topFoldersLimit = 22,
            topChunksLimit = maxPassages * 2,
            prioritizeUserBooks = true
        ).filter { it.score >= 1.15 }

        val normTokens = normalizeSearchText(query)
            .split(" ")
            .filter { it.length > 2 }
            .distinct()
        val expandedQueries = listOfNotNull(
            normTokens.take(6).joinToString(" ").takeIf { it.isNotBlank() && it != query },
            normTokens.drop(3).take(5).joinToString(" ").takeIf { it.isNotBlank() && it != query }
        ).distinct()

        val allHits = primaryHits.toMutableList()
        for (subQ in expandedQueries) {
            val subHits = retrieveRelevantPassages(
                query = subQ,
                cachedCloudFolders = cachedCloudFolders,
                topFoldersLimit = 16,
                topChunksLimit = maxPassages,
                prioritizeUserBooks = true
            ).filter { it.score >= 1.2 }
            allHits.addAll(subHits)
        }

        val deduplicated = allHits
            .groupBy { it.chunk.chunkId }
            .map { (_, group) -> group.maxByOrNull { it.score }!! }
            .sortedByDescending { it.score }

        // Enforce balanced multi-book coverage while reserving slots up to maxPassages
        val balanced = mutableListOf<RetrievedRagPassage>()
        val perBookCount = mutableMapOf<String, Int>()
        val overflow = mutableListOf<RetrievedRagPassage>()
        for (item in deduplicated) {
            val bid = item.chunk.bookId.ifBlank { item.chunk.bookTitle }
            val currentForBook = perBookCount[bid] ?: 0
            if (currentForBook < perBookCap && balanced.size < maxPassages) {
                balanced.add(item)
                perBookCount[bid] = currentForBook + 1
            } else {
                overflow.add(item)
            }
        }
        if (balanced.size < maxPassages && overflow.isNotEmpty()) {
            for (extra in overflow) {
                if (balanced.size >= maxPassages) break
                balanced.add(extra)
            }
        }
        balanced
    }

    suspend fun getChunksForFolderLocalOrCloud(folderId: String): List<CloudRagChunk> = withContext(Dispatchers.IO) {
        val cloudChunks = if (!authProvider().isNullOrBlank()) {
            getChunksForFolder(folderId).getOrNull()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        if (cloudChunks != null) return@withContext cloudChunks

        loadAllLocalAndCalibratedBundles()
            .flatMap { it.chunks }
            .filter { it.folderId == folderId }
            .sortedBy { it.chunkIndex }
    }
}
