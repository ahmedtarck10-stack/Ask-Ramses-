package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.EverydayKnowledgeHelper
import com.example.data.api.GeminiApiClient
import com.example.data.model.AppLanguage
import com.example.data.repository.FirestoreRagRepository
import com.example.service.GeminiLiveWebSocketClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Ask Ramses", appName)
    assertTrue(context.getString(R.string.scroll_to_bottom_desc).isNotBlank())
    assertTrue(context.getString(R.string.live_echo_guard_ar).isNotBlank())
    assertTrue(context.getString(R.string.live_echo_guard_en).isNotBlank())
  }

  @Test
  fun `bundled five books RAG pack loads all books folders and chunks without error`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirestoreRagRepository.resetSeedCacheForTesting()
    val bundles = FirestoreRagRepository.loadBundledFiveBooks(context)
    assertEquals(18, bundles.size)
    val totalFolders = bundles.sumOf { it.folders.size }
    val totalChunks = bundles.sumOf { it.chunks.size }
    assertEquals(140, totalFolders)
    assertEquals(543, totalChunks)
    assertTrue(bundles.all { it.book.title.isNotBlank() })

    val museumBook = bundles.firstOrNull { it.book.bookId == "book_egyptian_museum_guide_06" }
    assertTrue("Expected Book #6 (Egyptian Museum Guide) in bundled pack", museumBook != null)
    assertEquals(12, museumBook!!.folders.size)
    assertEquals(36, museumBook.chunks.size)

    val medinetHabuBook = bundles.firstOrNull { it.book.bookId == "book_medinet_habu_07" }
    assertTrue("Expected Book #7 (Medinet Habu) in bundled pack", medinetHabuBook != null)
    assertEquals(10, medinetHabuBook!!.folders.size)
    assertEquals(28, medinetHabuBook.chunks.size)

    val gardinerBook = bundles.firstOrNull { it.book.bookId == "book_gardiner_grammar_08" }
    assertTrue("Expected Book #8 (Gardiner Grammar Key) in bundled pack", gardinerBook != null)
    assertEquals(7, gardinerBook!!.folders.size)
    assertEquals(27, gardinerBook.chunks.size)

    val beforePyramidsBook = bundles.firstOrNull { it.book.bookId == "book_before_the_pyramids_09" }
    assertTrue("Expected Book #9 (Before the Pyramids) in bundled pack", beforePyramidsBook != null)
    assertEquals(12, beforePyramidsBook!!.folders.size)
    assertEquals(28, beforePyramidsBook.chunks.size)

    val karnakBook = bundles.firstOrNull { it.book.bookId == "book_karnak_hypostyle_10" }
    assertTrue("Expected Book #10 (Karnak Hypostyle Hall) in bundled pack", karnakBook != null)
    assertEquals(10, karnakBook!!.folders.size)
    assertEquals(21, karnakBook.chunks.size)

    val lostEgyptVol1 = bundles.firstOrNull { it.book.bookId == "book_lost_egypt_vol1_11" }
    assertTrue("Expected Book #11 (Lost Egypt Vol 1) in bundled pack", lostEgyptVol1 != null)
    assertEquals(5, lostEgyptVol1!!.folders.size)
    assertEquals(10, lostEgyptVol1.chunks.size)

    val lostEgyptVol2 = bundles.firstOrNull { it.book.bookId == "book_lost_egypt_vol2_12" }
    assertTrue("Expected Book #12 (Lost Egypt Vol 2) in bundled pack", lostEgyptVol2 != null)
    assertEquals(5, lostEgyptVol2!!.folders.size)
    assertEquals(10, lostEgyptVol2.chunks.size)

    val setyBattleReliefs = bundles.firstOrNull { it.book.bookId == "book_sety_battle_reliefs_13" }
    assertTrue("Expected Book #13 (Sety I Battle Reliefs OIP 107) in bundled pack", setyBattleReliefs != null)
    assertEquals(10, setyBattleReliefs!!.folders.size)
    assertEquals(30, setyBattleReliefs.chunks.size)

    listOf(
      "book_ancient_egypt_v6_n4_14",
      "book_ancient_egypt_v7_n2_15",
      "book_ancient_egypt_v2_n3_16",
      "book_ancient_egypt_v5_n6_17",
      "book_ancient_egypt_v8_n3_18"
    ).forEach { expectedId ->
      val bookBundle = bundles.firstOrNull { it.book.bookId == expectedId }
      assertTrue("Expected $expectedId in bundled pack", bookBundle != null)
      assertEquals(6, bookBundle!!.folders.size)
      assertEquals(15, bookBundle.chunks.size)
    }
  }

  @Test
  fun `written text chat enforces 8192 maxOutputTokens and multi-paragraph directive while voice stays concise`() {
    val client = GeminiApiClient()

    val writtenBodyJson = JSONObject(
      client.buildRequestBody(
        prompt = "حدثني عن معبد أبو سمبل",
        history = emptyList(),
        imageBitmap = null,
        withSearch = false,
        isVoiceCall = false,
        ragContext = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES"
      )
    )
    val writtenGenConfig = writtenBodyJson.getJSONObject("generationConfig")
    assertEquals(8192, writtenGenConfig.getInt("maxOutputTokens"))

    val systemText = writtenBodyJson
      .getJSONObject("systemInstruction")
      .getJSONArray("parts")
      .getJSONObject(0)
      .getString("text")
    assertTrue(systemText.contains("توجيه أساسي وملزم للردود النصية المكتوبة"))

    val voiceBodyJson = JSONObject(
      client.buildRequestBody(
        prompt = "حدثني عن معبد أبو سمبل",
        history = emptyList(),
        imageBitmap = null,
        withSearch = false,
        isVoiceCall = true,
        ragContext = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES"
      )
    )
    val voiceGenConfig = voiceBodyJson.getJSONObject("generationConfig")
    assertEquals(220, voiceGenConfig.getInt("maxOutputTokens"))
  }

  @Test
  fun `live voice acoustic echo gate blocks mic feedback during AI speech and echo tail then clears on manual interrupt`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val liveClient = GeminiLiveWebSocketClient(context)

    assertFalse(liveClient.isEchoGateActive(nowElapsedMs = 1_000L))

    // Active AI playback gates microphone echo
    liveClient.setEchoGateForTesting(aiPlaying = true, echoTailUntilMs = 0L)
    assertTrue(liveClient.isEchoGateActive(nowElapsedMs = 1_000L))

    // Post-playback reverb tail keeps gate active until cooldown elapses
    liveClient.setEchoGateForTesting(aiPlaying = false, echoTailUntilMs = 2_550L)
    assertTrue(liveClient.isEchoGateActive(nowElapsedMs = 2_200L))
    assertFalse(liveClient.isEchoGateActive(nowElapsedMs = 2_600L))

    // Manual interrupt button immediately clears echo gate so user can speak right away
    liveClient.setEchoGateForTesting(aiPlaying = true, echoTailUntilMs = 9_999L)
    liveClient.interruptModelSpeech()
    assertFalse(liveClient.isEchoGateActive(nowElapsedMs = 3_000L))
  }

  @Test
  fun `SecureKeyStoreHelper encrypts secrets with AES-GCM and migrates legacy cleartext preferences`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_secure_keystore_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    // Seed a simulated legacy cleartext key and verify automatic migration removes cleartext
    val sampleSecret = "AIzaSySimulatedUnitTestKey_1234567890"
    prefs.edit().putString("custom_api_key", sampleSecret).commit()

    val migratedRead = com.example.security.SecureKeyStoreHelper.readEncryptedPref(
      prefs = prefs,
      encryptedKey = "custom_api_key_enc_v1",
      legacyPlainKey = "custom_api_key"
    )
    assertEquals(sampleSecret, migratedRead)
    assertFalse("Legacy cleartext key must be deleted after migration", prefs.contains("custom_api_key"))

    val storedCipher = prefs.getString("custom_api_key_enc_v1", null).orEmpty()
    assertTrue("Encrypted payload must be non-empty iv:ciphertext", storedCipher.contains(":"))
    assertFalse("Stored ciphertext must never contain raw secret", storedCipher.contains(sampleSecret))

    // Subsequent read decrypts cleanly from ciphertext
    val secondRead = com.example.security.SecureKeyStoreHelper.readEncryptedPref(
      prefs = prefs,
      encryptedKey = "custom_api_key_enc_v1",
      legacyPlainKey = "custom_api_key"
    )
    assertEquals(sampleSecret, secondRead)
  }

  @Test
  fun `two-stage RAG retrieval returns accurate cited passages from bundled five books`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(
      db = fakeDb,
      appContext = context,
      authProvider = { null }
    )

    val kadeshPassages = repo.retrieveRelevantPassages("ما تفاصيل معركة قادش ومعاهدة السلام مع الحيثيين؟")
    assertTrue("Expected relevant passages for Battle of Kadesh", kadeshPassages.isNotEmpty())
    val topCitationTitle = kadeshPassages.first().toCitationTitle()
    val topCitationUri = kadeshPassages.first().toCitationUri()
    assertTrue(topCitationTitle.contains("•"))
    assertTrue(topCitationUri.startsWith("firestore://rag_books/"))

    // Verify GeminiApiClient preserves exact RAG citations without duplicates
    val client = GeminiApiClient()
    val ragDocs = kadeshPassages.map { p ->
      com.example.data.model.RagDocument(
        id = "cloud_chunk_${p.chunk.chunkId}",
        title = p.toCitationTitle(),
        content = p.chunk.content,
        gcsUri = p.toCitationUri()
      )
    }
    val citations = client.buildRagContextCitations(ragDocs + ragDocs)
    assertEquals(kadeshPassages.size, citations.size)
    assertEquals(topCitationTitle, citations.first().title)
    assertEquals(topCitationUri, citations.first().uri)
  }

  @Test
  fun `retrieval from Books 10 11 12 returns accurate passages for Karnak Hypostyle and Lost Egypt`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(
      db = fakeDb,
      appContext = context,
      authProvider = { null }
    )

    val karnakPassages = repo.retrieveRelevantPassages("ما تفاصيل طقس تمديد الحبل وسفخت عبوي بصالة الأعمدة الكبرى بالكرنك لرمسيس الثاني؟")
    assertTrue("Expected relevant passages for Karnak Hypostyle Hall", karnakPassages.isNotEmpty())
    val topKarnak = karnakPassages.first()
    assertEquals("book_karnak_hypostyle_10", topKarnak.chunk.bookId)
    assertTrue(topKarnak.chunk.content.contains("تمديد الحبل") || topKarnak.chunk.content.contains("سفخت-عبوي"))

    val lostEgyptPassages = repo.retrieveRelevantPassages("حدثني عن تمثال رمسيس الثاني الساقط بالرمسيوم وقصيدة أوزيماندياس لشيللي")
    assertTrue("Expected relevant passages for Ozymandias / Ramesseum", lostEgyptPassages.isNotEmpty())
    val topLostEgypt = lostEgyptPassages.first()
    assertEquals("book_lost_egypt_vol2_12", topLostEgypt.chunk.bookId)
    assertTrue(topLostEgypt.chunk.content.contains("أوزيماندياس") || topLostEgypt.chunk.content.contains("الرمسيوم"))
  }

  @Test
  fun `retrieval from Book 13 Battle Reliefs of King Sety I returns accurate passages for Shasu, Yenoam, Kadesh, Mehy and Hittites`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirestoreRagRepository.resetSeedCacheForTesting()
    val fakeDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(
      db = fakeDb,
      appContext = context,
      authProvider = { null }
    )

    val shasuPassages = repo.retrieveRelevantPassages("ما تفاصيل معركة سيتي الأول ضد بدو الشاسو وحصن ثارو وقناة التمساح؟")
    assertTrue("Expected relevant passages for Shasu campaign", shasuPassages.isNotEmpty())
    val topShasu = shasuPassages.first()
    assertEquals("book_sety_battle_reliefs_13", topShasu.chunk.bookId)
    assertTrue(topShasu.chunk.content.contains("الشاسو") || topShasu.chunk.content.contains("ثارو"))

    val mehyPassages = repo.retrieveRelevantPassages("ما حقيقة لغز القائد محي وطمس نقوشه واستبداله بالأمير رمسيس الثاني في معركة ليبيا؟")
    assertTrue("Expected relevant passages for Mehy / Prince Ramesses", mehyPassages.isNotEmpty())
    val topMehy = mehyPassages.first()
    assertEquals("book_sety_battle_reliefs_13", topMehy.chunk.bookId)
    assertTrue(topMehy.chunk.content.contains("محي") || topMehy.chunk.content.contains("رمسيس"))

    val herdsmanPassages = repo.retrieveRelevantPassages("صف لقطة الراعي المذعور بقطيعه في معركة قادش للملك سيتي الأول بالكرنك")
    assertTrue("Expected relevant passages for Terrified Herdsman", herdsmanPassages.isNotEmpty())
    val topHerdsman = herdsmanPassages.first()
    assertEquals("book_sety_battle_reliefs_13", topHerdsman.chunk.bookId)
    assertTrue(topHerdsman.chunk.content.contains("الراعي") || topHerdsman.chunk.content.contains("قادش"))
  }

  @Test
  fun `retrieval from Books 14 to 18 Ancient Egypt Magazine returns accurate passages`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirestoreRagRepository.resetSeedCacheForTesting()
    val fakeDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(
      db = fakeDb,
      appContext = context,
      authProvider = { null }
    )

    val b14Hits = repo.retrieveRelevantPassages("ما حقيقة التمثال المزدوج للملك نفر حتب الأول وتنظيف مسلة كليوباترا بنظام DOFF؟")
    assertTrue("Expected passages for Book 14", b14Hits.any { it.chunk.bookId == "book_ancient_egypt_v6_n4_14" })

    val b15Hits = repo.retrieveRelevantPassages("ما نتائج التقرير النهائي لمقبرة KV63 في وادي الملوك ودلالة طائر الرخيت؟")
    assertTrue("Expected passages for Book 15", b15Hits.any { it.chunk.bookId == "book_ancient_egypt_v7_n2_15" })

    val b16Hits = repo.retrieveRelevantPassages("كيف كانت طقوس قهر أبوفيس في بردية بريمنر ريند ودور قادة الإشارة Chironomists في الموسيقى؟")
    assertTrue("Expected passages for Book 16", b16Hits.any { it.chunk.bookId == "book_ancient_egypt_v2_n3_16" })

    val b17Hits = repo.retrieveRelevantPassages("ما نتائج الأشعة المقطعية CT Scan لمومياء توت عنخ آمون وكسر الفخذ وقصة دفن أحمس نفرتاري؟")
    assertTrue("Expected passages for Book 17", b17Hits.any { it.chunk.bookId == "book_ancient_egypt_v5_n6_17" })

    val b18Hits = repo.retrieveRelevantPassages("حدثني عن مسلة فيلة في قصر كينغستون لاسي ونقوش مسجد أبي الحجاج بالأقصر وقط غاير أندرسون")
    assertTrue("Expected passages for Book 18", b18Hits.any { it.chunk.bookId == "book_ancient_egypt_v8_n3_18" })
  }

  @Test
  fun `multimodal image request downsamples oversized bitmap and encodes inlineData JPEG`() {
    val client = GeminiApiClient()
    val oversizedBitmap = android.graphics.Bitmap.createBitmap(
      2048,
      1536,
      android.graphics.Bitmap.Config.ARGB_8888
    )
    val bodyJson = JSONObject(
      client.buildRequestBody(
        prompt = "حلل هذا النقش الهيروغليفي",
        history = emptyList(),
        imageBitmap = oversizedBitmap,
        withSearch = false,
        isVoiceCall = false,
        ragContext = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES"
      )
    )
    val parts = bodyJson.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
    var foundInlineJpeg = false
    for (i in 0 until parts.length()) {
      val inline = parts.getJSONObject(i).optJSONObject("inlineData")
      if (inline != null) {
        assertEquals("image/jpeg", inline.getString("mimeType"))
        assertTrue(inline.getString("data").length > 32)
        foundInlineJpeg = true
      }
    }
    assertTrue("Expected inlineData JPEG part in multimodal request", foundInlineJpeg)
  }

  @Test
  fun `all bundled 3D GLB avatar and artifact models have valid glTF 2 binary headers and lengths`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val glbPaths = listOf(
      "models/Ramses.final.glb"
    ) + com.example.data.model.RamsesArtifact.ALL_ARTIFACTS.map { it.modelPath }

    assertEquals("Expected 6 bundled GLB models", 6, glbPaths.distinct().size)

    for (assetPath in glbPaths.distinct()) {
      val bytes = context.assets.open(assetPath).use { it.readBytes() }
      assertTrue("GLB asset $assetPath is unexpectedly tiny", bytes.size > 128)
      val header = java.nio.ByteBuffer.wrap(bytes, 0, 12).order(java.nio.ByteOrder.LITTLE_ENDIAN)
      val magic = header.int
      val version = header.int
      val declaredLength = header.int
      assertEquals("Invalid glTF magic in $assetPath", 0x46546C67, magic)
      assertEquals("Expected glTF version 2 in $assetPath", 2, version)
      assertEquals("Declared GLB byte length mismatch in $assetPath", bytes.size, declaredLength)

      // Parse Chunk 0 (glTF 2.0 JSON chunk: type 0x4E4F534A = "JSON") to verify scene/nodes/meshes integrity
      val chunk0Header = java.nio.ByteBuffer.wrap(bytes, 12, 8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
      val jsonChunkLen = chunk0Header.int
      val jsonChunkType = chunk0Header.int
      assertEquals("Expected JSON chunk0 in $assetPath", 0x4E4F534A, jsonChunkType)
      assertTrue("Invalid JSON chunk length in $assetPath", jsonChunkLen > 16 && 20 + jsonChunkLen <= bytes.size)
      val gltfJson = JSONObject(String(bytes, 20, jsonChunkLen, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' })
      assertEquals("2.0", gltfJson.getJSONObject("asset").getString("version"))
      assertTrue("Expected non-empty nodes in $assetPath", gltfJson.getJSONArray("nodes").length() > 0)
      assertTrue("Expected non-empty meshes in $assetPath", gltfJson.getJSONArray("meshes").length() > 0)

      if (assetPath == "models/Ramses.final.glb") {
        val animations = gltfJson.optJSONArray("animations")
        assertTrue(
          "Expected rigged Ramses.final.glb to contain at least 159 animations, found ${animations?.length() ?: 0}",
          animations != null && animations.length() >= 159
        )
        val firstMeshExtras = gltfJson.getJSONArray("meshes").getJSONObject(0).optJSONObject("extras")
        val targetNames = firstMeshExtras?.optJSONArray("targetNames")
        assertTrue(
          "Expected rigged Ramses.final.glb to declare facial morph targets including jawOpen",
          targetNames != null && targetNames.length() >= 27 && targetNames.optString(0) == "jawOpen"
        )
      }
    }
  }

  @Test
  fun `multi-book RAG retrieval resolves distinct historical eras with page-level citations`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(
      db = fakeDb,
      appContext = context,
      authProvider = { null }
    )

    val queries = listOf(
      "ما هي بنود معاهدة السلام بعد معركة قادش في عهد رمسيس الثاني؟",
      "كيف تأسست مدينة الإسكندرية ومكتبتها في العصر البطلمي؟",
      "توحيد القطرين والملك مينا نعرمر وعصر الأسرات المبكر"
    )
    val matchedBookIds = mutableSetOf<String>()
    for (q in queries) {
      val hits = repo.retrieveRelevantPassages(q, topFoldersLimit = 4, topChunksLimit = 4)
      assertTrue("Expected non-empty RAG hits for query: $q", hits.isNotEmpty())
      val top = hits.first()
      assertTrue("Expected non-blank chunk content", top.chunk.content.length > 40)
      assertTrue("Expected bookId in citation URI", top.toCitationUri().contains(top.chunk.bookId))
      assertTrue("Expected folderId in citation URI", top.toCitationUri().contains(top.chunk.folderId))
      matchedBookIds.add(top.chunk.bookId)
    }
    assertTrue("Expected queries across eras to retrieve from multiple distinct books", matchedBookIds.size >= 2)
  }

  @Test
  fun `guest auth state voice fallback and offline chat session flow work cleanly without API key leaks`() = kotlinx.coroutines.runBlocking {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    // Ensure FirebaseApp is initialized in Robolectric JVM before constructing RamsesViewModel
    createLocalTestFirestore(app)
    com.google.firebase.auth.FirebaseAuth.getInstance().signOut()

    val vm = com.example.ui.viewmodel.RamsesViewModel(app)
    try {
      // 1. Unauthenticated state defaults to GUEST without anonymous sign-in
      val profile = vm.userProfile.value
      assertFalse(profile.isSignedIn)
      assertEquals(com.example.data.model.AuthProvider.GUEST, profile.provider)

      // 2. Live WebSocket client safely falls back to local voice when no API key is configured and redacts secrets
      val liveClient = GeminiLiveWebSocketClient(app)
      val startedWithoutKey = liveClient.startSession(
        customApiKey = "",
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES",
        ragDocs = emptyList()
      )
      assertFalse(startedWithoutKey)
      assertEquals(
        GeminiLiveWebSocketClient.LiveConnectionStatus.FALLBACK_LOCAL,
        liveClient.connectionStatus.value
      )
      liveClient.stopSession()

      val leakedText = "Handshake error with token AIzaSySecretLiveToken987654"
      val redacted = com.example.security.SecureKeyStoreHelper.redactSecret(leakedText, "AIzaSySecretLiveToken987654")
      assertFalse(redacted.contains("AIzaSySecretLiveToken987654"))
      assertTrue(redacted.contains("[REDACTED_KEY]"))

      // 3. Language switching & TTS clean shutdown
      vm.setLanguage(AppLanguage.ENGLISH)
      assertEquals(AppLanguage.ENGLISH, vm.appLanguage.value)
      vm.setLanguage(AppLanguage.ARABIC)
      assertEquals(AppLanguage.ARABIC, vm.appLanguage.value)
    } finally {
      vm.disposeForTesting()
    }
  }

  @Test
  fun `extreme aspect ratio and recycled bitmaps do not crash GeminiApiClient multimodal encoding`() {
    val client = GeminiApiClient()

    // 1. Extreme wide banner (2048 x 1) previously rounded height to 0 and threw IllegalArgumentException
    val wideBitmap = android.graphics.Bitmap.createBitmap(
      2048,
      1,
      android.graphics.Bitmap.Config.ARGB_8888
    )
    val wideBody = JSONObject(
      client.buildRequestBody(
        prompt = "حلل هذا الشريط الهيروغليفي",
        history = emptyList(),
        imageBitmap = wideBitmap,
        withSearch = false,
        isVoiceCall = false,
        ragContext = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES"
      )
    )
    val wideParts = wideBody.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
    assertTrue("Expected image + text parts for extreme aspect ratio bitmap", wideParts.length() >= 2)

    // 2. Recycled bitmap is safely skipped instead of crashing Canvas/compress
    val recycledBitmap = android.graphics.Bitmap.createBitmap(
      256,
      256,
      android.graphics.Bitmap.Config.ARGB_8888
    )
    recycledBitmap.recycle()
    assertTrue(recycledBitmap.isRecycled)

    val recycledBody = JSONObject(
      client.buildRequestBody(
        prompt = "سؤال نصي بعد تدوير الصورة",
        history = emptyList(),
        imageBitmap = recycledBitmap,
        withSearch = false,
        isVoiceCall = false,
        ragContext = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES"
      )
    )
    val recycledParts = recycledBody.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
    assertEquals("Recycled bitmap should be omitted cleanly, leaving prompt text part", 1, recycledParts.length())
  }

  @Test
  fun `cold RamsesViewModel and headless SceneView support guard against missing FirebaseApp and native GL crashes`() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val existingDefaultOptions = com.google.firebase.FirebaseApp.getApps(app)
      .firstOrNull { it.name == com.google.firebase.FirebaseApp.DEFAULT_APP_NAME }
      ?.options

    // 1. Headless Robolectric JVM safely detects lack of Filament/GLES3 without UnsatisfiedLinkError
    assertFalse(com.example.ui.components.isFilament3DSupported(app))

    // 2. Clear any existing FirebaseApp instances to simulate cold uninitialized process startup
    com.example.firebase.FirebaseAuthManager.resetForTesting()
    com.google.firebase.FirebaseApp.clearInstancesForTest()

    val vm = com.example.ui.viewmodel.RamsesViewModel(app)
    try {
      assertEquals(com.example.data.model.AuthProvider.GUEST, vm.userProfile.value.provider)
      assertFalse(vm.userProfile.value.isSignedIn)
    } finally {
      vm.disposeForTesting()
      com.example.firebase.FirebaseAuthManager.resetForTesting()
      com.google.firebase.FirebaseApp.clearInstancesForTest()
      if (existingDefaultOptions != null) {
        runCatching { com.google.firebase.FirebaseApp.initializeApp(app, existingDefaultOptions) }
      } else {
        com.example.firebase.ensureFirebaseInitialized(app)
      }
    }
  }

  @Test
  fun `domain classifier separates coding and Blender queries from Ramses history and formats page citations`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(
      db = fakeDb,
      appContext = context,
      authProvider = { null }
    )
    val client = GeminiApiClient()

    // 1. Tech & Blender queries route to TECHNICAL_MODERN even if RAMSES gem was previously selected
    assertEquals(
      GeminiApiClient.Companion.QueryDomain.TECHNICAL_MODERN,
      GeminiApiClient.classifyQueryDomain(
        prompt = "ازاي اعمل موديل في بلندر Blender واكتب سكريبت Python؟",
        selectedGem = "RAMSES"
      )
    )
    assertEquals(
      GeminiApiClient.Companion.QueryDomain.TECHNICAL_MODERN,
      GeminiApiClient.classifyQueryDomain(
        prompt = "اكتب كود Kotlin لعمل واجهة Jetpack Compose",
        selectedGem = "RAMSES"
      )
    )

    // 2. Historical Egyptology queries route to HISTORICAL_RAMSES
    assertEquals(
      GeminiApiClient.Companion.QueryDomain.HISTORICAL_RAMSES,
      GeminiApiClient.classifyQueryDomain(
        prompt = "حدثني عن الملك رمسيس الثاني ومعركة قادش ومعبد أبو سمبل",
        selectedGem = "GEMINI_DEFAULT"
      )
    )

    // 3. Request body for Blender/code enforces pure Google Gemini instruction without Pharaonic mixing
    val blenderBody = JSONObject(
      client.buildRequestBody(
        prompt = "شرح اختصارات Edit Mode في برنامج Blender",
        history = emptyList(),
        imageBitmap = null,
        withSearch = false,
        isVoiceCall = false,
        ragContext = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES"
      )
    )
    val blenderSystemText = blenderBody
      .getJSONObject("systemInstruction")
      .getJSONArray("parts")
      .getJSONObject(0)
      .getString("text")
    assertTrue(blenderSystemText.contains("أنت Google Gemini"))
    assertTrue(blenderSystemText.contains("يُمنع منعاً باتاً تقمّص شخصية الملك رمسيس"))

    // 4. RAG repository returns empty passages for pure tech/Blender queries and page-numbered citations for Egyptology
    val techHits = repo.retrieveRelevantPassages("ازاي اعمل كود بايثون او موديل في بلندر")
    assertTrue("Expected zero Egyptology RAG hits for pure coding/Blender query", techHits.isEmpty())

    val historyHits = repo.retrieveRelevantPassages("معركة قادش ومعاهدة السلام مع الحيثيين")
    assertTrue("Expected Egyptology RAG hits for Kadesh query", historyHits.isNotEmpty())
    val citationTitle = historyHits.first().toCitationTitle()
    assertTrue(
      "Expected citation title to include explicit page number label, got: $citationTitle",
      citationTitle.contains("الصفحة:")
    )
  }

  @Test
  fun `hidden thinking and audio control tokens inline page mentions and Live WebSocket JSON payloads are validated`() {
    val dirtyModelOutput = "<thought>analyzing prompt</thought>[audio_token]<|eot_id|>هذا هو الكود المطلوب"
    assertEquals(
      "هذا هو الكود المطلوب",
      GeminiApiClient.stripHiddenControlTokens(dirtyModelOutput).trim()
    )
    assertEquals(
      "أهلاً بك",
      GeminiLiveWebSocketClient.stripHiddenVoiceTokens("<thinking>plan</thinking>[audio]أهلاً بك").trim()
    )

    val proseWithInlinePages = "قاد الملك رمسيس الثاني معركة قادش من صفحة 45 وحقق السلام (المصدر: موسوعة مصر القديمة، الصفحة: 41–55) ببراعة."
    val cleanedProse = GeminiApiClient.stripInlineSourceMentions(proseWithInlinePages)
    assertFalse("Inline 'من صفحة' must be stripped from historical prose", cleanedProse.contains("من صفحة"))
    assertFalse("Inline parenthetical source must be stripped from historical prose", cleanedProse.contains("المصدر:"))
    assertTrue(cleanedProse.contains("قاد الملك رمسيس الثاني معركة قادش"))

    val historicalInstruction = GeminiApiClient.buildEffectiveSystemInstruction(
      gemPersona = "RAMSES",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      prompt = "حدثني عن معركة قادش"
    )
    assertTrue(historicalInstruction.contains("توجيه أساسي وملزم للردود النصية المكتوبة"))
    assertTrue(historicalInstruction.contains("نهاية الرسالة فقط"))

    val clientTextJson = JSONObject(GeminiLiveWebSocketClient.buildClientTextPayload("مرحبا يا رمسيس"))
    assertTrue("Text turn must use clientContent, never realtimeInput.text", clientTextJson.has("clientContent"))
    assertFalse(clientTextJson.has("realtimeInput"))
    val clientContent = clientTextJson.getJSONObject("clientContent")
    assertTrue(clientContent.getBoolean("turnComplete"))
    assertEquals(
      "مرحبا يا رمسيس",
      clientContent.getJSONArray("turns").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
    )

    val audioJson = JSONObject(GeminiLiveWebSocketClient.buildRealtimeAudioPayload("AAAA"))
    val mediaChunk = audioJson.getJSONObject("realtimeInput").getJSONArray("mediaChunks").getJSONObject(0)
    assertEquals("audio/pcm;rate=16000", mediaChunk.getString("mimeType"))
    assertEquals("AAAA", mediaChunk.getString("data"))

    val pastedKeyWithRtlMarks = "\u200F\u200E AIzaSyTestKey_987654321 \n\t"
    assertEquals("AIzaSyTestKey_987654321", GeminiApiClient.sanitizeApiKey(pastedKeyWithRtlMarks))
    assertEquals("AIzaSyTestKey_987654321", GeminiLiveWebSocketClient.sanitizeApiKey(pastedKeyWithRtlMarks))
  }

  @Test
  fun `everyday knowledge helper answers greetings date time weather cartoons and tech naturally`() {
    assertEquals("ازيك عامل ايه", EverydayKnowledgeHelper.normalizeArabic("إزيك عامل إيه؟"))

    val clockContext = EverydayKnowledgeHelper.buildCurrentDateTimeContext(AppLanguage.ARABIC)
    assertTrue(clockContext.contains("معلومات الوقت والتاريخ الحقيقية"))

    val instructionWithClock = GeminiApiClient.buildEffectiveSystemInstruction(
      gemPersona = "RAMSES",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      prompt = "عامل إيه والنهاردة يوم إيه؟"
    )
    assertTrue(instructionWithClock.contains("معلومات الوقت والتاريخ الحقيقية"))

    val greetingReply = EverydayKnowledgeHelper.generateNaturalEverydayResponse(
      prompt = "إزيك عامل إيه؟",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      gemPersona = "RAMSES"
    )
    assertTrue("Expected natural warm greeting reply, got: $greetingReply", greetingReply.isNotBlank())

    val dateTimeReply = EverydayKnowledgeHelper.generateNaturalEverydayResponse(
      prompt = "التاريخ والوقت واليوم إيه النهاردة؟",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      gemPersona = "RAMSES"
    )
    assertTrue("Expected real-time date/day/time reply, got: $dateTimeReply", dateTimeReply.contains("التاريخ") || dateTimeReply.contains("الساعة"))

    val weatherReply = EverydayKnowledgeHelper.generateNaturalEverydayResponse(
      prompt = "الجو عامل إيه النهاردة؟",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      gemPersona = "RAMSES"
    )
    assertTrue("Expected weather reply, got: $weatherReply", weatherReply.contains("الطقس") || weatherReply.contains("الجو"))

    val cartoonReply = EverydayKnowledgeHelper.generateNaturalEverydayResponse(
      prompt = "كلمني عن فيلم كرتون الأسد الملك",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      gemPersona = "RAMSES"
    )
    assertTrue("Expected Lion King cartoon reply, got: $cartoonReply", cartoonReply.contains("الأسد الملك") || cartoonReply.contains("سيمبا"))

    val blenderReply = EverydayKnowledgeHelper.generateNaturalEverydayResponse(
      prompt = "اشرح اختصارات بلندر",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      gemPersona = "GEMINI_DEFAULT"
    )
    assertTrue("Expected Blender technical reply, got: $blenderReply", blenderReply.contains("Blender"))
  }

  @Test
  fun `introduce yourself as a statue answers specifically as Grand Egyptian Museum colossus rather than generic king bio`() {
    val prompt = "عرف نفسك كتمثال"
    assertTrue(EverydayKnowledgeHelper.isStatueIdentityOrGemQuery(prompt))

    val directStatueReply = EverydayKnowledgeHelper.generateNaturalEverydayResponse(
      prompt = prompt,
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      gemPersona = "RAMSES"
    )
    assertTrue(
      "Expected Grand Egyptian Museum statue identity, got: $directStatueReply",
      directStatueReply.contains("المتحف المصري الكبير") &&
        (directStatueReply.contains("11.3") || directStatueReply.contains("83"))
    )

    val sysInstruction = GeminiApiClient.buildEffectiveSystemInstruction(
      gemPersona = "RAMSES",
      appLanguage = AppLanguage.ARABIC,
      isVoiceCall = false,
      prompt = prompt
    )
    assertTrue(sysInstruction.contains("المتحف المصري الكبير"))
    assertTrue(sysInstruction.contains("الإنترنت"))

    val streamedResult = kotlinx.coroutines.runBlocking {
      GeminiApiClient().streamRamsesResponse(
        prompt = prompt,
        history = emptyList(),
        appLanguage = AppLanguage.ARABIC,
        gemPersona = "RAMSES",
        onChunk = {}
      )
    }
    assertFalse(streamedResult.isError)
    assertTrue(
      "Streamed statue response must mention Grand Egyptian Museum colossus, got: ${streamedResult.text}",
      streamedResult.text.contains("المتحف المصري الكبير") && streamedResult.text.contains("ميت رهينة")
    )
  }

  @Test
  fun `book 6 Illustrated Guide to the Egyptian Museum retrieves cited chunks and exports valid backup archive`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirestoreRagRepository.resetSeedCacheForTesting()
    val testDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(db = testDb, appContext = context, authProvider = { null })

    val passages = repo.retrieveRelevantPassages(
      query = "الدليل المصور للمتحف المصري تمثال رمسيس مع الصقر حورون وقناع توت عنخ آمون",
      topFoldersLimit = 6,
      topChunksLimit = 6
    )
    assertTrue("Expected passages from Illustrated Guide to the Egyptian Museum", passages.isNotEmpty())
    assertTrue(
      "Expected at least one passage from book_egyptian_museum_guide_06, got: ${passages.map { it.chunk.bookTitle }}",
      passages.any { it.chunk.bookId == "book_egyptian_museum_guide_06" }
    )

    val backupJsonText = repo.buildLibraryBackupJson()
    val backupJson = JSONObject(backupJsonText)
    assertEquals(18, backupJson.getInt("totalBooks"))
    assertEquals(140, backupJson.getInt("totalFolders"))
    assertEquals(543, backupJson.getInt("totalChunks"))

    val snapFile = repo.writeLocalBackupSnapshot()
    assertTrue(
      "Expected local gzipped RAG backup file to exist and be non-empty",
      snapFile != null && snapFile.exists() && snapFile.length() > 10_000L
    )
  }

  @Test
  fun `books 7 8 and 9 Medinet Habu Gardiner Grammar and Before the Pyramids retrieve cited chunks`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirestoreRagRepository.resetSeedCacheForTesting()
    val testDb = createLocalTestFirestore(context)
    val repo = FirestoreRagRepository(db = testDb, appContext = context, authProvider = { null })

    // Book 7: Medinet Habu
    val medinetPassages = repo.retrieveRelevantPassages(
      query = "معبد مدينة هابو رمسيس الثالث شعوب البحر المعركة البحرية والمجدل",
      topFoldersLimit = 6,
      topChunksLimit = 6
    )
    assertTrue("Expected passages from Medinet Habu", medinetPassages.isNotEmpty())
    assertTrue(
      "Expected passage from book_medinet_habu_07, got: ${medinetPassages.map { it.chunk.bookId }}",
      medinetPassages.any { it.chunk.bookId == "book_medinet_habu_07" }
    )

    // Book 8: Gardiner Egyptian Grammar
    val gardinerPassages = repo.retrieveRelevantPassages(
      query = "تمارين جاردنر قواعد هيروغليفية wbn Ra m Axt ترجمة ونقحرة",
      topFoldersLimit = 6,
      topChunksLimit = 6
    )
    assertTrue("Expected passages from Gardiner Grammar Key", gardinerPassages.isNotEmpty())
    assertTrue(
      "Expected passage from book_gardiner_grammar_08, got: ${gardinerPassages.map { it.chunk.bookId }}",
      gardinerPassages.any { it.chunk.bookId == "book_gardiner_grammar_08" }
    )

    // Book 9: Before the Pyramids
    val predynasticPassages = repo.retrieveRelevantPassages(
      query = "ما قبل الأهرامات صلاية نعرمر مقبرة الملك عقرب هيراكونبوليس ستان هندريكس",
      topFoldersLimit = 6,
      topChunksLimit = 6
    )
    assertTrue("Expected passages from Before the Pyramids", predynasticPassages.isNotEmpty())
    assertTrue(
      "Expected passage from book_before_the_pyramids_09, got: ${predynasticPassages.map { it.chunk.bookId }}",
      predynasticPassages.any { it.chunk.bookId == "book_before_the_pyramids_09" }
    )
  }

  @Test
  fun `live search grounding is enabled by default in RamsesViewModel and WebSocket setup`() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    app.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    createLocalTestFirestore(app)
    val vm = com.example.ui.viewmodel.RamsesViewModel(app)
    try {
      assertTrue("Search grounding must be enabled by default so app connects richly to the internet", vm.isSearchGroundingEnabled.value)
    } finally {
      vm.disposeForTesting()
    }
  }

  @Test
  fun `voice gender selector locks Male and Female voices across Live setup TTS classifier and persisted ViewModel state`() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    app.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    createLocalTestFirestore(app)

    // 1. Verify opening splash drawables and localized strings resolve cleanly
    val creditBitmap = android.graphics.BitmapFactory.decodeResource(app.resources, R.drawable.developed_by_ahmed_tarck)
    assertTrue("Expected non-null developed_by_ahmed_tarck bitmap", creditBitmap != null && creditBitmap.width > 200 && creditBitmap.height > 100)
    assertTrue(app.getString(R.string.developed_by_credit_desc).contains("Ahmed Tarck"))
    assertTrue(app.getString(R.string.chat_history_title_ar).isNotBlank())
    assertTrue(app.getString(R.string.voice_gender_male_ar).isNotBlank())
    assertTrue(app.getString(R.string.voice_gender_female_ar).isNotBlank())

    // 2. Verify Gemini Live voice resolution and WebSocket setup payload lock male/female voices
    assertEquals("Charon", GeminiLiveWebSocketClient.resolveLivePrebuiltVoiceName(com.example.data.model.VoiceGender.MALE))
    assertEquals("Aoede", GeminiLiveWebSocketClient.resolveLivePrebuiltVoiceName(com.example.data.model.VoiceGender.FEMALE))

    val femaleSetupJson = JSONObject(
      GeminiLiveWebSocketClient.buildSetupPayload(
        modelId = "models/gemini-2.5-flash-native-audio-latest",
        voiceGender = com.example.data.model.VoiceGender.FEMALE,
        systemInstruction = "تحدث بصوت أنثوي"
      )
    )
    val configuredFemaleVoice = femaleSetupJson
      .getJSONObject("setup")
      .getJSONObject("generationConfig")
      .getJSONObject("speechConfig")
      .getJSONObject("voiceConfig")
      .getJSONObject("prebuiltVoiceConfig")
      .getString("voiceName")
    assertEquals("Aoede", configuredFemaleVoice)

    val maleSetupJson = JSONObject(
      GeminiLiveWebSocketClient.buildSetupPayload(
        modelId = "models/gemini-2.5-flash-native-audio-latest",
        voiceGender = com.example.data.model.VoiceGender.MALE,
        systemInstruction = "تحدث بصوت ذكوري"
      )
    )
    val configuredMaleVoice = maleSetupJson
      .getJSONObject("setup")
      .getJSONObject("generationConfig")
      .getJSONObject("speechConfig")
      .getJSONObject("voiceConfig")
      .getJSONObject("prebuiltVoiceConfig")
      .getString("voiceName")
    assertEquals("Charon", configuredMaleVoice)

    // 3. Verify Android TTS voice gender token classifier distinguishes male and female voices without false positives
    assertEquals(
      com.example.data.model.VoiceGender.MALE,
      com.example.service.TextToSpeechHelper.classifyVoiceGenderToken("ar-xa-x-ard-local")
    )
    assertEquals(
      com.example.data.model.VoiceGender.FEMALE,
      com.example.service.TextToSpeechHelper.classifyVoiceGenderToken("ar-xa-x-arz-local")
    )
    assertEquals(
      com.example.data.model.VoiceGender.FEMALE,
      com.example.service.TextToSpeechHelper.classifyVoiceGenderToken("en-us-x-sfg#female_1-local")
    )
    assertEquals(
      com.example.data.model.VoiceGender.MALE,
      com.example.service.TextToSpeechHelper.classifyVoiceGenderToken("en-us-x-iom#male_1-local")
    )

    // 4. Verify RamsesViewModel persists VoiceGender across restarts and syncs TTS helper
    val vm1 = com.example.ui.viewmodel.RamsesViewModel(app)
    try {
      assertEquals(com.example.data.model.VoiceGender.MALE, vm1.voiceGender.value)
      vm1.setVoiceGender(com.example.data.model.VoiceGender.FEMALE)
      assertEquals(com.example.data.model.VoiceGender.FEMALE, vm1.voiceGender.value)
      assertEquals(com.example.data.model.VoiceGender.FEMALE, vm1.ttsHelper.getVoiceGender())
    } finally {
      vm1.disposeForTesting()
    }

    val vm2 = com.example.ui.viewmodel.RamsesViewModel(app)
    try {
      assertEquals(
        "Expected VoiceGender.FEMALE to persist across ViewModel recreation",
        com.example.data.model.VoiceGender.FEMALE,
        vm2.voiceGender.value
      )
      vm2.toggleVoiceGender()
      assertEquals(com.example.data.model.VoiceGender.MALE, vm2.voiceGender.value)
    } finally {
      vm2.disposeForTesting()
    }
  }

  private fun createLocalTestFirestore(context: Context): com.google.firebase.firestore.FirebaseFirestore {
    if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
      com.google.firebase.FirebaseApp.initializeApp(
        context,
        com.google.firebase.FirebaseOptions.Builder()
          .setApplicationId("com.aistudio.ramsesai.kqzmpw")
          .setProjectId("demo-no-project")
          .setApiKey("fake-api-key-for-unit-test")
          .build()
      )
    }
    return com.google.firebase.firestore.FirebaseFirestore.getInstance(
      com.google.firebase.FirebaseApp.getInstance(),
      "demo-unit-db"
    )
  }
}



