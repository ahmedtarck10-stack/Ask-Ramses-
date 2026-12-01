package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Runtime self-development configuration tunable via Gemini tokens inside the app.
 * Applied immediately without dynamic code loading (Play-Policy compliant).
 */
data class AppSelfDevConfig(
    val customSystemPromptAppend: String = "",
    val deepResearchBookWeightPercent: Int = 85,
    val deepResearchMaxChunks: Int = 24,
    val responseTemperature: Float = 0.72f,
    val geminiBlueIntensity: Float = 0.85f,
    val glassOpacityBoost: Float = 0.14f,
    val customQuickPromptsAr: List<String> = emptyList(),
    val customQuickPromptsEn: List<String> = emptyList(),
    val githubOwnerRepo: String = "",
    val githubBranch: String = "main",
    val githubWorkflowFile: String = "android.yml",
    val lastDevLogSummary: String = "",
    val appliedUpdatesCount: Int = 0
) {
    fun normalized(): AppSelfDevConfig = copy(
        deepResearchBookWeightPercent = deepResearchBookWeightPercent.coerceIn(50, 95),
        deepResearchMaxChunks = deepResearchMaxChunks.coerceIn(8, 32),
        responseTemperature = responseTemperature.coerceIn(0.15f, 1.0f),
        geminiBlueIntensity = geminiBlueIntensity.coerceIn(0.30f, 1.0f),
        glassOpacityBoost = glassOpacityBoost.coerceIn(0f, 0.35f),
        githubBranch = githubBranch.ifBlank { "main" },
        githubWorkflowFile = githubWorkflowFile.ifBlank { "android.yml" }
    )

    fun toJsonString(): String {
        val clean = normalized()
        return JSONObject().apply {
            put("customSystemPromptAppend", clean.customSystemPromptAppend)
            put("deepResearchBookWeightPercent", clean.deepResearchBookWeightPercent)
            put("deepResearchMaxChunks", clean.deepResearchMaxChunks)
            put("responseTemperature", clean.responseTemperature.toDouble())
            put("geminiBlueIntensity", clean.geminiBlueIntensity.toDouble())
            put("glassOpacityBoost", clean.glassOpacityBoost.toDouble())
            put("customQuickPromptsAr", JSONArray(clean.customQuickPromptsAr))
            put("customQuickPromptsEn", JSONArray(clean.customQuickPromptsEn))
            put("githubOwnerRepo", clean.githubOwnerRepo)
            put("githubBranch", clean.githubBranch)
            put("githubWorkflowFile", clean.githubWorkflowFile)
            put("lastDevLogSummary", clean.lastDevLogSummary)
            put("appliedUpdatesCount", clean.appliedUpdatesCount)
        }.toString()
    }

    companion object {
        fun fromJsonString(raw: String?): AppSelfDevConfig {
            if (raw.isNullOrBlank()) return AppSelfDevConfig()
            return try {
                val obj = JSONObject(raw)
                val arList = mutableListOf<String>()
                obj.optJSONArray("customQuickPromptsAr")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) arList.add(s)
                    }
                }
                val enList = mutableListOf<String>()
                obj.optJSONArray("customQuickPromptsEn")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) enList.add(s)
                    }
                }
                AppSelfDevConfig(
                    customSystemPromptAppend = obj.optString("customSystemPromptAppend", ""),
                    deepResearchBookWeightPercent = obj.optInt("deepResearchBookWeightPercent", 85),
                    deepResearchMaxChunks = obj.optInt("deepResearchMaxChunks", 24),
                    responseTemperature = obj.optDouble("responseTemperature", 0.72).toFloat(),
                    geminiBlueIntensity = obj.optDouble("geminiBlueIntensity", 0.85).toFloat(),
                    glassOpacityBoost = obj.optDouble("glassOpacityBoost", 0.14).toFloat(),
                    customQuickPromptsAr = arList,
                    customQuickPromptsEn = enList,
                    githubOwnerRepo = obj.optString("githubOwnerRepo", ""),
                    githubBranch = obj.optString("githubBranch", "main"),
                    githubWorkflowFile = obj.optString("githubWorkflowFile", "android.yml"),
                    lastDevLogSummary = obj.optString("lastDevLogSummary", ""),
                    appliedUpdatesCount = obj.optInt("appliedUpdatesCount", 0)
                ).normalized()
            } catch (_: Exception) {
                AppSelfDevConfig()
            }
        }
    }
}

data class SelfDevAnalysisResult(
    val diagnosisSummary: String,
    val suggestedConfig: AppSelfDevConfig?,
    val kotlinCodePatch: String,
    val targetFiles: List<String>,
    val rawResponseText: String
)

sealed class DevStudioStatus {
    data object Idle : DevStudioStatus()
    data class Analyzing(val message: String) : DevStudioStatus()
    data class Ready(val result: SelfDevAnalysisResult) : DevStudioStatus()
    data class Publishing(val message: String) : DevStudioStatus()
    data class Published(val message: String, val htmlUrl: String) : DevStudioStatus()
    data class Error(val message: String) : DevStudioStatus()
}
