package com.example.data.api

import android.util.Base64
import com.example.security.SecureKeyStoreHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubPublishResult(
    val isSuccess: Boolean,
    val message: String,
    val htmlUrl: String = ""
)

/**
 * Real HTTPS GitHub REST API client for in-app issue filing, Kotlin patch commits,
 * and triggering GitHub Actions CI workflows to build & publish updated APKs.
 */
class GitHubSelfDevClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun pushPatchAndOptionallyTriggerBuild(
        ownerRepo: String,
        branch: String,
        workflowFile: String,
        githubToken: String,
        issuesText: String,
        patchContent: String,
        diagnosisSummary: String,
        triggerWorkflowBuild: Boolean,
        isArabic: Boolean
    ): GitHubPublishResult = withContext(Dispatchers.IO) {
        val cleanRepo = ownerRepo.trim().removePrefix("https://github.com/").trim('/')
        val token = githubToken.trim()
        if (!cleanRepo.contains("/") || cleanRepo.split("/").size != 2) {
            return@withContext GitHubPublishResult(
                isSuccess = false,
                message = if (isArabic) {
                    "صيغة المستودع غير صحيحة. استخدم: username/repo"
                } else {
                    "Invalid repository format. Use: owner/repo"
                }
            )
        }
        if (token.isBlank()) {
            return@withContext GitHubPublishResult(
                isSuccess = false,
                message = if (isArabic) {
                    "أدخل GitHub Personal Access Token أولاً لإرسال التعديلات وتشغيل البناء."
                } else {
                    "Enter a GitHub Personal Access Token first to push patches and trigger builds."
                }
            )
        }

        val cleanBranch = branch.trim().ifBlank { "main" }
        val cleanWorkflow = workflowFile.trim().ifBlank { "android.yml" }
        val timestamp = System.currentTimeMillis()
        val patchFilePath = "dev_patches/ramses_ai_patch_$timestamp.md"
        val fileMarkdown = buildString {
            appendLine("# In-App AI Self-Dev Patch ($timestamp)")
            appendLine()
            appendLine("## User Reported Issues / Requirements")
            appendLine(issuesText.trim())
            appendLine()
            appendLine("## Gemini Diagnosis & Plan")
            appendLine(diagnosisSummary.trim())
            appendLine()
            appendLine("## Proposed Kotlin / Compose Code Changes")
            appendLine(patchContent.trim())
        }

        try {
            // 1. Commit generated patch file via GitHub Contents API
            val commitBody = JSONObject().apply {
                put("message", "feat(self-dev): apply in-app Gemini patch #$timestamp")
                put("content", Base64.encodeToString(fileMarkdown.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                put("branch", cleanBranch)
            }.toString()

            val commitReq = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/contents/$patchFilePath")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Accept", "application/vnd.github+json")
                .addHeader("X-GitHub-Api-Version", "2022-11-28")
                .put(commitBody.toRequestBody(jsonMediaType))
                .build()

            var committedUrl = "https://github.com/$cleanRepo/blob/$cleanBranch/$patchFilePath"
            var commitSucceeded = false
            client.newCall(commitReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    commitSucceeded = true
                    val html = runCatching {
                        JSONObject(raw).optJSONObject("content")?.optString("html_url").orEmpty()
                    }.getOrDefault("")
                    if (html.isNotBlank()) committedUrl = html
                } else {
                    val errMsg = runCatching { JSONObject(raw).optString("message") }
                        .getOrDefault("HTTP ${resp.code}")
                    // Fall back to creating an Issue if Contents write scope isn't present
                    val issueBody = JSONObject().apply {
                        put("title", "AI Self-Dev Patch Request #$timestamp")
                        put("body", fileMarkdown)
                        put("labels", JSONArray().put("ai-self-dev"))
                    }.toString()
                    val issueReq = Request.Builder()
                        .url("https://api.github.com/repos/$cleanRepo/issues")
                        .addHeader("Authorization", "Bearer $token")
                        .addHeader("Accept", "application/vnd.github+json")
                        .post(issueBody.toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(issueReq).execute().use { issueResp ->
                        val issueRaw = issueResp.body?.string().orEmpty()
                        if (!issueResp.isSuccessful) {
                            return@withContext GitHubPublishResult(
                                isSuccess = false,
                                message = SecureKeyStoreHelper.redactSecret(
                                    if (isArabic) "فشل الاتصال بـ GitHub: $errMsg" else "GitHub push failed: $errMsg",
                                    token
                                )
                            )
                        }
                        committedUrl = runCatching { JSONObject(issueRaw).optString("html_url") }
                            .getOrDefault("https://github.com/$cleanRepo/issues")
                    }
                }
            }

            // 2. Optionally trigger GitHub Actions workflow_dispatch to build/publish updated APK
            var buildNote = ""
            if (triggerWorkflowBuild) {
                val dispatchBody = JSONObject().apply {
                    put("ref", cleanBranch)
                }.toString()
                val dispatchReq = Request.Builder()
                    .url("https://api.github.com/repos/$cleanRepo/actions/workflows/$cleanWorkflow/dispatches")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Accept", "application/vnd.github+json")
                    .post(dispatchBody.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(dispatchReq).execute().use { wfResp ->
                    if (wfResp.isSuccessful) {
                        committedUrl = "https://github.com/$cleanRepo/actions"
                        buildNote = if (isArabic) {
                            " وتشغيل مسار بناء APK عبر GitHub Actions بنجاح."
                        } else {
                            " and dispatched the GitHub Actions APK build workflow."
                        }
                    } else {
                        buildNote = if (isArabic) {
                            " (تم رفع التعديل، وتعذر تشغيل الـ Workflow تلقائياً: HTTP ${wfResp.code} — تأكد من اسم ملف $cleanWorkflow)"
                        } else {
                            " (Patch uploaded, workflow dispatch returned HTTP ${wfResp.code} — verify $cleanWorkflow)"
                        }
                    }
                }
            }

            val baseMsg = if (commitSucceeded) {
                if (isArabic) "تم رفع ملف التعديل البرمجي ($patchFilePath) إلى $cleanRepo" else "Committed patch ($patchFilePath) to $cleanRepo"
            } else {
                if (isArabic) "تم فتح GitHub Issue بالتعديل الكامل في $cleanRepo" else "Created GitHub Issue with full patch in $cleanRepo"
            }
            GitHubPublishResult(
                isSuccess = true,
                message = baseMsg + buildNote,
                htmlUrl = committedUrl
            )
        } catch (e: Exception) {
            GitHubPublishResult(
                isSuccess = false,
                message = SecureKeyStoreHelper.redactSecret(
                    if (isArabic) "تعذر النشر على GitHub: ${e.localizedMessage ?: "خطأ شبكة"}"
                    else "GitHub publish error: ${e.localizedMessage ?: "Network error"}",
                    token
                )
            )
        }
    }
}
