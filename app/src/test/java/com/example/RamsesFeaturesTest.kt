package com.example

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.GlassThemeMode
import com.example.data.model.MessageSender
import com.example.data.model.PharaonicQuizBank
import com.example.data.model.SavedBookmarkEntity
import com.example.data.model.SceneEnvironmentTheme
import com.example.service.ConversationExporter
import com.example.ui.viewmodel.RamsesViewModel
import com.example.widget.RamsesWidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RamsesFeaturesTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `Room v4 ChatDao pinned-first sorting BookmarkDao CRUD and MIGRATION_3_4 succeed cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Test Room v4 DAOs in-memory
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val chatDao = db.chatDao()
            val bookmarkDao = db.bookmarkDao()

            val olderSession = ChatSession(
                id = "sess_old",
                title = "حكمة قادش",
                updatedAt = 1_000L,
                isPinned = false
            )
            val newerSession = ChatSession(
                id = "sess_new",
                title = "أبو سمبل",
                updatedAt = 5_000L,
                isPinned = false
            )
            chatDao.insertSession(olderSession)
            chatDao.insertSession(newerSession)

            // Before pinning: newer comes first
            val unpinnedOrder = chatDao.getAllSessionsList()
            assertEquals(listOf("sess_new", "sess_old"), unpinnedOrder.map { it.id })

            // Pin the older session -> it must sort FIRST despite older updatedAt
            chatDao.setSessionPinned("sess_old", true)
            val pinnedOrder = chatDao.getAllSessionsList()
            assertEquals(listOf("sess_old", "sess_new"), pinnedOrder.map { it.id })
            assertTrue(pinnedOrder.first().isPinned)

            // Bookmark CRUD
            val bookmark = SavedBookmarkEntity(
                id = "bm_1",
                messageId = "msg_101",
                text = "معاهدة قادش عام 1259 ق.م هي أقدم معاهدة سلام مكتوبة.",
                responderPersona = "RAMSES",
                timestamp = 2_000L,
                category = "حكمة رمسيس"
            )
            bookmarkDao.insertBookmark(bookmark)
            val allBookmarks = bookmarkDao.getAllBookmarksList()
            assertEquals(1, allBookmarks.size)
            assertEquals("msg_101", allBookmarks.first().messageId)
            assertNotNull(bookmarkDao.getBookmarkByMessageId("msg_101"))

            bookmarkDao.deleteBookmarkByMessageId("msg_101")
            assertNull(bookmarkDao.getBookmarkByMessageId("msg_101"))
            assertTrue(bookmarkDao.getAllBookmarksList().isEmpty())
        } finally {
            db.close()
        }

        // 2. Test MIGRATION_3_4 on an explicit v3 schema SQLite file
        val migrationDbFile = File(context.cacheDir, "migration_3_4_test_${System.nanoTime()}.db")
        if (migrationDbFile.exists()) migrationDbFile.delete()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(migrationDbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS chat_sessions (" +
                                "id TEXT NOT NULL PRIMARY KEY, " +
                                "title TEXT NOT NULL, " +
                                "updatedAt INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "INSERT INTO chat_sessions (id, title, updatedAt) VALUES ('v3_sess', 'Old Chat', 1234)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val writable = helper.writableDatabase
            AppDatabase.MIGRATION_3_4.migrate(writable)

            writable.query("SELECT isPinned FROM chat_sessions WHERE id = 'v3_sess'").use { cursor ->
                assertTrue("Expected row in migrated chat_sessions", cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }

            writable.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='saved_bookmarks'"
            ).use { cursor ->
                assertTrue("Expected saved_bookmarks table created by MIGRATION_3_4", cursor.moveToFirst())
            }
        } finally {
            helper.close()
            migrationDbFile.delete()
        }
    }

    @Test
    fun `PharaonicQuizBank validates curated questions Royal Ranks and Gemini JSON parsing`() {
        assertEquals(10, PharaonicQuizBank.curatedQuestions.size)
        for (q in PharaonicQuizBank.curatedQuestions) {
            assertEquals(4, q.optionsAr.size)
            assertEquals(4, q.optionsEn.size)
            assertTrue(q.optionsAr.all { it.isNotBlank() })
            assertTrue(q.optionsEn.all { it.isNotBlank() })
            assertTrue(q.correctIndex in 0..3)
        }

        assertTrue(PharaonicQuizBank.royalRankTitle(5, 5, isArabic = true).contains("حارس أسرار"))
        assertTrue(PharaonicQuizBank.royalRankTitle(3, 5, isArabic = false).contains("Scribe"))
        assertTrue(PharaonicQuizBank.royalRankTitle(1, 5, isArabic = true).contains("مستكشف"))

        val fencedJson = """
            ```json
            [
              {
                "categoryAr": "العمارة الملكية",
                "categoryEn": "Royal Architecture",
                "questionAr": "ما هي مدينة رمسيس الثانية في الدلتا؟",
                "questionEn": "What was Rameses II's Delta capital?",
                "optionsAr": ["بر-رعمسيس", "طيبة", "منف", "أبيدوس"],
                "optionsEn": ["Pi-Ramesses", "Thebes", "Memphis", "Abydos"],
                "correctIndex": 0,
                "explanationAr": "كانت بر-رعمسيس العاصمة الشمالية المزدهرة.",
                "explanationEn": "Pi-Ramesses thrived in the eastern Nile Delta."
              }
            ]
            ```
        """.trimIndent()
        val parsed = PharaonicQuizBank.parseGeminiQuestionsJson(fencedJson)
        assertEquals(1, parsed.size)
        assertEquals("بر-رعمسيس", parsed.first().optionsAr[0])
        assertEquals(0, parsed.first().correctIndex)
    }

    @Test
    fun `ConversationExporter creates valid Dark and Light PNG quote cards and multi-page PDF`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val darkCard = ConversationExporter.createShareQuoteCardPngFile(
            context = context,
            quoteText = "الحكمةُ تُبنى بالعلم والعمل، كما شُيّدت معابد أبو سمبل والكرنك.",
            personaLabel = "الملك رمسيس الثاني",
            isArabic = true,
            isLightTheme = false
        )
        assertTrue("Dark quote card PNG must exist and be non-empty", darkCard.exists() && darkCard.length() > 500L)
        val darkHeader = darkCard.inputStream().use { stream ->
            ByteArray(4).also { stream.read(it) }
        }
        assertEquals(0x89.toByte(), darkHeader[0])
        assertEquals('P'.code.toByte(), darkHeader[1])
        assertEquals('N'.code.toByte(), darkHeader[2])
        assertEquals('G'.code.toByte(), darkHeader[3])

        val lightCard = ConversationExporter.createShareQuoteCardPngFile(
            context = context,
            quoteText = "True legacy is carved with precision and purpose.",
            personaLabel = "Google Gemini",
            isArabic = false,
            isLightTheme = true
        )
        assertTrue("Light quote card PNG must exist and be non-empty", lightCard.exists() && lightCard.length() > 500L)
        val lightHeader = lightCard.inputStream().use { stream ->
            ByteArray(4).also { stream.read(it) }
        }
        assertEquals(0x89.toByte(), lightHeader[0])
        assertEquals('P'.code.toByte(), lightHeader[1])

        val sampleMessages = listOf(
            ChatMessage(sender = MessageSender.USER, text = "حدثني عن معركة قادش"),
            ChatMessage(
                sender = MessageSender.RAMSES,
                text = "وقعت معركة قادش في العام الخامس من حكمي أمام الحيثيين وانتهت بأول معاهدة سلام مكتوبة في التاريخ.",
                responderPersona = "RAMSES"
            )
        )
        val pdfFile = ConversationExporter.createConversationPdfFile(
            context = context,
            sessionTitle = "حوار حول قادش",
            messages = sampleMessages,
            isArabic = true
        )
        assertTrue("Exported PDF must exist and be non-empty", pdfFile.exists() && pdfFile.length() > 200L)
        val pdfMagic = pdfFile.inputStream().use { stream ->
            ByteArray(4).also { stream.read(it) }
        }
        assertEquals("%PDF", String(pdfMagic, Charsets.US_ASCII))
    }

    @Test
    fun `RamsesWidgetProvider updates widget RemoteViews and handles wisdom refresh broadcast`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AppWidgetManager.getInstance(context)
        val shadowManager = org.robolectric.Shadows.shadowOf(manager)
        val widgetId = shadowManager.createWidget(RamsesWidgetProvider::class.java, R.layout.ramses_home_widget)

        RamsesWidgetProvider.updateAppWidget(
            context = context,
            appWidgetManager = manager,
            appWidgetId = widgetId,
            wisdomOffset = 1
        )
        val widgetView = shadowManager.getViewFor(widgetId)
        assertNotNull(widgetView)
        val titleView = widgetView.findViewById<android.widget.TextView>(R.id.widget_title)
        assertNotNull(titleView)
        assertTrue(titleView.text.isNotBlank())

        val provider = RamsesWidgetProvider()
        val refreshIntent = Intent(context, RamsesWidgetProvider::class.java).apply {
            action = RamsesWidgetProvider.ACTION_REFRESH_WISDOM
        }
        provider.onReceive(context, refreshIntent)
    }

    @Test
    fun `UI toggles Light-Dark Liquid Glass Quiz Bookmarks PDF Export and hides 3D Environment controls cleanly`() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. Reset defaults to ensure deterministic test run
        composeTestRule.runOnIdle {
            vm.setGlassThemeMode(GlassThemeMode.DARK_PHARAONIC)
            vm.setSceneEnvironmentTheme(SceneEnvironmentTheme.MIDNIGHT_OBSIDIAN)
        }
        composeTestRule.waitForIdle()

        // 2. Verify 3D overlay color pill is hidden per user request while ViewModel theme switching remains intact
        assertTrue(
            "Expected 3d_env_theme_pill to be hidden",
            composeTestRule.onAllNodesWithTag("3d_env_theme_pill").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.runOnIdle {
            vm.cycleSceneEnvironmentTheme()
        }
        assertEquals(SceneEnvironmentTheme.ABU_SIMBEL_SUN, vm.sceneEnvironmentTheme.value)
        composeTestRule.runOnIdle {
            vm.setSceneEnvironmentTheme(SceneEnvironmentTheme.LAPIS_TEMPLE)
        }
        assertEquals(SceneEnvironmentTheme.LAPIS_TEMPLE, vm.sceneEnvironmentTheme.value)

        // 3. Open SideMenuDrawer -> toggle Crystal Light Liquid Glass -> verify drawer_env_* is hidden
        composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(
            "Expected drawer_env_${SceneEnvironmentTheme.LAPIS_TEMPLE.storageKey} to be hidden",
            composeTestRule.onAllNodesWithTag("drawer_env_${SceneEnvironmentTheme.LAPIS_TEMPLE.storageKey}")
                .fetchSemanticsNodes()
                .isEmpty()
        )

        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_theme_mode_switch"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_theme_mode_switch").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(GlassThemeMode.CRYSTAL_LIGHT, vm.glassThemeMode.value)

        // Switch back to Dark Pharaonic so subsequent interactions render cleanly too
        composeTestRule.onNodeWithTag("drawer_theme_mode_switch").performClick()
        composeTestRule.waitForIdle()
        assertEquals(GlassThemeMode.DARK_PHARAONIC, vm.glassThemeMode.value)

        // 4. Verify PDF export drawer entry is displayed and open Pharaonic Quiz
        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_export_pdf_item"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_export_pdf_item").assertIsDisplayed()

        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_quiz_item"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_quiz_item").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Interact with Pharaonic Quiz (answer 1st question, scroll to Next & Close)
        composeTestRule.onNodeWithTag("pharaonic_quiz_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quiz_option_0").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quiz_next_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quiz_close_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(
            "Expected quiz dialog to close",
            composeTestRule.onAllNodesWithTag("pharaonic_quiz_dialog").fetchSemanticsNodes().isEmpty()
        )

        // 5. Open Royal Bookmarks from SideMenuDrawer and verify dialog displays & closes cleanly
        composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_bookmarks_item"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_bookmarks_item").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("royal_bookmarks_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bookmarks_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertFalse(
            composeTestRule.onAllNodesWithTag("royal_bookmarks_dialog").fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun `Header hides numeric model badge bottom image mode icon is removed and bubble rendering works cleanly`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. Verify numeric version labels (3.1 / 3.2 / 3.8) are NOT displayed in the header capsule
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(
            "Expected 3.1 badge to be absent from header",
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("3.1", substring = true)).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected 3.2 badge to be absent from header",
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("3.2", substring = true)).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected 3.8 badge to be absent from header",
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("3.8", substring = true)).fetchSemanticsNodes().isEmpty()
        )

        // 2. Verify bottom image_mode_button was removed from RamsesInputBar per user request
        assertTrue(
            "Expected image_mode_button to be absent from RamsesInputBar",
            composeTestRule.onAllNodesWithTag("image_mode_button").fetchSemanticsNodes().isEmpty()
        )

        // 3. Verify image reply prompt classification (reference & web photo requests)
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("وريني صورة حقيقية وموثقة لمعبد أبو سمبل"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("ممكن ترد عليا بصورة من المرجع عن قادش"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("Show me a verified photo of Abu Simbel Temple"))
        assertFalse(
            com.example.data.api.GeminiApiClient.isImageGenerationRequest(
                "حلل هذه الصورة بدقة",
                hasAttachedImage = true
            )
        )

        // 4. Insert an assistant message with a verified image PNG Base64 into Room and verify bubble renders image + share button
        val bmp = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.DKGRAY)
        val baos = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
        bmp.recycle()
        val sampleB64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)

        val savedFile = ConversationExporter.createImageFileFromBase64(context, sampleB64)
        assertNotNull("Expected ConversationExporter to write image PNG", savedFile)
        assertTrue(savedFile!!.exists() && savedFile.length() > 0L)

        composeTestRule.runOnIdle {
            vm.set3DViewMode(false)
        }
        composeTestRule.waitForIdle()

        val sid = vm.currentSessionId.value
        val msgEntity = com.example.data.model.ChatMessageEntity(
            sessionId = sid,
            sender = "RAMSES",
            text = "🖼️ صورة موثقة لمعبد أبو سمبل",
            imageBase64 = sampleB64,
            responderPersona = "RAMSES"
        )
        AppDatabase.getInstance(context).chatDao().insertMessage(msgEntity)

        val deadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
        while (
            composeTestRule.onAllNodesWithTag("chat_generated_image", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty() &&
            System.nanoTime() < deadlineNs
        ) {
            Thread.sleep(40)
            composeTestRule.waitForIdle()
        }

        composeTestRule.onNodeWithTag("chat_generated_image", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("bubble_share_image_button", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_generated_image", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("generated_image_fullscreen_dialog").assertIsDisplayed()
    }

    @Test
    fun `Standalone PdfTextExtractor PdfToCloudRagConverter and Calibrated Cache work offline cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.data.repository.FirestoreRagRepository(context)
        val converter = com.example.service.PdfToCloudRagConverter(context, repo)

        // Build a valid minimal digital %PDF-1.4 file with an actual BT..ET content stream
        val contentStream = "BT\n/F1 12 Tf\n72 720 Td\n(Rameses II signed the Kadesh Peace Treaty in Pi-Ramesses) Tj\nET\n"
        val pdfText = buildString {
            append("%PDF-1.4\n")
            append("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
            append("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
            append("3 0 obj\n<< /Type /Page /Parent 2 0 R /Contents 4 0 R >>\nendobj\n")
            append("4 0 obj\n<< /Length ${contentStream.length} >>\nstream\n")
            append(contentStream)
            append("endstream\nendobj\n")
            append("%%EOF\n")
        }
        val testPdfFile = File(context.cacheDir, "unit_test_ramses_${System.nanoTime()}.pdf")
        testPdfFile.writeBytes(pdfText.toByteArray(Charsets.ISO_8859_1))

        var createdBookId: String? = null
        try {
            // 1. Verify raw PdfTextExtractor
            val extracted = com.example.service.PdfTextExtractor.extractTextFromPdfFile(testPdfFile)
            assertEquals(1, extracted.pages.size)
            assertTrue(extracted.pages.first().text.contains("Kadesh Peace Treaty"))

            // 2. Verify full standalone PDF -> Small Folder -> Cited RAG Chunk conversion (no AI Studio needed)
            val bundle = converter.convertPdfFileToBundle(
                pdfFile = testPdfFile,
                bookTitle = "Pi Ramesses Archive",
                enableAiEnrichment = false
            )
            createdBookId = bundle.book.bookId
            assertTrue(bundle.folders.isNotEmpty())
            assertTrue(bundle.chunks.isNotEmpty())
            assertTrue(bundle.chunks.first().content.contains("Kadesh Peace Treaty"))

            // Verify reference PDF was persisted for verified page image replies
            val storedRefPdf = com.example.service.PdfToCloudRagConverter.resolveStoredPdfFile(context, bundle.book.bookId)
            assertNotNull("Expected stored reference PDF to exist in filesDir/rag_pdfs", storedRefPdf)

            // 3. Persist into calibrated cache and ensure bundled (17+) + converted book appear & retrieve chunks!
            repo.upsertCalibratedBundle(bundle)
            val allAfter = repo.loadAllLocalAndCalibratedBundles()
            assertTrue("Expected bundled + user PDF library >= 18 books", allAfter.size >= 18)
            assertTrue(allAfter.any { it.book.bookId == bundle.book.bookId })

            val passages = repo.retrieveRelevantPassages("Kadesh Peace Treaty Pi-Ramesses")
            assertTrue(
                "Expected RAG retrieval to surface converted PDF chunk",
                passages.any { it.chunk.bookId == bundle.book.bookId }
            )
        } finally {
            testPdfFile.delete()
            if (createdBookId != null) {
                repo.removeCalibratedBundle(createdBookId)
                com.example.service.PdfToCloudRagConverter.resolveStoredPdfFile(context, createdBookId)?.delete()
            }
        }
    }

    @Test
    fun `VerifiedImageFetcher parses Wikipedia Commons candidates rejects SVGs and downloads verified web images`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Query cleaning & URL filtering (must allow Wikimedia Commons image URLs while rejecting SVGs/logos)
        assertEquals(
            "معبد أبو سمبل",
            com.example.service.VerifiedImageFetcher.cleanImageSearchQuery("🖼️ وريني صورة حقيقية لمعبد أبو سمبل")
        )
        assertFalse(
            com.example.service.VerifiedImageFetcher.isAcceptableMediaUrl(
                "https://upload.wikimedia.org/commons-logo.svg",
                "image/svg+xml"
            )
        )
        assertTrue(
            com.example.service.VerifiedImageFetcher.isAcceptableMediaUrl(
                "https://upload.wikimedia.org/wikipedia/commons/Abu_Simbel_Temple.jpg",
                "image/jpeg"
            )
        )
        assertEquals(23, com.example.service.VerifiedImageFetcher.parseStartPageNumber("ص ٢٣ - ٢٥"))

        // 2. Wikipedia & Commons JSON parsing
        val wikiJson = """
            {
              "query": {
                "pages": {
                  "123": {
                    "title": "معبد أبو سمبل",
                    "fullurl": "https://ar.wikipedia.org/wiki/Abu_Simbel",
                    "extract": "معبد صخري عظيم شيده الملك رمسيس الثاني في النوبة.",
                    "thumbnail": { "source": "https://upload.wikimedia.org/wikipedia/commons/abu_simbel_verified.png", "width": 800, "height": 500 },
                    "index": 1
                  },
                  "456": {
                    "title": "Commons Icon",
                    "thumbnail": { "source": "https://upload.wikimedia.org/wikipedia/commons/commons-logo.svg", "width": 400, "height": 400 },
                    "index": 2
                  }
                }
              }
            }
        """.trimIndent()
        val wikiCandidates = com.example.service.VerifiedImageFetcher.parseWikipediaImageCandidates(wikiJson, "معبد أبو سمبل", "ar")
        assertEquals(1, wikiCandidates.size)
        assertEquals("معبد أبو سمبل", wikiCandidates.first().title)

        // 3. Hermetic end-to-end VerifiedImageFetcher web verification with real 260x200 PNG bytes & RAG passage linkage
        val realBmp = android.graphics.Bitmap.createBitmap(260, 200, android.graphics.Bitmap.Config.ARGB_8888)
        realBmp.eraseColor(android.graphics.Color.rgb(212, 175, 55))
        val pngBytes = java.io.ByteArrayOutputStream().also { out ->
            realBmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }.toByteArray()
        realBmp.recycle()

        val mockClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                when {
                    url.contains("w/api.php") && url.contains("wikipedia.org") -> {
                        okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(
                                wikiJson.toResponseBody("application/json".toMediaTypeOrNull())
                            )
                            .build()
                    }
                    url.contains("abu_simbel_verified.png") -> {
                        okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("Content-Type", "image/png")
                            .body(
                                pngBytes.toResponseBody("image/png".toMediaTypeOrNull())
                            )
                            .build()
                    }
                    else -> {
                        okhttp3.Response.Builder()
                            .request(chain.request())
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body(ByteArray(0).toResponseBody(null))
                            .build()
                    }
                }
            }
            .build()

        val fetcher = com.example.service.VerifiedImageFetcher(context, mockClient)
        val ragMatch = com.example.data.model.RetrievedRagPassage(
            chunk = com.example.data.model.CloudRagChunk(
                chunkId = "book_01_f01_c001",
                bookId = "book_01",
                bookTitle = "معابد رمسيس الثاني",
                folderId = "book_01_f01",
                folderTitle = "معبد أبو سمبل",
                pageRange = "ص 14 - 16",
                title = "الواجهة الصخرية",
                content = "شيد الملك رمسيس الثاني معبد أبو سمبل في قلب صخور النوبة."
            ),
            score = 10.5
        )
        val reply = fetcher.fetchVerifiedImageReply(
            prompt = "وريني صورة حقيقية وموثقة لمعبد أبو سمبل",
            matchedPassages = listOf(ragMatch),
            ragDocuments = emptyList(),
            appLanguage = com.example.data.model.AppLanguage.ARABIC
        )
        assertTrue("Expected verified Wikipedia image reply to succeed", reply.isSuccess)
        assertNotNull("Expected decoded verified image bitmap", reply.bitmap)
        assertTrue(reply.bitmap!!.width >= 200 && reply.bitmap!!.height >= 160)
        assertTrue(reply.captionText.contains("معبد أبو سمبل"))
        assertTrue(reply.groundingSources.any { it.uri == "https://ar.wikipedia.org/wiki/Abu_Simbel" })
        assertTrue(reply.groundingSources.any { it.uri.startsWith("firestore://rag_books/") })
    }

    @Test
    fun `Speaker toggle stops active speech center avatar speaker button is hidden and bubble speak button works`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. ViewModel toggleSpeakMessage tracks active utterance and stops immediately on second call
        composeTestRule.runOnIdle {
            vm.stopSpeaking()
            assertNull(vm.speakingMessageId.value)
            vm.toggleSpeakMessage("msg_speak_toggle", "أهلاً بكم في رحاب الملك رمسيس")
            assertEquals("msg_speak_toggle", vm.speakingMessageId.value)
            // Pressing speaker button a second time stops speech immediately
            vm.toggleSpeakMessage("msg_speak_toggle", "أهلاً بكم في رحاب الملك رمسيس")
            assertNull(vm.speakingMessageId.value)
            assertFalse(vm.isSpeaking.value)
        }

        // 2. Main 3D Avatar viewport hides center-screen avatar_speaker_button per user request
        composeTestRule.runOnIdle {
            vm.set3DViewMode(true)
        }
        composeTestRule.waitForIdle()
        assertTrue(
            "Expected center-screen avatar_speaker_button to be hidden",
            composeTestRule.onAllNodesWithTag("avatar_speaker_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        val initialAutoSpeak = vm.isAutoSpeakEnabled.value
        composeTestRule.runOnIdle { vm.toggleAutoSpeak() }
        composeTestRule.waitForIdle()
        assertEquals(!initialAutoSpeak, vm.isAutoSpeakEnabled.value)
        composeTestRule.runOnIdle { vm.toggleAutoSpeak() }
        composeTestRule.waitForIdle()

        // 3. Message bubble exposes bubble_speak_button cleanly in an isolated session
        val activeSid = vm.currentSessionId.value
        AppDatabase.getInstance(context).chatDao().deleteMessagesForSession(activeSid)
        val cleanDeadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10)
        while (vm.messages.value.isNotEmpty() && System.nanoTime() < cleanDeadlineNs) {
            Thread.sleep(25)
            composeTestRule.waitForIdle()
        }

        val msgEntity = com.example.data.model.ChatMessageEntity(
            id = "bubble_toggle_id",
            sessionId = activeSid,
            sender = "RAMSES",
            text = "مرحباً بك في المعبد الكبير.",
            responderPersona = "RAMSES"
        )
        AppDatabase.getInstance(context).chatDao().insertMessage(msgEntity)
        val deadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
        while (
            composeTestRule.onAllNodesWithTag("bubble_speak_button", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty() &&
            System.nanoTime() < deadlineNs
        ) {
            Thread.sleep(40)
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithTag("bubble_speak_button", useUnmergedTree = true).assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `Tutankhamun colloquial Arabic photo requests are detected cleaned and fetched reliably`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Colloquial Egyptian Arabic prompt detection & cleaning
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("عايزك تجيب لي صورة للملك توت عنخ آمون"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("يجيب لي صورة للملك توت عنخ آمون"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("هات لي صورة الملك توت عنخ آمون من النت"))
        assertEquals(
            "الملك توت عنخ آمون",
            com.example.service.VerifiedImageFetcher.cleanImageSearchQuery("يجيب لي صورة للملك توت عنخ آمون")
        )

        // 2. Wikimedia Commons parser accepts .tif originals when thumburl is .jpg
        val commonsJson = """
            {
              "query": {
                "pages": {
                  "777": {
                    "title": "File:Tutankhamun_golden_mask.tif",
                    "fullurl": "https://commons.wikimedia.org/wiki/File:Tutankhamun_golden_mask.tif",
                    "imageinfo": [
                      {
                        "mime": "image/tiff",
                        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/Tutankhamun_golden_mask.tif",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/Tutankhamun_golden_mask.tif/800px-Tutankhamun_golden_mask.tif.jpg",
                        "thumbwidth": 800,
                        "thumbheight": 600,
                        "extmetadata": {
                          "ObjectName": { "value": "Golden Mask of Tutankhamun" },
                          "ImageDescription": { "value": "Tutankhamun funerary mask in Cairo" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val commonsCandidates = com.example.service.VerifiedImageFetcher.parseCommonsImageCandidates(
            commonsJson,
            "Mask of Tutankhamun"
        )
        assertEquals(1, commonsCandidates.size)
        assertTrue(commonsCandidates.first().imageUrl.endsWith(".jpg"))

        // 3. End-to-end Tutankhamun fetch via mock HTTP
        val realBmp = android.graphics.Bitmap.createBitmap(240, 200, android.graphics.Bitmap.Config.ARGB_8888)
        realBmp.eraseColor(android.graphics.Color.rgb(218, 165, 32))
        val jpgBytes = java.io.ByteArrayOutputStream().also { out ->
            realBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
        }.toByteArray()
        realBmp.recycle()

        val tutWikiJson = """
            {
              "query": {
                "pages": {
                  "999": {
                    "title": "توت عنخ آمون",
                    "fullurl": "https://ar.wikipedia.org/wiki/%D8%AA%D9%88%D8%AA_%D8%B9%D9%86%D8%AE_%D8%A2%D9%85%D9%88%D9%86",
                    "extract": "أحد فراعنة الأسرة المصرية الثامنة عشرة واشتهر بقناعه الذهبي.",
                    "thumbnail": { "source": "https://upload.wikimedia.org/wikipedia/commons/tut_verified.jpg", "width": 800, "height": 640 },
                    "index": 1
                  }
                }
              }
            }
        """.trimIndent()

        val mockClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                when {
                    url.contains("wikipedia.org/w/api.php") -> okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(tutWikiJson.toResponseBody("application/json".toMediaTypeOrNull()))
                        .build()
                    url.contains("tut_verified.jpg") -> okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "image/jpeg")
                        .body(jpgBytes.toResponseBody("image/jpeg".toMediaTypeOrNull()))
                        .build()
                    else -> okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body(ByteArray(0).toResponseBody(null))
                        .build()
                }
            }
            .build()

        val fetcher = com.example.service.VerifiedImageFetcher(context, mockClient)
        val reply = fetcher.fetchVerifiedImageReply(
            prompt = "يجيب لي صورة للملك توت عنخ آمون",
            matchedPassages = emptyList(),
            ragDocuments = emptyList(),
            appLanguage = com.example.data.model.AppLanguage.ARABIC
        )
        assertTrue("Expected Tutankhamun photo fetch to succeed", reply.isSuccess)
        assertNotNull(reply.bitmap)
        assertTrue(reply.captionText.contains("توت عنخ آمون"))
    }

    @Test
    fun `Plus menu opens Deep Research mode displays active pill and renders up to 10 sources`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. Tap (+) button -> Plus action sheet displays Deep Research, Attach Image, and Upload PDF
        composeTestRule.onNodeWithTag("attach_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plus_action_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("plus_deep_research_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("plus_attach_image_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("plus_upload_pdf_rag_option").assertIsDisplayed()

        // 2. Activate Deep Research -> pill appears above input bar, clear disables it
        composeTestRule.onNodeWithTag("plus_deep_research_option").performClick()
        composeTestRule.waitForIdle()
        assertTrue(vm.isDeepResearchMode.value)
        composeTestRule.onNodeWithTag("deep_research_active_pill").assertIsDisplayed()

        composeTestRule.onNodeWithTag("clear_deep_research_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertFalse(vm.isDeepResearchMode.value)

        // 3. Deep Research system instruction & offline/RAG synthesis behavior
        val sysPrompt = com.example.data.api.GeminiApiClient.buildEffectiveSystemInstruction(
            gemPersona = "RAMSES",
            appLanguage = com.example.data.model.AppLanguage.ARABIC,
            isVoiceCall = false,
            ragContext = emptyList(),
            prompt = "توت عنخ آمون",
            isDeepResearch = true
        )
        assertTrue(sysPrompt.contains("Deep Research") || sysPrompt.contains("البحث العميق"))

        val deepDocs = (1..6).map { idx ->
            com.example.data.model.RagDocument(
                id = "cloud_chunk_book_usr_tut_f001_c00$idx",
                title = "مرجع توت عنخ آمون $idx • ص $idx",
                content = "وصف تفصيلي للملك توت عنخ آمون وقناعه الذهبي ومقبرته بوادي الملوك رقم $idx.",
                category = "تاريخ",
                isEnabled = true,
                gcsUri = "firestore://rag_books/book_usr_tut/folders/book_usr_tut_f001/chunks/c00$idx"
            )
        }
        val synthesis = com.example.data.api.GeminiApiClient().generateOfflineKnowledgeResponse(
            prompt = "بحث شامل عن توت عنخ آمون",
            ragContext = deepDocs,
            appLanguage = com.example.data.model.AppLanguage.ARABIC,
            isVoiceCall = false,
            gemPersona = "RAMSES",
            isDeepResearch = true,
            onChunk = {}
        )
        assertTrue(synthesis.groundingSources.size >= 6)

        // 4. Verify ChatMessageBubble renders >4 (6) Deep Research sources
        composeTestRule.runOnIdle { vm.set3DViewMode(false) }
        composeTestRule.waitForIdle()
        val activeSid = vm.currentSessionId.value
        AppDatabase.getInstance(context).chatDao().deleteMessagesForSession(activeSid)
        val cleanDeadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10)
        while (vm.messages.value.isNotEmpty() && System.nanoTime() < cleanDeadlineNs) {
            Thread.sleep(25)
            composeTestRule.waitForIdle()
        }
        val msgEntity = com.example.data.model.ChatMessageEntity(
            id = "deep_research_bubble_msg",
            sessionId = activeSid,
            sender = "RAMSES",
            text = synthesis.text,
            groundingSourcesJson = com.example.data.model.GroundingSource.toJsonString(synthesis.groundingSources),
            responderPersona = "RAMSES"
        )
        AppDatabase.getInstance(context).chatDao().insertMessage(msgEntity)
        val deadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
        while (
            composeTestRule.onAllNodesWithTag("message_sources_list", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty() &&
            System.nanoTime() < deadlineNs
        ) {
            Thread.sleep(40)
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithTag("message_sources_list", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(
            6,
            composeTestRule.onAllNodesWithTag("citation_page_badge", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .size
        )
    }

    @Test
    fun `PdfTextExtractor skips huge image streams without OOM and prioritizes user converted RAG books`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.data.repository.FirestoreRagRepository(context)
        val converter = com.example.service.PdfToCloudRagConverter(context, repo)

        // Build a PDF containing a huge /Subtype /Image stream before a valid BT..ET text stream
        val largeDummyImageBytes = ByteArray(2_600_000) { 'X'.code.toByte() }
        val textStream = "BT\n/F1 12 Tf\n72 720 Td\n(User Book Evidence: Valley of the Kings Tomb KV62) Tj\nET\n"
        val pdfFile = File(context.cacheDir, "large_image_skip_test_${System.nanoTime()}.pdf")
        java.io.ByteArrayOutputStream().use { baos ->
            fun writeAscii(s: String) = baos.write(s.toByteArray(Charsets.ISO_8859_1))
            writeAscii("%PDF-1.4\n")
            writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
            writeAscii("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
            writeAscii("3 0 obj\n<< /Type /Page /Parent 2 0 R /Contents 5 0 R >>\nendobj\n")
            writeAscii("4 0 obj\n<< /Type /XObject /Subtype /Image /Length ${largeDummyImageBytes.size} >>\nstream\n")
            baos.write(largeDummyImageBytes)
            writeAscii("\nendstream\nendobj\n")
            writeAscii("5 0 obj\n<< /Length ${textStream.length} >>\nstream\n")
            writeAscii(textStream)
            writeAscii("endstream\nendobj\n%%EOF\n")
            pdfFile.writeBytes(baos.toByteArray())
        }

        var userBookId: String? = null
        try {
            val extracted = com.example.service.PdfTextExtractor.extractTextFromPdfFile(pdfFile)
            assertTrue(
                "Expected text extraction after skipping large /Subtype /Image stream",
                extracted.pages.any { it.text.contains("Valley of the Kings Tomb KV62") }
            )

            val bundle = converter.convertPdfFileToBundle(
                pdfFile = pdfFile,
                bookTitle = "KV62 User Field Notes",
                enableAiEnrichment = false
            )
            userBookId = bundle.book.bookId
            assertTrue(bundle.book.bookId.startsWith("book_usr_"))
            assertTrue(bundle.folders.first().folderId.endsWith("_f001"))

            repo.upsertCalibratedBundle(bundle)
            val prioritized = repo.retrieveRelevantPassages(
                query = "Valley of the Kings Tomb KV62",
                prioritizeUserBooks = true
            )
            assertTrue(
                "Expected user-uploaded book chunk to surface at top when prioritizeUserBooks=true",
                prioritized.firstOrNull()?.chunk?.bookId == userBookId
            )
        } finally {
            pdfFile.delete()
            if (userBookId != null) {
                repo.removeCalibratedBundle(userBookId)
                com.example.service.PdfToCloudRagConverter.resolveStoredPdfFile(context, userBookId)?.delete()
            }
        }
    }

    @Test
    fun `Interactive split sheet handle drags 3D statue larger or smaller auto-shrinks on messages and Control Center bento tiles toggle cleanly`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. Ensure 3D Split View is active and session is empty
        composeTestRule.runOnIdle {
            vm.set3DViewMode(true)
            vm.startNewSession()
        }
        val clearDeadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(12)
        while (vm.messages.value.isNotEmpty() && System.nanoTime() < clearDeadlineNs) {
            Thread.sleep(20)
            composeTestRule.waitForIdle()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").assertIsDisplayed()
        composeTestRule.onNodeWithTag("split_sheet_drag_handle").assertIsDisplayed()

        val initialHeight = composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").getBoundsInRoot().let {
            it.bottom.value - it.top.value
        }

        // 2. Drag the split handle DOWN -> chat sheet moves down and 3D statue grows larger
        composeTestRule.onNodeWithTag("split_sheet_drag_handle").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 180f, durationMillis = 150)
        }
        composeTestRule.waitForIdle()

        val expandedStatueHeight = composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").getBoundsInRoot().let {
            it.bottom.value - it.top.value
        }
        assertTrue(
            "Expected dragging handle down to enlarge 3D avatar viewport (before=$initialHeight, after=$expandedStatueHeight)",
            expandedStatueHeight > initialHeight + 10f
        )

        // 3. Drag the split handle UP -> chat sheet moves up and 3D statue shrinks smaller
        composeTestRule.onNodeWithTag("split_sheet_drag_handle").performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 260f, durationMillis = 150)
        }
        composeTestRule.waitForIdle()

        val compactedStatueHeight = composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").getBoundsInRoot().let {
            it.bottom.value - it.top.value
        }
        assertTrue(
            "Expected dragging handle up to shrink 3D avatar viewport (afterDown=$expandedStatueHeight, afterUp=$compactedStatueHeight)",
            compactedStatueHeight < expandedStatueHeight - 20f
        )

        // 4. Adding a conversation message automatically shrinks/lifts the character to top for reading comfort
        val activeSid = vm.currentSessionId.value
        AppDatabase.getInstance(context).chatDao().insertMessage(
            com.example.data.model.ChatMessageEntity(
                sessionId = activeSid,
                sender = "RAMSES",
                text = "أهلاً بك في معبد الكرنك وأبو سمبل، هنا حديث مطوّل يوضح اتساع مساحة المحادثة تلقائياً.",
                responderPersona = "RAMSES"
            )
        )
        val deadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(12)
        while (vm.messages.value.isEmpty() && System.nanoTime() < deadlineNs) {
            Thread.sleep(30)
            composeTestRule.waitForIdle()
        }
        composeTestRule.waitForIdle()

        val autoChatStatueHeight = composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").getBoundsInRoot().let {
            it.bottom.value - it.top.value
        }
        assertTrue(
            "Expected active conversation to auto-compact 3D viewport below initial empty split (initial=$initialHeight, autoChat=$autoChatStatueHeight)",
            autoChatStatueHeight < initialHeight - 20f
        )

        // 5. Verify redesigned Control Center bento tiles & quick switches work cleanly
        composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_search_grounding_tile"))
        composeTestRule.waitForIdle()
        val beforeSearch = vm.isSearchGroundingEnabled.value
        composeTestRule.onNodeWithTag("drawer_search_grounding_tile").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(!beforeSearch, vm.isSearchGroundingEnabled.value)
        composeTestRule.onNodeWithTag("drawer_search_grounding_tile").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_close_button"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // 6. Verify swiping the 3D Ramses model horizontally & interacting with chat controls with haptics works smoothly
        composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ramses_3d_avatar_viewport").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("attach_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plus_action_menu").assertIsDisplayed()
    }

    @Test
    fun `ChatHistoryRepository persists multi-turn sessions searches message text expands preview and dialogs use frosted glass`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Test ChatHistoryRepository directly with an isolated in-memory Room DB
        val memDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = com.example.data.repository.ChatHistoryRepository(memDb.chatDao())
            val s1 = ChatSession(id = "repo_s1", title = "تاريخ أبو سمبل", createdAt = 100L, updatedAt = 500L)
            val s2 = ChatSession(id = "repo_s2", title = "معاهدة السلام", createdAt = 200L, updatedAt = 400L)
            repo.insertSession(s1)
            repo.insertSession(s2)

            repo.insertMessage(
                com.example.data.model.ChatMessageEntity(
                    id = "m1",
                    sessionId = "repo_s1",
                    sender = "USER",
                    text = "حدثني عن تعامد الشمس في أبو سمبل",
                    timestamp = 1000L
                )
            )
            repo.insertMessage(
                com.example.data.model.ChatMessageEntity(
                    id = "m2",
                    sessionId = "repo_s1",
                    sender = "RAMSES",
                    text = "تتعامد الشمس مرتين سنوياً على وجهي داخل قدس الأقداس في معبد النوبة.",
                    timestamp = 2000L
                )
            )
            repo.insertMessage(
                com.example.data.model.ChatMessageEntity(
                    id = "m3",
                    sessionId = "repo_s2",
                    sender = "USER",
                    text = "ما هي بنود معاهدة قادش مع الحيثيين؟",
                    timestamp = 1500L
                )
            )

            // Chronological order verified
            val loadedS1 = repo.getMessagesForSessionOnce("repo_s1")
            assertEquals(listOf("m1", "m2"), loadedS1.map { it.id })

            // Session summaries count & last preview
            val summaries = repo.sessionSummaries.first()
            assertEquals(2, summaries["repo_s1"]?.messageCount)
            assertTrue(summaries["repo_s1"]?.lastMessageText?.contains("قدس الأقداس") == true)
            assertEquals(1, summaries["repo_s2"]?.messageCount)

            // Full-text Room search matches message body even if word is not in session title
            val hits = repo.searchMessagesByQuery("الحيثيين").first()
            assertTrue("Expected search query to match repo_s2 message body", hits.containsKey("repo_s2"))
            assertFalse(hits.containsKey("repo_s1"))
        } finally {
            memDb.close()
        }

        // 2. Test UI flow: insert multi-turn Room messages -> search inside ChatHistoryDialog -> expand preview -> open session -> verify Frosted Auth & API Key dialogs
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]
        val appDao = AppDatabase.getInstance(context).chatDao()
        val archiveSid = "ui_archive_session_99"
        appDao.insertSession(
            ChatSession(
                id = archiveSid,
                title = "أسرار الكرنك القديمة",
                createdAt = System.currentTimeMillis() - 10_000L,
                updatedAt = System.currentTimeMillis()
            )
        )
        appDao.insertMessage(
            com.example.data.model.ChatMessageEntity(
                id = "archive_msg_1",
                sessionId = archiveSid,
                sender = "USER",
                text = "كيف بُني بهو الأعمدة في الكرنك؟",
                timestamp = System.currentTimeMillis() - 5_000L
            )
        )
        appDao.insertMessage(
            com.example.data.model.ChatMessageEntity(
                id = "archive_msg_2",
                sessionId = archiveSid,
                sender = "RAMSES",
                text = "يضم بهو الأعمدة الكبرى ١٣٤ عموداً من الحجر الرملي بتيجان زهرة البردي.",
                timestamp = System.currentTimeMillis() - 4_000L,
                responderPersona = "RAMSES"
            )
        )

        // Ensure another active session is open so switching from archive works cleanly
        composeTestRule.runOnIdle {
            vm.startNewSession()
        }
        composeTestRule.waitForIdle()

        // Open ChatHistoryDialog from SideMenuDrawer top bar button
        composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_open_history_top_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_history_dialog").assertIsDisplayed()

        // Search by word inside message body (not in title!) to confirm full-text Room search filters to archiveSid
        composeTestRule.onNodeWithTag("chat_history_search_input").assertIsDisplayed().performTextInput("١٣٤ عموداً")
        composeTestRule.waitForIdle()

        // Wait for Room summary badge & preview toggle to appear
        val previewDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
        while (
            composeTestRule.onAllNodesWithTag("history_preview_toggle_$archiveSid", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty() &&
            System.nanoTime() < previewDeadline
        ) {
            Thread.sleep(40)
            composeTestRule.waitForIdle()
        }

        // Expand preview transcript inside ChatHistoryDialog
        composeTestRule.onNodeWithTag("history_preview_toggle_$archiveSid", useUnmergedTree = true).performClick()
        val transcriptDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(12)
        while (
            composeTestRule.onAllNodesWithTag("history_preview_transcript_$archiveSid", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty() &&
            System.nanoTime() < transcriptDeadline
        ) {
            Thread.sleep(30)
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithTag("history_preview_transcript_$archiveSid", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Open archived session into main scrollable view & verify top history header + messages render
        composeTestRule.onNodeWithTag("history_open_session_button_$archiveSid", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        val loadDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
        while (
            vm.currentSessionId.value != archiveSid ||
            vm.messages.value.size < 2
        ) {
            if (System.nanoTime() >= loadDeadline) break
            Thread.sleep(40)
            composeTestRule.waitForIdle()
        }
        composeTestRule.waitForIdle()
        assertEquals(archiveSid, vm.currentSessionId.value)
        assertTrue(vm.messages.value.size >= 2)
        // Switch to full chat view and verify scrolling up reveals conversation_history_top_header
        composeTestRule.runOnIdle { vm.set3DViewMode(false) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("full_chat_lazy_column")
            .performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("conversation_history_top_header", useUnmergedTree = true)
            .assertIsDisplayed()

        // 3. Verify Frosted Auth Dialog shows Personal Google AI Studio Key setup & optional Google Sign-In
        composeTestRule.onNodeWithTag("profile_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("auth_sign_in_dialog_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("personal_api_key_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_ai_studio_apikey_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("clipboard_auto_paste_key_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_signin_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `Book-First heavy Deep Research AppDevStudioDialog Ask Ramses rename and Frosted Model Selector work cleanly`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. Verify AppSelfDevConfig JSON round-trip & clamping bounds
        val rawCfg = com.example.data.model.AppSelfDevConfig(
            customSystemPromptAppend = "اختم بجدول موثق",
            deepResearchBookWeightPercent = 99,
            deepResearchMaxChunks = 40,
            responseTemperature = 1.5f,
            geminiBlueIntensity = 0.92f,
            githubOwnerRepo = "ahmed/ramses-ai",
            githubBranch = "main",
            githubWorkflowFile = "android.yml",
            appliedUpdatesCount = 2
        )
        val restoredCfg = com.example.data.model.AppSelfDevConfig.fromJsonString(rawCfg.toJsonString())
        assertEquals(95, restoredCfg.deepResearchBookWeightPercent)
        assertEquals(32, restoredCfg.deepResearchMaxChunks)
        assertEquals(1.0f, restoredCfg.responseTemperature, 0.01f)
        assertEquals("ahmed/ramses-ai", restoredCfg.githubOwnerRepo)
        assertEquals(2, restoredCfg.appliedUpdatesCount)

        // 2. Verify Book-First Deep Research system instruction & multi-book synthesis
        val deepSysPrompt = com.example.data.api.GeminiApiClient.buildEffectiveSystemInstruction(
            gemPersona = "RAMSES",
            appLanguage = com.example.data.model.AppLanguage.ARABIC,
            isVoiceCall = false,
            ragContext = emptyList(),
            prompt = "تحليل معركة قادش",
            isDeepResearch = true,
            deepResearchBookWeightPercent = 88,
            customDevDirective = "ارفق جدولاً زمنياً"
        )
        assertTrue(deepSysPrompt.contains("88%"))
        assertTrue(deepSysPrompt.contains("ارفق جدولاً زمنياً"))

        val multiBookRepo = com.example.data.repository.FirestoreRagRepository(context)
        val balancedPassages = multiBookRepo.retrieveDeepResearchBookPassages(
            query = "معبد أبو سمبل ومعاهدة قادش رمسيس الثاني",
            maxPassages = 16,
            perBookCap = 4
        )
        assertTrue("Expected multi-book passages from bundled archive", balancedPassages.isNotEmpty())

        val bookDocs = (1..8).map { idx ->
            val bookNum = if (idx <= 4) 1 else 2
            com.example.data.model.RagDocument(
                id = "cloud_chunk_book_0${bookNum}_f001_c00$idx",
                title = "كتاب التاريخ الملكي $bookNum • ص $idx",
                content = "نص أكاديمي موثق عن رمسيس الثاني ومعاهدة قادش وأبو سمبل رقم $idx.",
                category = "تاريخ",
                isEnabled = true,
                gcsUri = "firestore://rag_books/book_0$bookNum/folders/f001/chunks/c00$idx"
            )
        }
        val synthesis = com.example.data.api.GeminiApiClient().generateOfflineKnowledgeResponse(
            prompt = "دراسة معمقة عن رمسيس الثاني",
            ragContext = bookDocs,
            appLanguage = com.example.data.model.AppLanguage.ARABIC,
            isVoiceCall = false,
            gemPersona = "RAMSES",
            isDeepResearch = true,
            onChunk = {}
        )
        assertTrue("Expected Markdown table in offline Deep Research report", synthesis.text.contains("|"))
        assertTrue(synthesis.groundingSources.size >= 8)

        // 3. Verify ViewModel self-dev JSON/Kotlin patch parser
        val sampleAiReply = """
            تم تحليل المشاكل 1 و 2 بنجاح.
            ```json
            {
              "customSystemPromptAppend": "الرد مع أدلة موثقة",
              "deepResearchBookWeightPercent": 90,
              "deepResearchMaxChunks": 28,
              "geminiBlueIntensity": 0.95
            }
            ```
            ```kotlin
            // Patch sample
            val weight = 90
            ```
        """.trimIndent()
        val parsedPatch = vm.parseSelfDevAnalysisResponse(sampleAiReply, com.example.data.model.AppSelfDevConfig())
        assertEquals(90, parsedPatch.suggestedConfig?.deepResearchBookWeightPercent)
        assertEquals(28, parsedPatch.suggestedConfig?.deepResearchMaxChunks)
        assertTrue(parsedPatch.kotlinCodePatch.contains("val weight = 90"))

        // 4. Verify renamed "اسأل رمسيس" in drawer, Gemini Blue switch, Frosted Model Selector, and Dev Studio Dialog UI
        composeTestRule.onNodeWithTag("header_model_selector_capsule").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("model_selector_dialog_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("model_option_38_flash").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("gemini-3.8-flash", vm.selectedModel.value)

        // Reset back to default model
        composeTestRule.runOnIdle { vm.selectModel("gemini-3.1-flash-lite") }

        composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Confirm old "رمسيس 3D" / "Ramses 3D" label is absent & "اسأل رمسيس" is present
        assertTrue(
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("رمسيس 3D", substring = true))
                .fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_gem_gemini"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_gem_gemini").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertFalse("Expected Gemini mode to switch out of 3D Ramses view", vm.is3DViewMode.value)

        // Open Dev Studio Dialog via drawer
        composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("side_menu_drawer_scroll")
            .performScrollToNode(hasTestTag("drawer_dev_studio_item"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_dev_studio_item").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dev_studio_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dev_studio_issues_input").performScrollTo().performTextInput("1. حسّن البحث من الكتب")
        composeTestRule.onNodeWithTag("dev_studio_analyze_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dev_studio_save_tunables_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Switch to GitHub CI Build tab and verify encrypted fields
        composeTestRule.onNodeWithTag("dev_studio_tab_github").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dev_studio_github_repo_input").performScrollTo().performTextInput("owner/ramses-app")
        composeTestRule.onNodeWithTag("dev_studio_save_github_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("owner/ramses-app", vm.appSelfDevConfig.value.githubOwnerRepo)

        composeTestRule.onNodeWithTag("dev_studio_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("dev_studio_dialog").fetchSemanticsNodes().isEmpty())
        composeTestRule.runOnIdle { vm.selectGem("RAMSES") }
    }

    @Test
    fun `Room resumes most recent non-empty conversation on relaunch and preserves full history on switch`() = runBlocking<Unit> {
        composeTestRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as android.app.Application
        val dao = AppDatabase.getInstance(context).chatDao()
        val repo = com.example.data.repository.ChatHistoryRepository(dao)

        val pastSid = "resume_past_session_01"
        val emptySid = "resume_empty_session_02"
        val baseTime = System.currentTimeMillis() - 60_000L

        repo.insertSession(
            ChatSession(
                id = pastSid,
                title = "حوار معبد الكرنك",
                createdAt = baseTime,
                updatedAt = baseTime + 2_000L,
                isPinned = false
            )
        )
        repo.insertMessage(
            com.example.data.model.ChatMessageEntity(
                id = "resume_msg_1",
                sessionId = pastSid,
                sender = "USER",
                text = "حدثني عن مسلات معبد الكرنك",
                timestamp = baseTime + 500L
            )
        )
        repo.insertMessage(
            com.example.data.model.ChatMessageEntity(
                id = "resume_msg_2",
                sessionId = pastSid,
                sender = "RAMSES",
                text = "شُيّدت مسلات الكرنك من الجرانيت الوردي في أسوان تخليداً لذكرى الملوك.",
                timestamp = baseTime + 1_500L,
                responderPersona = "RAMSES"
            )
        )
        repo.insertSession(
            ChatSession(
                id = emptySid,
                title = "محادثة جديدة",
                createdAt = baseTime + 5_000L,
                updatedAt = baseTime + 5_000L
            )
        )

        // Simulate user having an empty active session pref before closing the app
        context.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("current_session_id", emptySid)
            .apply()

        assertEquals(2, repo.getMessageCountForSession(pastSid))
        assertEquals(0, repo.getMessageCountForSession(emptySid))
        assertEquals(pastSid, repo.getMostRecentNonEmptySession()?.id)

        // Fresh ViewModel simulates app relaunch and should automatically resume pastSid
        val relaunchedVm = RamsesViewModel(app)
        try {
            val resumeDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
            while (
                (relaunchedVm.currentSessionId.value != pastSid || relaunchedVm.messages.value.size < 2) &&
                System.nanoTime() < resumeDeadline
            ) {
                Thread.sleep(30)
                composeTestRule.waitForIdle()
            }
            assertEquals(pastSid, relaunchedVm.currentSessionId.value)
            assertEquals(listOf("resume_msg_1", "resume_msg_2"), relaunchedVm.messages.value.map { it.id })

            // Switching to a second archived conversation immediately preloads its Room messages
            val secondSid = "resume_past_session_03"
            repo.insertSession(
                ChatSession(
                    id = secondSid,
                    title = "معاهدة قادش",
                    createdAt = baseTime + 10_000L,
                    updatedAt = baseTime + 12_000L
                )
            )
            repo.insertMessage(
                com.example.data.model.ChatMessageEntity(
                    id = "resume_msg_3",
                    sessionId = secondSid,
                    sender = "USER",
                    text = "متى وُقعت معاهدة قادش؟",
                    timestamp = baseTime + 11_000L
                )
            )

            composeTestRule.runOnIdle { relaunchedVm.selectSession(secondSid) }
            val switchDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
            while (relaunchedVm.messages.value.none { it.id == "resume_msg_3" } && System.nanoTime() < switchDeadline) {
                Thread.sleep(30)
                composeTestRule.waitForIdle()
            }
            assertEquals(secondSid, relaunchedVm.currentSessionId.value)
            assertTrue(relaunchedVm.messages.value.any { it.id == "resume_msg_3" })
        } finally {
            relaunchedVm.disposeForTesting()
        }
    }

    @Test
    fun `TTS script detection SpeechRecognizer partial promotion and Live fallback mute state work reliably`() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[RamsesViewModel::class.java]

        // 1. Arabic replies speak as Arabic even when UI locale hint is English
        assertFalse(
            com.example.service.TextToSpeechHelper.detectIsEnglishText("أهلاً بك! كيف أساعدك اليوم؟", "en-US")
        )
        assertTrue(
            com.example.service.TextToSpeechHelper.detectIsEnglishText("Hello, how can I help today?", "ar-EG")
        )

        // 2. Partial Arabic transcripts ("ازيك عامل إيه") are promoted on recoverable errors instead of looping back
        assertTrue(com.example.service.SpeechRecognizerHelper.shouldPromotePartialOnError(android.speech.SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(com.example.service.SpeechRecognizerHelper.shouldPromotePartialOnError(android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(com.example.service.SpeechRecognizerHelper.shouldPromotePartialOnError(android.speech.SpeechRecognizer.ERROR_CLIENT))
        assertTrue(com.example.service.SpeechRecognizerHelper.shouldPromotePartialOnError(11))
        assertFalse(com.example.service.SpeechRecognizerHelper.shouldPromotePartialOnError(android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))

        // 3. Fallback Live Call speaker/mic mute toggles reflect accurate state
        composeTestRule.runOnIdle {
            vm.startGeminiLiveCall()
            assertFalse(vm.isLiveSpeakerMuted.value)
            vm.toggleLiveSpeakerMute()
            assertTrue(vm.isLiveSpeakerMuted.value)
            vm.toggleLiveSpeakerMute()
            assertFalse(vm.isLiveSpeakerMuted.value)
            vm.endGeminiLiveCall()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `Internet image request detection person query expansion and Wikidata P18 parsing work reliably`() {
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("وريني صورة الملك توت عنخ آمون"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("وريني صورة لمحمد صلاح من النت"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("عايز اشوف صورة لألبرت أينشتاين"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("صورة توت عنخ آمون"))
        assertTrue(com.example.data.api.GeminiApiClient.isImageGenerationRequest("show me a photo of Cristiano Ronaldo"))
        assertFalse(
            com.example.data.api.GeminiApiClient.isImageGenerationRequest(
                "حلل هذه الصورة",
                hasAttachedImage = true
            )
        )

        val tutQuery = com.example.service.VerifiedImageFetcher.cleanImageSearchQuery("وريني صورة الملك توت عنخ آمون")
        assertTrue(tutQuery.contains("توت عنخ آمون"))
        val tutVariants = com.example.service.VerifiedImageFetcher.expandSearchQueryVariants(tutQuery)
        assertTrue(tutVariants.contains("توت عنخ آمون"))

        val personQuery = com.example.service.VerifiedImageFetcher.cleanImageSearchQuery("وريني صورة لمحمد صلاح من النت")
        val personVariants = com.example.service.VerifiedImageFetcher.expandSearchQueryVariants(personQuery)
        assertTrue("Expected person name without leading lam in $personVariants", personVariants.contains("محمد صلاح"))

        val wikidataJson = """
            {
              "entities": {
                "Q12172": {
                  "claims": {
                    "P18": [
                      {
                        "mainsnak": {
                          "datavalue": {
                            "value": "Tutankhamun_Mask.jpg"
                          }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        assertEquals(
            "Tutankhamun_Mask.jpg",
            com.example.service.VerifiedImageFetcher.parseWikidataImageTitle(wikidataJson)
        )
    }
}
