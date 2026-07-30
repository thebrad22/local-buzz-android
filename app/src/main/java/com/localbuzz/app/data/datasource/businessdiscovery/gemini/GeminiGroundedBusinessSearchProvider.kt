package com.localbuzz.app.data.datasource.businessdiscovery.gemini

import android.util.Log
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.di.GeminiApiKey
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject

/**
 * Real [GroundedBusinessSearchProvider] — a plain REST call to the Gemini
 * `generateContent` endpoint with the built-in Google Search grounding tool
 * enabled. Direct port of `functions/src/services/businessDiscovery/geminiGroundedBusinessSearchProvider.ts`,
 * called from the Android app instead of a Cloud Function (see
 * `ExternalBusinessDiscoveryRepositoryImpl`'s doc comment for why).
 *
 * Never throws: any failure (missing key, network, non-2xx, no grounding
 * chunks) resolves to `null`, which the repository turns into an honest
 * `SERVICE_NOT_CONFIGURED`/empty response — never a fabricated result.
 */
class GeminiGroundedBusinessSearchProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    @GeminiApiKey private val apiKey: String,
    private val dispatcherProvider: DispatcherProvider,
) : GroundedBusinessSearchProvider {

    override val isConfigured: Boolean get() = apiKey.isNotBlank()

    override suspend fun search(request: BusinessDiscoverySearchRequest): GroundedBusinessSearchResult? {
        if (apiKey.isBlank()) return null

        return withContext(dispatcherProvider.io) {
            runCatching {
                val body = Json.encodeToString(
                    GeminiGenerateContentRequest.serializer(),
                    GeminiGenerateContentRequest(
                        contents = listOf(GeminiContent(parts = listOf(GeminiPart(buildSearchPrompt(request))))),
                        tools = listOf(GeminiTool()),
                        generationConfig = GeminiGenerationConfig(temperature = 0.0),
                    ),
                )
                val httpRequest = Request.Builder()
                    .url("$GEMINI_ENDPOINT_BASE/$GEMINI_MODEL:generateContent?key=$apiKey")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.executeWithRetry(httpRequest, TAG).use { response ->
                    val responseBody = response.body?.string()
                    if (!response.isSuccessful) {
                        Log.w(TAG, "search: HTTP ${response.code} — $responseBody")
                        return@runCatching null
                    }
                    val payload = GEMINI_JSON.decodeFromString(
                        GeminiGenerateContentResponse.serializer(),
                        responseBody ?: run {
                            Log.w(TAG, "search: empty response body")
                            return@runCatching null
                        },
                    )
                    val candidate = payload.candidates?.firstOrNull()
                    val groundedText = candidate?.content?.parts
                        ?.mapNotNull { it.text }
                        ?.joinToString("\n")
                        ?.takeIf { it.isNotBlank() }
                        ?: run {
                            Log.w(TAG, "search: no text in response — $responseBody")
                            return@runCatching null
                        }
                    val sources = candidate.groundingMetadata?.groundingChunks
                        .orEmpty()
                        .mapNotNull { it.web?.uri?.let { uri -> GroundedSource(uri, it.web.title ?: uri) } }
                    if (sources.isEmpty()) {
                        Log.w(TAG, "search: no grounding sources — $responseBody")
                        return@runCatching null
                    }

                    Log.d(TAG, "search: ok, ${sources.size} sources")
                    GroundedBusinessSearchResult(groundedText, sources)
                }
            }.onFailure { Log.e(TAG, "search: exception", it) }.getOrNull()
        }
    }

    private companion object {
        const val TAG = "GeminiBusinessSearch"
        const val GEMINI_MODEL = "gemini-flash-latest"
        const val GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()

        fun buildSearchPrompt(request: BusinessDiscoverySearchRequest): String {
            val filters = buildList {
                if (request.categories.isNotEmpty()) add("Categories of interest: ${request.categories.joinToString(", ")}.")
                add("Search radius: about ${request.radiusMiles} miles from the destination.")
            }
            return buildList {
                add("Find real, currently operating local COMMERCIAL businesses in or near \"${request.destinationLabel}\" -- the kind a visitor would browse for shopping, dining, or entertainment (restaurants, cafes, retail shops, bars/nightlife, salons and other services, gyms, galleries, outdoor outfitters, hotels/lodging, etc.).")
                addAll(filters)
                add("Only include businesses you can find on an official business website, a mapping/directory service, or a local chamber of commerce/tourism site.")
                add("Do not include businesses you cannot find a specific source for. Do not guess names, addresses, phone numbers, or websites. Exclude any business you find explicitly marked as permanently closed.")
                add("Exclude anything that isn't ordinary commerce: hospitals, clinics, and other medical/healthcare facilities; government offices and agencies; schools, colleges, and universities; churches and other places of worship; and non-profit or civic organizations.")
            }.joinToString("\n")
        }
    }
}
