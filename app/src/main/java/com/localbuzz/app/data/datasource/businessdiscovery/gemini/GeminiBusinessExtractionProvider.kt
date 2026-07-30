package com.localbuzz.app.data.datasource.businessdiscovery.gemini

import android.util.Log
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.di.GeminiApiKey
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.usecase.businessDiscovery.BusinessDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessDayHours
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessHours
import com.localbuzz.app.domain.usecase.businessDiscovery.DiscoveredBusinessOpeningInterval
import com.localbuzz.app.feature.business.discovery.DISCOVERY_BUSINESS_CATEGORIES
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject

private val EXTRACTION_JSON = Json { ignoreUnknownKeys = true }

/**
 * Real [BusinessExtractionProvider] — a second, separate Gemini call (no
 * search grounding, pure structured extraction). Direct port of
 * `functions/src/services/businessDiscovery/geminiBusinessExtractionProvider.ts`.
 *
 * Never throws and never invents: a missing key, network failure, malformed
 * JSON, or any item failing the schema-equivalent bounds check below
 * invalidates the *whole* batch (matching `RawExtractedBusinessListSchema.safeParse`'s
 * all-or-nothing behavior) and resolves to an empty list —
 * `BusinessDiscoveryCandidateValidator` is the actual backstop that never
 * trusts this output blindly regardless.
 */
class GeminiBusinessExtractionProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    @GeminiApiKey private val apiKey: String,
    private val dispatcherProvider: DispatcherProvider,
) : BusinessExtractionProvider {

    override suspend fun extract(
        grounded: GroundedBusinessSearchResult,
        request: BusinessDiscoverySearchRequest,
    ): List<RawExtractedBusiness> {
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
                        kotlinx.serialization.builtins.ListSerializer(RawExtractedBusinessDto.serializer()),
                        rawText,
                    )
                    val invalidIndex = dtos.indexOfFirst { it.toDomainOrInvalid() == null }
                    if (invalidIndex >= 0) {
                        Log.w(TAG, "extract: item $invalidIndex failed bounds check, dropping whole batch of ${dtos.size} — $rawText")
                        return@runCatching emptyList()
                    }
                    Log.d(TAG, "extract: ok, ${dtos.size} businesses")
                    dtos.map { it.toDomainOrInvalid()!! }
                }
            }.onFailure { Log.e(TAG, "extract: exception", it) }.getOrDefault(emptyList())
        }
    }

    private companion object {
        const val TAG = "GeminiBusinessExtract"
        const val GEMINI_MODEL = "gemini-flash-latest"
        const val GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        const val MAX_INTERVALS_PER_DAY = 4

        val EXTRACTION_JSON_INSTRUCTIONS = """
            Respond with strict JSON only: an array of objects, each shaped exactly like:
            {
              "name": string,
              "description": string | null,
              "category": one of [${DISCOVERY_BUSINESS_CATEGORIES.joinToString(", ") { "\"$it\"" }}] | null,
              "address": string | null,
              "latitude": number | null,
              "longitude": number | null,
              "phone": string | null,
              "email": string | null,
              "websiteUrl": string | null,
              "sourceUrl": string (the exact URL this business's facts came from -- required),
              "sourceName": string (the site/publisher name -- required),
              "confidence": number between 0 and 1 (how well-supported every field above is by the source text),
              "permanentlyClosed": boolean | null (true only if the source text says this business is permanently closed),
              "hours": { "weekly": { "<day>": { "closed": boolean, "intervals": [{ "opensAt": "HH:mm", "closesAt": "HH:mm" }] } } } | null
                (24-hour "HH:mm" local time as stated by the source; keys are lowercase weekday names -- monday, tuesday, wednesday, thursday, friday, saturday, sunday;
                only include a day the source text actually states hours for, omit any day it doesn't mention rather than guessing; omit "hours" entirely if the source states no hours at all)
            }
            Only extract facts explicitly present in the provided text. Never invent an address, phone number, coordinate, URL, or hours. If a field isn't stated, use null. If nothing in the text describes a real business, return an empty array.
        """.trimIndent()

        fun buildExtractionPrompt(grounded: GroundedBusinessSearchResult, request: BusinessDiscoverySearchRequest): String {
            val sourceList = grounded.sources.joinToString("\n") { "- ${it.title}: ${it.url}" }
            return listOf(
                "Extract a structured list of real local businesses near \"${request.destinationLabel}\", from the following search result text.",
                "Search result text:",
                grounded.groundedText,
                "Known sources for this text (use the closest matching URL as sourceUrl for each business; never invent a URL not in this list or the text itself):",
                sourceList,
                EXTRACTION_JSON_INSTRUCTIONS,
            ).joinToString("\n\n")
        }

        /** Bounds-checks a decoded DTO the same way `RawExtractedBusinessSchema` does — `null` if any field is out of range, invalidating the whole batch (see class doc). */
        fun RawExtractedBusinessDto.toDomainOrInvalid(): RawExtractedBusiness? {
            if (name.isBlank() || name.length > 200) return null
            if (description != null && description.length > 2000) return null
            if (category != null && category !in DISCOVERY_BUSINESS_CATEGORIES) return null
            if (address != null && address.length > 300) return null
            if (latitude != null && latitude !in -90.0..90.0) return null
            if (longitude != null && longitude !in -180.0..180.0) return null
            if (phone != null && phone.length > 50) return null
            if (email != null && email.length > 200) return null
            if (websiteUrl != null && websiteUrl.length > 2000) return null
            if (sourceUrl.isBlank() || sourceUrl.length > 2000) return null
            if (sourceName.isBlank() || sourceName.length > 200) return null
            if (confidence !in 0.0..1.0) return null
            val validatedHours = hours?.toDomainOrInvalid() ?: run { if (hours != null) return null; null }

            return RawExtractedBusiness(
                name = name,
                description = description,
                category = category,
                address = address,
                latitude = latitude,
                longitude = longitude,
                phone = phone,
                email = email,
                websiteUrl = websiteUrl,
                sourceUrl = sourceUrl,
                sourceName = sourceName,
                confidence = confidence,
                permanentlyClosed = permanentlyClosed,
                hours = validatedHours,
            )
        }

        private val TIME_PATTERN = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

        /** `null` on any malformed piece (invalid weekday key, an interval count/format out of bounds) -- invalidates just the `hours` field, matching [RawExtractedBusinessDto.toDomainOrInvalid]'s "drop the whole item" behavior by returning null up to its own caller. */
        fun RawBusinessHoursDto.toDomainOrInvalid(): DiscoveredBusinessHours? {
            if (weekly.isEmpty()) return null
            val days = HashMap<String, DiscoveredBusinessDayHours>()
            for ((day, raw) in weekly) {
                if (day !in BusinessHours.WEEKDAYS) return null
                if (raw.intervals.size > MAX_INTERVALS_PER_DAY) return null
                val intervals = raw.intervals.map { interval ->
                    if (!TIME_PATTERN.matches(interval.opensAt) || !TIME_PATTERN.matches(interval.closesAt)) return null
                    DiscoveredBusinessOpeningInterval(interval.opensAt, interval.closesAt)
                }
                days[day] = DiscoveredBusinessDayHours(closed = raw.closed, intervals = intervals)
            }
            return DiscoveredBusinessHours(days)
        }
    }
}
