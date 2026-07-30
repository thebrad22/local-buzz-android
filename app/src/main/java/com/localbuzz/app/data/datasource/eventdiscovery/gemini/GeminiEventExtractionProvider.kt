package com.localbuzz.app.data.datasource.eventdiscovery.gemini

import android.util.Log
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GEMINI_JSON
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiContent
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGenerateContentRequest
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGenerateContentResponse
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGenerationConfig
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiPart
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.di.GeminiApiKey
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.executeWithRetry
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import javax.inject.Inject

@Serializable
private data class RawExtractedEventDto(
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val organizerName: String? = null,
    val venueName: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** ISO-8601 instant, e.g. `2026-08-15T19:00:00Z`. */
    val startAt: String,
    val endAt: String? = null,
    val costType: String? = null,
    val minimumCost: Double? = null,
    val maximumCost: Double? = null,
    val currency: String? = null,
    val ticketUrl: String? = null,
    val sourceUrl: String,
    val sourceName: String,
    val confidence: Double,
)

/**
 * Real [EventExtractionProvider] -- direct port of
 * [com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiBusinessExtractionProvider],
 * a second Gemini call (no grounding) that turns the grounded search text
 * into strict JSON. Never throws and never invents: any single malformed
 * item (including an unparseable `startAt`) invalidates the whole batch,
 * matching business discovery's all-or-nothing extraction behavior.
 */
class GeminiEventExtractionProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    @GeminiApiKey private val apiKey: String,
    private val dispatcherProvider: DispatcherProvider,
) : EventExtractionProvider {

    override suspend fun extract(grounded: GroundedEventSearchResult, request: EventDiscoverySearchRequest): List<RawExtractedEvent> {
        if (apiKey.isBlank()) return emptyList()

        return withContext(dispatcherProvider.io) {
            runCatching {
                val body = Json.encodeToString(
                    GeminiGenerateContentRequest.serializer(),
                    GeminiGenerateContentRequest(
                        contents = listOf(GeminiContent(parts = listOf(GeminiPart(buildExtractionPrompt(grounded, request))))),
                        generationConfig = GeminiGenerationConfig(temperature = 0.0, responseMimeType = "application/json"),
                    ),
                )
                val httpRequest = Request.Builder()
                    .url("$GEMINI_ENDPOINT_BASE/$GEMINI_MODEL:generateContent?key=$apiKey")
                    .post(body.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.executeWithRetry(httpRequest, TAG).use { response ->
                    val responseBody = response.body?.string()
                    if (!response.isSuccessful) {
                        Log.w(TAG, "extract: HTTP ${response.code} — $responseBody")
                        return@runCatching emptyList()
                    }
                    val payload = GEMINI_JSON.decodeFromString(
                        GeminiGenerateContentResponse.serializer(),
                        responseBody ?: run {
                            Log.w(TAG, "extract: empty response body")
                            return@runCatching emptyList()
                        },
                    )
                    val rawText = payload.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: run {
                            Log.w(TAG, "extract: no text in response — $responseBody")
                            return@runCatching emptyList()
                        }

                    val dtos = EXTRACTION_JSON.decodeFromString(
                        kotlinx.serialization.builtins.ListSerializer(RawExtractedEventDto.serializer()),
                        rawText,
                    )
                    val invalidIndex = dtos.indexOfFirst { it.toDomainOrInvalid() == null }
                    if (invalidIndex >= 0) {
                        Log.w(TAG, "extract: item $invalidIndex failed parse/bounds check, dropping whole batch of ${dtos.size} — $rawText")
                        return@runCatching emptyList()
                    }
                    Log.d(TAG, "extract: ok, ${dtos.size} events")
                    dtos.map { it.toDomainOrInvalid()!! }
                }
            }.onFailure { Log.e(TAG, "extract: exception", it) }.getOrDefault(emptyList())
        }
    }

    private companion object {
        const val TAG = "GeminiEventExtract"
        const val GEMINI_MODEL = "gemini-flash-latest"
        const val GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val EXTRACTION_JSON = Json { ignoreUnknownKeys = true }

        val EXTRACTION_JSON_INSTRUCTIONS = """
            Respond with strict JSON only: an array of objects, each shaped exactly like:
            {
              "title": string,
              "description": string | null,
              "category": one of ["food","live_music","nightlife","sports","family","outdoors","arts_culture","shopping","community","festival","wellness","travel","other"] | null,
              "organizerName": string | null,
              "venueName": string | null,
              "address": string | null,
              "latitude": number | null,
              "longitude": number | null,
              "startAt": string (ISO-8601 instant with timezone offset, e.g. "2026-08-15T19:00:00-06:00" -- required),
              "endAt": string | null (same ISO-8601 format),
              "costType": one of ["free","fixed","range","unknown"] | null,
              "minimumCost": number | null,
              "maximumCost": number | null,
              "currency": string | null,
              "ticketUrl": string | null,
              "sourceUrl": string (the exact URL this event's facts came from -- required),
              "sourceName": string (the site/publisher name -- required),
              "confidence": number between 0 and 1 (how well-supported every field above is by the source text)
            }
            Only extract facts explicitly present in the provided text. Never invent a date, time, venue, or URL. If a field isn't stated, use null. If nothing in the text describes a real, dated event, return an empty array.
        """.trimIndent()

        fun buildExtractionPrompt(grounded: GroundedEventSearchResult, request: EventDiscoverySearchRequest): String {
            val sourceList = grounded.sources.joinToString("\n") { "- ${it.title}: ${it.url}" }
            return listOf(
                "Extract a structured list of real, dated local events near \"${request.destinationLabel}\", from the following search result text.",
                "Search result text:",
                grounded.groundedText,
                "Known sources for this text (use the closest matching URL as sourceUrl for each event; never invent a URL not in this list or the text itself):",
                sourceList,
                EXTRACTION_JSON_INSTRUCTIONS,
            ).joinToString("\n\n")
        }

        /** Bounds-checks and parses a decoded DTO -- `null` if any field is out of range or `startAt`/`endAt` fail to parse, invalidating the whole batch (see class doc). */
        fun RawExtractedEventDto.toDomainOrInvalid(): RawExtractedEvent? {
            if (title.isBlank() || title.length > 150) return null
            if (description != null && description.length > 2000) return null
            if (latitude != null && latitude !in -90.0..90.0) return null
            if (longitude != null && longitude !in -180.0..180.0) return null
            if (sourceUrl.isBlank() || sourceUrl.length > 2000) return null
            if (sourceName.isBlank() || sourceName.length > 200) return null
            if (confidence !in 0.0..1.0) return null
            val parsedStartAt = runCatching { Instant.parse(startAt) }.getOrNull() ?: return null
            val parsedEndAt = endAt?.let { runCatching { Instant.parse(it) }.getOrNull() ?: return null }
            if (parsedEndAt != null && !parsedEndAt.isAfter(parsedStartAt)) return null

            return RawExtractedEvent(
                title = title,
                description = description,
                category = category,
                organizerName = organizerName,
                venueName = venueName,
                address = address,
                latitude = latitude,
                longitude = longitude,
                startAt = parsedStartAt,
                endAt = parsedEndAt,
                costType = costType,
                minimumCost = minimumCost,
                maximumCost = maximumCost,
                currency = currency,
                ticketUrl = ticketUrl,
                sourceUrl = sourceUrl,
                sourceName = sourceName,
                confidence = confidence,
            )
        }
    }
}
