package com.yugentech.quill.aira.api

import com.yugentech.quill.aira.chat.quickChat.service.VisualizeResult
import com.yugentech.quill.aira.prompts.ChatHistoryMessage
import com.yugentech.quill.aira.util.AiraLog
import com.yugentech.quill.domain.ai.AiConfigProvider
import com.yugentech.quill.domain.ai.GeminiModelInfo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

class GeminiApiClient(
    private val httpClient: HttpClient,
    private val aiConfigProvider: AiConfigProvider
) {

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val IMAGE_TIMEOUT_MS = 120_000L

        private val SAFETY_SETTINGS = listOf(
            "HARM_CATEGORY_HARASSMENT",
            "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_SEXUALLY_EXPLICIT",
            "HARM_CATEGORY_DANGEROUS_CONTENT"
        ).map { category ->
            SafetySettingDto(category = category, threshold = "BLOCK_ONLY_HIGH")
        }

        private val BLOCK_REASONS = setOf(
            "SAFETY",
            "PROHIBITED_CONTENT",
            "BLOCKLIST",
            "SPII",
            "IMAGE_SAFETY",
            "IMAGE_PROHIBITED_CONTENT"
        )

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = false
        }
    }

    suspend fun generateText(
        model: String,
        contents: List<ChatHistoryMessage>,
        systemInstruction: String?,
        config: EndpointConfig,
        jsonOutput: Boolean = false
    ): String {
        val apiKey = requireApiKey()
        val requestBody = GenerateContentRequest(
            contents = contents.map { msg ->
                ContentDto(
                    role = msg.role,
                    parts = listOf(PartDto(text = msg.text))
                )
            },
            systemInstruction = systemInstruction?.takeIf { it.isNotBlank() }?.let {
                ContentDto(parts = listOf(PartDto(text = it)))
            },
            safetySettings = SAFETY_SETTINGS,
            generationConfig = GenerationConfigDto(
                maxOutputTokens = config.maxOutputTokens,
                thinkingConfig = buildThinkingConfig(model, config.thinkingLevel),
                responseMimeType = if (jsonOutput) "application/json" else null
            )
        )

        val response = executeGenerateContent(
            apiKey = apiKey,
            model = model,
            requestBody = requestBody,
            timeoutMs = null
        )

        val candidate = response.candidates?.firstOrNull()
        val finishReason = candidate?.finishReason.orEmpty()
        val blockReason = response.promptFeedback?.blockReason
            ?: finishReason.takeIf { it in BLOCK_REASONS }

        if (blockReason != null) {
            AiraLog.w("Gemini blocked the request: $blockReason")
            throw GeminiApiException.ContentBlocked(blockReason)
        }

        val text = candidate?.content?.parts
            ?.mapNotNull { it.text }
            ?.joinToString(separator = "")
            ?.trim()
            .orEmpty()

        if (text.isEmpty()) {
            if (finishReason == "MAX_TOKENS") {
                throw GeminiApiException.MaxTokensEmpty()
            }
            throw GeminiApiException.HttpError(
                statusCode = 200,
                detail = "No text content in Gemini response (${finishReason.ifBlank { "unknown" }})"
            )
        }

        return text
    }

    suspend fun generateImage(
        prompt: String,
        model: String = GeminiModels.IMAGE_MODEL
    ): VisualizeResult {
        val apiKey = requireApiKey()
        val requestBody = GenerateContentRequest(
            contents = listOf(
                ContentDto(
                    role = "user",
                    parts = listOf(PartDto(text = prompt))
                )
            ),
            safetySettings = SAFETY_SETTINGS,
            generationConfig = GenerationConfigDto(
                responseModalities = listOf("TEXT", "IMAGE"),
                imageConfig = ImageConfigDto(aspectRatio = "3:4")
            )
        )

        val response = executeGenerateContent(
            apiKey = apiKey,
            model = model,
            requestBody = requestBody,
            timeoutMs = IMAGE_TIMEOUT_MS
        )

        val candidate = response.candidates?.firstOrNull()
        val finishReason = candidate?.finishReason.orEmpty()
        val parts = candidate?.content?.parts.orEmpty()
        val imagePart = parts.firstOrNull { it.inlineData != null }?.inlineData

        if (imagePart != null && imagePart.data.isNotBlank()) {
            return VisualizeResult(
                imageBase64 = imagePart.data,
                mimeType = imagePart.mimeType.ifBlank { "image/png" }
            )
        }

        val blockReason = response.promptFeedback?.blockReason
            ?: finishReason.takeIf { it in BLOCK_REASONS }
        if (blockReason != null) {
            AiraLog.w("Gemini blocked image generation: $blockReason")
            throw GeminiApiException.ContentBlocked(blockReason)
        }

        throw GeminiApiException.NoVisualDetail()
    }

    suspend fun fetchAvailableModels(apiKey: String): List<GeminiModelInfo> {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw GeminiApiException.MissingApiKey()

        val httpResponse = try {
            httpClient.get("$BASE_URL/models") {
                header("x-goog-api-key", trimmedKey)
                parameter("pageSize", 100)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GeminiApiException.NetworkError(e)
        }

        val payload = parseOrThrowError(httpResponse)
        val decoded = runCatching {
            json.decodeFromString<ListModelsResponse>(payload)
        }.getOrElse { e ->
            throw GeminiApiException.HttpError(httpResponse.status.value, e.message)
        }

        return decoded.models.orEmpty()
            .filter { model ->
                val methods = model.supportedGenerationMethods.orEmpty()
                val id = model.name.removePrefix("models/")
                "generateContent" in methods &&
                    id.startsWith("gemini", ignoreCase = true) &&
                    !id.contains("embedding", ignoreCase = true)
            }
            .map { model ->
                val id = model.name.removePrefix("models/")
                GeminiModelInfo(
                    id = id,
                    displayName = model.displayName?.takeIf { it.isNotBlank() } ?: id,
                    description = model.description.orEmpty(),
                    inputTokenLimit = model.inputTokenLimit ?: 0,
                    outputTokenLimit = model.outputTokenLimit ?: 0
                )
            }
            .sortedWith(
                compareByDescending<GeminiModelInfo> { it.id.contains("flash", ignoreCase = true) }
                    .thenBy { it.id }
            )
    }

    private suspend fun requireApiKey(): String =
        aiConfigProvider.currentApiKey()?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw GeminiApiException.MissingApiKey()

    private suspend fun executeGenerateContent(
        apiKey: String,
        model: String,
        requestBody: GenerateContentRequest,
        timeoutMs: Long?
    ): GenerateContentResponse {
        val cleanModel = model.removePrefix("models/").trim()
        val httpResponse = try {
            httpClient.post("$BASE_URL/models/$cleanModel:generateContent") {
                header("x-goog-api-key", apiKey)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(requestBody))
                if (timeoutMs != null) {
                    timeout {
                        requestTimeoutMillis = timeoutMs
                        socketTimeoutMillis = timeoutMs
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GeminiApiException.NetworkError(e)
        }

        val rawBody = parseOrThrowError(httpResponse)
        return runCatching {
            json.decodeFromString<GenerateContentResponse>(rawBody)
        }.getOrElse { e ->
            throw GeminiApiException.HttpError(httpResponse.status.value, e.message)
        }
    }

    private suspend fun parseOrThrowError(httpResponse: HttpResponse): String {
        val statusCode = httpResponse.status.value
        val bodyText = runCatching { httpResponse.bodyAsText() }.getOrDefault("")

        if (statusCode in 200..299) {
            return bodyText
        }

        val apiMessage = runCatching {
            json.decodeFromString<GenerateContentResponse>(bodyText).error?.message
        }.getOrNull()

        when (httpResponse.status) {
            HttpStatusCode.Unauthorized,
            HttpStatusCode.Forbidden -> throw GeminiApiException.InvalidApiKey(statusCode, apiMessage)

            HttpStatusCode.TooManyRequests -> throw GeminiApiException.QuotaExceeded(apiMessage)

            HttpStatusCode.BadRequest -> {
                val msg = apiMessage.orEmpty()
                if (msg.contains("API key", ignoreCase = true) ||
                    msg.contains("API_KEY_INVALID", ignoreCase = true)
                ) {
                    throw GeminiApiException.InvalidApiKey(statusCode, apiMessage)
                }
                throw GeminiApiException.HttpError(statusCode, apiMessage)
            }

            else -> throw GeminiApiException.HttpError(statusCode, apiMessage)
        }
    }

    private fun buildThinkingConfig(model: String, level: ThinkingLevel): ThinkingConfigDto? {
        val lower = model.lowercase()
        return when {
            lower.contains("gemini-3") -> ThinkingConfigDto(thinkingLevel = level.apiValue)
            lower.contains("gemini-2.5") && !lower.contains("image") -> {
                val budget = level.budgetTokens
                // 2.5 Pro does not accept thinkingBudget = 0
                if (lower.contains("pro") && budget == 0) {
                    null
                } else {
                    budget?.let { ThinkingConfigDto(thinkingBudget = it) }
                }
            }
            else -> null
        }
    }
}
