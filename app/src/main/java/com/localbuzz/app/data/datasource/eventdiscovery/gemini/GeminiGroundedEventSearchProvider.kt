package com.localbuzz.app.data.datasource.eventdiscovery.gemini

import android.util.Log
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GEMINI_JSON
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiContent
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGenerateContentRequest
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGenerateContentResponse
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGenerationConfig
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiPart
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiTool
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GroundedSource
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.di.GeminiApiKey
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.executeWithRetry
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Real [GroundedEventSearchProvider] -- direct port of
 * [com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGroundedBusinessSearchProvider],
 * reusing the same Gemini API key/OkHttpClient (both already provided by
 * `BusinessDiscoveryGeminiModule`) and the same Google Search grounding tool.
 * Never throws: any failure resolves to `null`.
 */
class GeminiGroundedEventSearchProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    @GeminiApiKey private val apiKey: String,
    private val dispatcherProvider: DispatcherProvider,
) : GroundedEventSearchProvider {

    override val isConfigured: Boolean get() = apiKey.isNotBlank()

    override suspend fun search(request: EventDiscoverySearchRequest): GroundedEventSearchResult? {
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
                    GroundedEventSearchResult(groundedText, sources)
                }
            }.onFailure { Log.e(TAG, "search: exception", it) }.getOrNull()
        }
    }

    private companion object {
        const val TAG = "GeminiEventSearch"
        const val GEMINI_MODEL = "gemini-flash-latest"
        const val GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        fun buildSearchPrompt(request: EventDiscoverySearchRequest): String {
            val filters = buildList {
                if (request.categories.isNotEmpty()) add("Categories of interest: ${request.categories.joinToString(", ") { it.value }}.")
                add("Search radius: about ${request.radiusMiles} miles from the destination.")
                if (request.freeOnly) add("Only include free events.")
                if (request.familyFriendly) add("Only include family-friendly events.")
            }
            return buildList {
                add(
                    "Find real, currently scheduled local events happening in or near \"${request.destinationLabel}\" " +
                        "between ${DATE_FORMAT.format(request.startDate)} and ${DATE_FORMAT.format(request.endDate)} " +
                        "-- concerts, festivals, markets, community gatherings, sports, arts/culture, and similar public events.",
                )
                addAll(filters)
                add("Only include events you can find on an official event page, venue website, ticketing site, or local event calendar/tourism site.")
                add("Do not include events you cannot find a specific source for. Do not guess dates, times, venues, or prices. Exclude any event explicitly marked as cancelled or postponed.")
                add("Exclude private/invite-only gatherings and anything that isn't open to the public.")
            }.joinToString("\n")
        }
    }
}
