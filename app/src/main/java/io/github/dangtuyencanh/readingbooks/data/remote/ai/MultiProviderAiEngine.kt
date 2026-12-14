package io.github.dangtuyencanh.readingbooks.data.remote.ai

import io.github.dangtuyencanh.readingbooks.domain.model.AiConfig
import io.github.dangtuyencanh.readingbooks.domain.model.AiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-provider generative AI client supporting OpenRouter, Gemini, OpenAI, Groq, and Custom OpenAI-compatible endpoints.
 * Enforces HTTPS whenever sending API keys to non-loopback hosts and strips credentials from error messages.
 */
@Singleton
class MultiProviderAiEngine @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun generate(
        config: AiConfig,
        systemPrompt: String?,
        userPrompt: String,
        temperature: Double = 0.3
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = config.effectiveBaseUrl
        validateEndpointSecurity(baseUrl, config.apiKey)

        when (config.provider) {
            AiProvider.GEMINI -> callGemini(config, baseUrl, systemPrompt, userPrompt, temperature)
            else -> callOpenAiCompatible(config, baseUrl, systemPrompt, userPrompt, temperature)
        }
    }

    suspend fun testConnection(config: AiConfig): String {
        return generate(
            config = config,
            systemPrompt = "You are a connectivity test assistant.",
            userPrompt = "Reply with only: OK",
            temperature = 0.0
        )
    }

    private fun validateEndpointSecurity(rawUrl: String, apiKey: String) {
        val parsed = rawUrl.toHttpUrlOrNull()
            ?: throw IOException("Invalid AI endpoint URL")
        val host = parsed.host.lowercase()
        val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
        if (!parsed.isHttps && !isLoopback) {
            throw IOException("Insecure HTTP endpoint blocked. Use HTTPS (or localhost for local LLM).")
        }
        if (apiKey.isBlank() && !isLoopback) {
            throw IOException("API Key is required for ${parsed.host}")
        }
    }

    private fun callOpenAiCompatible(
        config: AiConfig,
        endpointUrl: String,
        systemPrompt: String?,
        userPrompt: String,
        temperature: Double
    ): String {
        val bodyJson = buildJsonObject {
            put("model", config.effectiveModel)
            put("temperature", temperature)
            put("messages", buildJsonArray {
                if (!systemPrompt.isNullOrBlank()) {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                }
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }

        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .header("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))

        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey}")
        }
        if (config.provider == AiProvider.OPENROUTER) {
            reqBuilder.header("HTTP-Referer", "https://readingbooks.local")
            reqBuilder.header("X-Title", "ReadingBooks")
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw IOException(extractSafeError(response.code, raw, config.apiKey))
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val choices = root["choices"] as? JsonArray
            val firstChoice = choices?.firstOrNull()?.jsonObject
            val content = firstChoice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                ?: throw IOException("Empty AI response")
            return content.trim()
        }
    }

    private fun callGemini(
        config: AiConfig,
        baseUrl: String,
        systemPrompt: String?,
        userPrompt: String,
        temperature: Double
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        val url = if (cleanBase.contains(":generateContent")) {
            cleanBase
        } else {
            "$cleanBase/models/${config.effectiveModel}:generateContent"
        }

        val bodyJson = buildJsonObject {
            if (!systemPrompt.isNullOrBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", systemPrompt) })
                    })
                })
            }
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", userPrompt) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", temperature)
            })
        }

        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", config.apiKey)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw IOException(extractSafeError(response.code, raw, config.apiKey))
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val candidates = root["candidates"]?.jsonArray
            val parts = candidates?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
            val text = parts?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.trim()
            if (text.isNullOrEmpty()) throw IOException("Empty Gemini response")
            return text
        }
    }

    private fun extractSafeError(httpCode: Int, rawBody: String, secretKey: String): String {
        val extracted = runCatching {
            val obj = json.parseToJsonElement(rawBody).jsonObject
            val errObj = obj["error"]
            when (errObj) {
                is JsonObject -> errObj["message"]?.jsonPrimitive?.contentOrNull
                is JsonPrimitive -> errObj.contentOrNull
                else -> null
            }
        }.getOrNull()
        val msg = (extracted ?: "AI request failed (HTTP $httpCode)").take(240)
        return if (secretKey.length >= 6) msg.replace(secretKey, "***") else msg
    }
}
