package com.yugentech.quill.aira.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GenerateContentRequest(
    val contents: List<ContentDto>,
    @SerialName("system_instruction")
    val systemInstruction: ContentDto? = null,
    val safetySettings: List<SafetySettingDto>? = null,
    val generationConfig: GenerationConfigDto? = null
)

@Serializable
data class ContentDto(
    val role: String? = null,
    val parts: List<PartDto>
)

@Serializable
data class PartDto(
    val text: String? = null,
    val inlineData: InlineDataDto? = null
)

@Serializable
data class InlineDataDto(
    val mimeType: String,
    val data: String
)

@Serializable
data class SafetySettingDto(
    val category: String,
    val threshold: String
)

@Serializable
data class GenerationConfigDto(
    val maxOutputTokens: Int? = null,
    val thinkingConfig: ThinkingConfigDto? = null,
    val responseMimeType: String? = null,
    val responseModalities: List<String>? = null,
    val imageConfig: ImageConfigDto? = null
)

@Serializable
data class ThinkingConfigDto(
    val thinkingLevel: String? = null,
    val thinkingBudget: Int? = null
)

@Serializable
data class ImageConfigDto(
    val aspectRatio: String
)

@Serializable
data class GenerateContentResponse(
    val candidates: List<CandidateDto>? = null,
    val promptFeedback: PromptFeedbackDto? = null,
    val error: GeminiErrorBody? = null
)

@Serializable
data class CandidateDto(
    val content: ContentDto? = null,
    val finishReason: String? = null
)

@Serializable
data class PromptFeedbackDto(
    val blockReason: String? = null
)

@Serializable
data class GeminiErrorBody(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null
)

@Serializable
data class ListModelsResponse(
    val models: List<RemoteModelDto>? = null,
    val nextPageToken: String? = null
)

@Serializable
data class RemoteModelDto(
    val name: String,
    val displayName: String? = null,
    val description: String? = null,
    val inputTokenLimit: Int? = null,
    val outputTokenLimit: Int? = null,
    val supportedGenerationMethods: List<String>? = null
)
