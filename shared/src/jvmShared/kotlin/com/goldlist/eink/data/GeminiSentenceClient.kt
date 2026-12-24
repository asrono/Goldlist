package com.goldlist.eink.data

import com.goldlist.eink.model.AiErrorCode
import com.goldlist.eink.model.AiGenerationOutcome
import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AiSentenceSuggestion
import com.goldlist.eink.model.AppLanguage
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GeminiSentenceClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun generateSuggestions(
        apiKey: String,
        tier: AiModelTier,
        query: String,
        nativeLanguage: String,
        targetLanguage: String,
        interests: List<String>,
        uiLanguage: AppLanguage
    ): AiGenerationOutcome {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return AiGenerationOutcome.Error(AiErrorCode.MISSING_API_KEY)
        }

        val prompt = buildPrompt(
            query = query.trim(),
            nativeLanguage = nativeLanguage.trim(),
            targetLanguage = targetLanguage.trim(),
            interests = interests,
            uiLanguage = uiLanguage
        )

        val primaryResult = callModel(cleanKey, tier.primaryModelId, prompt)
        if (primaryResult is AiGenerationOutcome.Error &&
            primaryResult.code == AiErrorCode.HTTP_ERROR &&
            primaryResult.detail.startsWith("404")
        ) {
            return callModel(cleanKey, tier.fallbackModelId, prompt)
        }
        return primaryResult
    }

    fun buildPrompt(
        query: String,
        nativeLanguage: String,
        targetLanguage: String,
        interests: List<String>,
        uiLanguage: AppLanguage
    ): String {
        val generalLabel = when (uiLanguage) {
            AppLanguage.NL -> "Algemeen"
            AppLanguage.DE -> "Allgemein"
            AppLanguage.EN -> "General"
        }
        val interestsInstruction = if (interests.isNotEmpty()) {
            """
Structure of the 8 suggestions (MUST follow this exact order):
- Items 1, 2, and 3: GENERAL everyday sentences (do NOT base these first 3 on the interests list; use "$generalLabel" as their "topic").
- Items 4, 5, 6, 7, and 8: INSPIRED BY the learner's personal interests below (pick varied interests across items 4–8 and put the chosen interest as "topic"):
  Interests: ${interests.joinToString(", ")}.
            """.trimIndent()
        } else {
            """
Structure of the 8 suggestions (MUST follow this exact order):
- Items 1, 2, and 3: GENERAL everyday sentences (use "$generalLabel" as their "topic").
- Items 4, 5, 6, 7, and 8: Varied, vivid real-life contexts with distinct short topic tags.
            """.trimIndent()
        }

        return """
You are a helpful language-learning assistant for the Goldlist Method.
The learner's native language is: $nativeLanguage
The language they are learning (target language) is: $targetLanguage
The learner entered this word or phrase fragment: "$query"
(It may be in $targetLanguage, in $nativeLanguage, or a partial phrase.)

Generate EXACTLY 8 distinct, natural, idiomatic example sentences in $targetLanguage along with accurate natural translations in $nativeLanguage.

$interestsInstruction

Strict guidelines:
- MAXIMUM 12 WORDS per sentence (both targetSentence and nativeSentence MUST be 12 words or fewer — never exceed 12 words!).
- Naturally use the requested word/phrase (or its most natural translation/inflection) in all 8 sentences.
- Make every sentence genuinely different in context and phrasing.
- Write the short "topic" label (1–2 words) in ${uiLanguage.nativeLabel}.

Return ONLY valid JSON matching this exact schema:
{
  "suggestions": [
    {
      "nativeSentence": "Natural sentence in $nativeLanguage (max 12 words)",
      "targetSentence": "Natural sentence in $targetLanguage (max 12 words)",
      "keywordNative": "Short key word/phrase in $nativeLanguage",
      "keywordTarget": "Matching key word/phrase in $targetLanguage",
      "topic": "Short 1-2 word topic tag"
    }
  ]
}
        """.trimIndent()
    }

    private fun callModel(
        apiKey: String,
        modelId: String,
        prompt: String
    ): AiGenerationOutcome {
        return try {
            val requestBodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseMimeType", "application/json")
                        put("temperature", 0.9)
                    }
                )
            }

            val request = Request.Builder()
                .url("$BASE_URL/$modelId:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(requestBodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val statusCode = response.code
                val bodyText = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    return when (statusCode) {
                        400, 401, 403 -> {
                            if (bodyText.contains("API_KEY", ignoreCase = true) || statusCode == 401 || statusCode == 403) {
                                AiGenerationOutcome.Error(AiErrorCode.UNAUTHORIZED, "$statusCode")
                            } else {
                                AiGenerationOutcome.Error(AiErrorCode.HTTP_ERROR, "$statusCode: ${extractApiError(bodyText)}")
                            }
                        }
                        429 -> AiGenerationOutcome.Error(AiErrorCode.RATE_LIMITED, "429")
                        else -> AiGenerationOutcome.Error(AiErrorCode.HTTP_ERROR, "$statusCode: ${extractApiError(bodyText)}")
                    }
                }

                val parsed = parseGeminiResponse(bodyText)
                if (parsed.isNotEmpty()) {
                    AiGenerationOutcome.Success(parsed.take(8), modelId)
                } else {
                    AiGenerationOutcome.Error(AiErrorCode.PARSE_FAILED)
                }
            }
        } catch (e: Exception) {
            AiGenerationOutcome.Error(AiErrorCode.NETWORK, e.message ?: "")
        }
    }

    fun parseGeminiResponse(rawApiResponse: String): List<AiSentenceSuggestion> {
        return try {
            val root = JSONObject(rawApiResponse)
            val candidates = root.optJSONArray("candidates") ?: return emptyList()
            if (candidates.length() == 0) return emptyList()
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return emptyList()
            val parts = content.optJSONArray("parts") ?: return emptyList()
            if (parts.length() == 0) return emptyList()

            val textBuilder = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (!part.optBoolean("thought", false)) {
                    val t = part.optString("text", "")
                    if (t.isNotBlank()) textBuilder.append(t)
                }
            }
            parseSuggestionsJson(textBuilder.toString())
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseSuggestionsJson(rawText: String): List<AiSentenceSuggestion> {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        if (cleaned.isEmpty()) return emptyList()

        return try {
            val arr: JSONArray = if (cleaned.startsWith("[")) {
                JSONArray(cleaned)
            } else {
                val obj = JSONObject(cleaned)
                obj.optJSONArray("suggestions")
                    ?: obj.optJSONArray("sentences")
                    ?: JSONArray()
            }

            val result = mutableListOf<AiSentenceSuggestion>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val nativeS = item.optString("nativeSentence", "").trim()
                val targetS = item.optString("targetSentence", "").trim()
                if (nativeS.isNotEmpty() && targetS.isNotEmpty()) {
                    result.add(
                        AiSentenceSuggestion(
                            nativeSentence = nativeS,
                            targetSentence = targetS,
                            keywordNative = item.optString("keywordNative", "").trim(),
                            keywordTarget = item.optString("keywordTarget", "").trim(),
                            topic = item.optString("topic", "").trim()
                        )
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractApiError(body: String): String {
        return try {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message", "")?.take(120) ?: ""
        } catch (_: Exception) {
            body.take(120)
        }
    }
}
