package com.localbuzz.app.data.datasource.businessdiscovery.gemini

import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Wire shapes for the plain Gemini Developer API REST endpoint
 * (`generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`),
 * shared by [GeminiGroundedBusinessSearchProvider] (with `tools`/grounding)
 * and [GeminiBusinessExtractionProvider] (pure JSON-out, no grounding) —
 * mirrors the two `fetch` bodies in `geminiGroundedBusinessSearchProvider.ts`
 * / `geminiBusinessExtractionProvider.ts` field-for-field. Also shared by
 * the event-discovery Gemini providers (`data/datasource/eventdiscovery/gemini/`),
 * which reuse these same request/response DTOs and [executeWithRetry].
 */

/** Response payloads carry fields not modeled here (e.g. `thoughtSignature`
 * on "thinking" models) -- ignore rather than fail decoding the whole call. */
internal val GEMINI_JSON = Json { ignoreUnknownKeys = true }

/**
 * Runs [request], retrying once on a timeout/network [IOException] or a
 * `429`/`5xx` response -- Gemini's grounded-search latency is occasionally
 * well past a normal request even though the *typical* call finishes in a
 * few seconds, so a single retry turns most of those transient failures
 * into a success instead of surfacing as "no results found" to the user.
 * Never retries a non-retryable 4xx (bad request, auth, etc.) -- that's a
 * real error the caller should see immediately, not spend another 45s on.
 */
internal suspend fun OkHttpClient.executeWithRetry(request: Request, tag: String, maxAttempts: Int = 2): Response {
    var lastError: IOException? = null
    repeat(maxAttempts) { attempt ->
        try {
            val response = newCall(request).execute()
            val retryableStatus = response.code == 429 || response.code in 500..599
            if (!retryableStatus || attempt == maxAttempts - 1) return response
            Log.w(tag, "executeWithRetry: HTTP ${response.code}, retrying (attempt ${attempt + 1}/$maxAttempts)")
            response.close()
        } catch (error: IOException) {
            lastError = error
            if (attempt == maxAttempts - 1) throw error
            Log.w(tag, "executeWithRetry: ${error.javaClass.simpleName}, retrying (attempt ${attempt + 1}/$maxAttempts)")
        }
        delay(RETRY_BACKOFF_MS)
    }
    throw lastError ?: IOException("executeWithRetry: exhausted attempts")
}

private const val RETRY_BACKOFF_MS = 500L

@Serializable
internal data class GeminiPart(val text: String)

@Serializable
internal data class GeminiContent(val parts: List<GeminiPart>)

/** Serializes to exactly `{"google_search": {}}` — the built-in grounding tool, no parameters. */
@Serializable
internal class GeminiGoogleSearchTool

@Serializable
internal data class GeminiTool(@SerialName("google_search") val googleSearch: GeminiGoogleSearchTool = GeminiGoogleSearchTool())

@Serializable
internal data class GeminiGenerationConfig(
    val temperature: Double = 0.0,
    val responseMimeType: String? = null,
)

@Serializable
internal data class GeminiGenerateContentRequest(
    val contents: List<GeminiContent>,
    val tools: List<GeminiTool>? = null,
    val generationConfig: GeminiGenerationConfig,
)

@Serializable
internal data class GeminiResponsePart(val text: String? = null)

@Serializable
internal data class GeminiResponseContent(val parts: List<GeminiResponsePart>? = null)

@Serializable
internal data class GeminiWebChunk(val uri: String? = null, val title: String? = null)

@Serializable
internal data class GeminiGroundingChunk(val web: GeminiWebChunk? = null)

@Serializable
internal data class GeminiGroundingMetadata(val groundingChunks: List<GeminiGroundingChunk>? = null)

@Serializable
internal data class GeminiCandidate(
    val content: GeminiResponseContent? = null,
    val groundingMetadata: GeminiGroundingMetadata? = null,
)

@Serializable
internal data class GeminiGenerateContentResponse(val candidates: List<GeminiCandidate>? = null)

@Serializable
internal data class RawOpeningIntervalDto(val opensAt: String, val closesAt: String)

@Serializable
internal data class RawDayHoursDto(val closed: Boolean = true, val intervals: List<RawOpeningIntervalDto> = emptyList())

/** [weekly] only ever carries the days the source text actually stated -- see [com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessHours]'s doc comment for why a missing day isn't the same as a closed one. */
@Serializable
internal data class RawBusinessHoursDto(val weekly: Map<String, RawDayHoursDto> = emptyMap())

/** The permissive shape asked of Gemini's structured-extraction step — decoded strictly; any single malformed item invalidates the whole batch, matching `RawExtractedBusinessListSchema.safeParse`'s all-or-nothing behavior server-side. */
@Serializable
internal data class RawExtractedBusinessDto(
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val phone: String? = null,
    val email: String? = null,
    val websiteUrl: String? = null,
    val sourceUrl: String,
    val sourceName: String,
    val confidence: Double,
    val permanentlyClosed: Boolean? = null,
    val hours: RawBusinessHoursDto? = null,
)
