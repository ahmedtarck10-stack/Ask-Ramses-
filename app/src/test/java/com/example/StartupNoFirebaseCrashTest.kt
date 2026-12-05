package com.example

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatSession
import com.example.data.repository.FirestoreChatRepository
import com.example.data.repository.FirestoreRagRepository
import com.example.firebase.FirebaseAuthManager
import com.example.firebase.configureAppCheck
import com.example.firebase.ensureFirebaseInitialized
import com.example.ui.viewmodel.RamsesViewModel
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupNoFirebaseCrashTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `passthrough build without google_app_id initializes AppCheck Auth Chat and RAG safely offline`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val wrappedResources = object : Resources(
            app.resources.assets,
            app.resources.displayMetrics,
            app.resources.configuration
        ) {
            override fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int {
                if (name == "google_app_id" || name == "default_web_client_id") {
                    return 0
                }
                return super.getIdentifier(name, defType, defPackage)
            }
        }
        val passthroughContext = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getResources(): Resources = wrappedResources
        }

        val existingDefaultOptions = FirebaseApp.getApps(app)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?.options
        try {
            FirebaseAuthManager.resetForTesting()
            FirebaseApp.clearInstancesForTest()

            assertFalse(
                "Expected ensureFirebaseInitialized to return false when google_app_id is absent",
                ensureFirebaseInitialized(passthroughContext)
            )
            configureAppCheck(passthroughContext, null)

            // FirestoreRagRepository constructed directly with Context must NOT crash when Firebase is absent
            val ragRepo = FirestoreRagRepository(passthroughContext)
            ragRepo.warmUpLocalIndexes()
            val bundled = ragRepo.loadAllLocalAndCalibratedBundles()
            assertTrue("Expected offline bundled 5 books to load without Firebase", bundled.size >= 5)

            val passages = ragRepo.retrieveRelevantPassages("معبد أبو سمبل رمسيس")
            assertTrue("Expected offline RAG retrieval to return passages without Firebase", passages.isNotEmpty())
            assertTrue(ragRepo.observeAccessibleBooks().first().isEmpty())
            assertTrue(ragRepo.getSharedBooks().isFailure)

            // Offline FirestoreChatRepository(db = null) must degrade gracefully to no-op
            val offlineChatRepo = FirestoreChatRepository(null)
            val dummySession = ChatSession(id = "offline_s1", title = "Offline")
            val dummyMsg = ChatMessageEntity(
                id = "offline_m1",
                sessionId = "offline_s1",
                sender = "USER",
                text = "مرحبا رمسيس"
            )
            offlineChatRepo.saveSession(dummySession, "u1")
            offlineChatRepo.saveMessage(dummyMsg, "u1")
            assertEquals(emptyList<ChatSession>(), offlineChatRepo.fetchAllSessions("u1"))
            assertEquals(emptyList<ChatMessageEntity>(), offlineChatRepo.fetchSessionMessages("u1", "offline_s1"))

            // FirebaseAuthManager constructed directly without Firebase must not crash on init or signOut
            val authMgr = FirebaseAuthManager(passthroughContext)
            assertEquals(null, authMgr.currentUser.value)
            authMgr.signOut()
        } finally {
            FirebaseAuthManager.resetForTesting()
            FirebaseApp.clearInstancesForTest()
            if (existingDefaultOptions != null) {
                runCatching { FirebaseApp.initializeApp(app, existingDefaultOptions) }
            } else {
                ensureFirebaseInitialized(app)
            }
        }
    }

    @Test
    fun `MainActivity and RamsesViewModel startup completes without uncaught background exceptions`() {
        val uncaughtErrors = CopyOnWriteArrayList<Throwable>()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            uncaughtErrors.add(throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }

        try {
            composeTestRule.waitForIdle()
            val vm = composeTestRule.activity.run {
                androidx.lifecycle.ViewModelProvider(this)[RamsesViewModel::class.java]
            }

            val deadlineNs = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15)
            while (vm.cloudRagBooks.value.isEmpty() && System.nanoTime() < deadlineNs) {
                Thread.sleep(25)
                composeTestRule.waitForIdle()
            }

            composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
            assertTrue(
                "Expected bundled RAG books to warm up cleanly on startup",
                vm.cloudRagBooks.value.size >= 5
            )
            assertTrue(
                "Expected zero uncaught startup exceptions, got: ${uncaughtErrors.map { it.stackTraceToString() }}",
                uncaughtErrors.isEmpty()
            )
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        }
    }
}
