/**
 * Real `EventExtractionProvider` — a second, separate Gemini call (no
 * search grounding this time — pure structured extraction) that turns
 * already-grounded search text into [RawExtractedEvent]s. Deliberately a
 * distinct call/class from [GeminiGroundedEventSearchProvider] (brief:
 * "Call an approved grounded-search provider" then "Pass grounded results
 * to Gemini for structured extraction" are two separate steps) even though
 * both happen to be backed by the same underlying model today.
 *
 * Never throws and never invents: a missing key, network failure, or
 * malformed/unparseable JSON all resolve to an empty array — every fact in
 * an emitted [RawExtractedEvent] must trace back to [GroundedSearchResult.groundedText],
 * never to the model's own untethered knowledge (enforced by prompt
 * instruction; `candidateValidation.ts` is the actual backstop that never
 * trusts this output blindly regardless).
 */
import { logger } from "firebase-functions/v2";
import { z } from "zod";
import {
  RawExtractedEventListSchema,
  type DiscoverExternalEventsRequest,
  type EventExtractionProvider,
  type GroundedSearchResult,
  type RawExtractedEvent,
} from "../../contracts/eventDiscovery/eventDiscoveryContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 15_000;

const EXTRACTION_JSON_INSTRUCTIONS = `Respond with strict JSON only: an array of objects, each shaped exactly like:
{
  "title": string,
  "description": string | null,
  "category": one of ["food","live_music","nightlife","sports","family","outdoors","arts_culture","shopping","community","festival","wellness","travel","other"] | null,
  "organizerName": string | null,
  "venueName": string | null,
  "address": string | null,
  "latitude": number | null,
  "longitude": number | null,
  "startAt": ISO-8601 datetime string | null,
  "endAt": ISO-8601 datetime string | null,
  "timezone": IANA timezone string | null,
  "costType": one of ["free","fixed","range","unknown"] | null,
  "minimumCost": number | null,
  "maximumCost": number | null,
  "currency": string | null,
  "displayCost": string | null,
  "ticketUrl": string | null,
  "sourceUrl": string (the exact URL this event's facts came from -- required),
  "sourceName": string (the site/publisher name -- required),
  "confidence": number between 0 and 1 (how well-supported every field above is by the source text),
  "familyFriendly": boolean | null,
  "ageRestriction": string | null,
  "cancelled": boolean | null (true only if the source text says this event is cancelled/postponed/no longer happening)
}
Only extract facts explicitly present in the provided text. Never invent a date, time, venue, coordinate, price, or URL. If a field isn't stated, use null. If nothing in the text describes a real event, return an empty array.`;

function buildExtractionPrompt(grounded: GroundedSearchResult, request: DiscoverExternalEventsRequest): string {
  const sourceList = grounded.sources.map((s) => `- ${s.title}: ${s.url}`).join("\n");
  return [
    `Extract a structured list of real events for a trip to "${request.destinationLabel}" between ${request.startDate} and ${request.endDate}, from the following search result text.`,
    "Search result text:",
    grounded.groundedText,
    "Known sources for this text (use the closest matching URL as sourceUrl for each event; never invent a URL not in this list or the text itself):",
    sourceList,
    EXTRACTION_JSON_INSTRUCTIONS,
  ].join("\n\n");
}

interface GeminiGenerateContentResponse {
  candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
}

export class GeminiEventExtractionProvider implements EventExtractionProvider {
  constructor(private readonly apiKey: string | undefined) {}

  async extract(grounded: GroundedSearchResult, request: DiscoverExternalEventsRequest): Promise<RawExtractedEvent[]> {
    if (!this.apiKey) {
      logger.warn("GeminiEventExtractionProvider: no API key configured");
      return [];
    }

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(`${GEMINI_ENDPOINT_BASE}/${GEMINI_MODEL}:generateContent?key=${this.apiKey}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          contents: [{ parts: [{ text: buildExtractionPrompt(grounded, request) }] }],
          generationConfig: { responseMimeType: "application/json", temperature: 0 },
        }),
      });

      if (!response.ok) {
        logger.error("GeminiEventExtractionProvider: non-2xx response", { status: response.status });
        return [];
      }

      const payload = (await response.json()) as GeminiGenerateContentResponse;
      const rawText = payload.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!rawText) {
        logger.error("GeminiEventExtractionProvider: no text in response");
        return [];
      }

      const parsedJson: unknown = JSON.parse(rawText);
      const parsed = RawExtractedEventListSchema.safeParse(parsedJson);
      if (!parsed.success) {
        logger.error("GeminiEventExtractionProvider: response failed schema validation", {
          issues: (parsed as { error: z.ZodError }).error.issues.slice(0, 5),
        });
        return [];
      }
      return parsed.data;
    } catch (error) {
      logger.error("GeminiEventExtractionProvider: request failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      return [];
    } finally {
      clearTimeout(timeout);
    }
  }
}
