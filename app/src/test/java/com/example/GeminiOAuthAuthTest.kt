package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.GeminiApiClient
import com.example.data.model.AppLanguage
import com.example.firebase.FirebaseAuthManager
import com.example.ui.viewmodel.RamsesViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiOAuthAuthTest {

    @Test
    fun `FirebaseAuthManager disables generative-language OAuth scope so guests use own AI Studio key`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setProjectId("test-project-oauth")
                    .setApplicationId("1:123456789:android:abcdef123456")
                    .setApiKey("test-firebase-config-key")
                    .build()
            )
        }
        val manager = FirebaseAuthManager.getInstance(app)
        assertNull(manager.oauthAccessToken.value)
    }

    @Test
    fun `GeminiApiClient stream sends x-goog-api-key header and never Authorization Bearer or query key`() = runBlocking {
        val personalApiKey = "AIzaSyTestPersonalGuestApiKey1234567890"
        val capturedAuth = AtomicReference<String?>("UNSET")
        val capturedXGoogKey = AtomicReference<String?>(null)
        val capturedQueryKey = AtomicReference<String?>("UNSET")
        val capturedHost = AtomicReference<String?>(null)

        val ssePayload = """
            data: {"candidates":[{"content":{"parts":[{"text":"Hello from personal user quota!"}]}}]}
            
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedAuth.set(req.header("Authorization"))
                capturedXGoogKey.set(req.header("x-goog-api-key"))
                capturedQueryKey.set(req.url.queryParameter("key"))
                capturedHost.set(req.url.host)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ssePayload.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            }
            .build()

        val client = GeminiApiClient(okHttpClient = mockClient)
        val result = client.streamRamsesResponse(
            prompt = "Hello",
            history = emptyList(),
            enableSearchGrounding = false,
            customApiKey = personalApiKey,
            appLanguage = AppLanguage.ENGLISH,
            onChunk = {}
        )

        assertFalse(result.isError)
        assertTrue(result.text.contains("Hello from personal user quota!"))
        assertEquals("generativelanguage.googleapis.com", capturedHost.get())
        assertEquals(personalApiKey, capturedXGoogKey.get())
        assertNull("Authorization Bearer must NOT be sent with AI Studio key", capturedAuth.get())
        assertNull("URL ?key query param must NEVER be sent", capturedQueryKey.get())
    }

    @Test
    fun `GeminiApiClient HTTP 401 invokes onUnauthorized and redacts echoed key`() = runBlocking {
        val secretKey = "AIzaSySecretKeyShouldBeRedacted123456"
        val unauthorizedCalled = AtomicBoolean(false)

        val errorJson = """
            {
              "error": {
                "code": 401,
                "message": "Request had invalid API key $secretKey",
                "status": "UNAUTHENTICATED"
              }
            }
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body(errorJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = GeminiApiClient(okHttpClient = mockClient)
        val result = client.streamRamsesResponse(
            prompt = "Check expiry",
            history = emptyList(),
            enableSearchGrounding = false,
            customApiKey = secretKey,
            appLanguage = AppLanguage.ENGLISH,
            onUnauthorized = { unauthorizedCalled.set(true) },
            onChunk = {}
        )

        assertTrue(result.isError)
        assertTrue("onUnauthorized must be triggered on HTTP 401", unauthorizedCalled.get())
        assertFalse("Personal API key must never appear in user error text", result.text.contains(secretKey))
        assertTrue(result.text.contains("aistudio.google.com/apikey", ignoreCase = true) || result.text.contains("API key", ignoreCase = true))
    }

    @Test
    fun `RamsesViewModel extracts, encrypts, and clears personal Google AI Studio API key`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setProjectId("test-project-oauth")
                    .setApplicationId("1:123456789:android:abcdef123456")
                    .setApiKey("test-firebase-config-key")
                    .build()
            )
        }
        val prefs = app.getSharedPreferences("ramses_ai_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("custom_gemini_key").remove("custom_gemini_key_enc").apply()

        val vm = RamsesViewModel(app)
        try {
            assertEquals("", vm.customGeminiApiKey.value)
            val saved = vm.saveCustomGeminiApiKey("My key is AIzaSyGuestPersonalKey1234567890ABCDEF thanks!")
            assertTrue("Should extract and save AIza key from clipboard text", saved)
            assertEquals("AIzaSyGuestPersonalKey1234567890ABCDEF", vm.customGeminiApiKey.value)

            vm.clearCustomGeminiApiKey()
            assertEquals("", vm.customGeminiApiKey.value)
        } finally {
            vm.ttsHelper.shutdown()
            vm.geminiLiveClient.stopSession()
        }
    }

    @Test
    fun `Context findActivity unwraps nested ContextWrapper and returns null for Application`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertNull(app.findActivity())

        val controller = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).create()
        try {
            val activity = controller.get()
            val nested = android.content.ContextWrapper(android.content.ContextWrapper(activity))
            assertEquals(activity, nested.findActivity())
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `FirebaseAuthManager resolveWebClientId resolves google-services default_web_client_id`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = FirebaseAuthManager.getInstance(app)
        val clientId = manager.resolveWebClientId(app)
        assertTrue(
            "Expected default_web_client_id from google-services.json, got '$clientId'",
            clientId.endsWith(".apps.googleusercontent.com")
        )
    }
}
