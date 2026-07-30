/**
 * Real `BusinessExtractionProvider` — a second, separate Gemini call (no
 * search grounding this time — pure structured extraction) that turns
 * already-grounded search text into [RawExtractedBusiness]es. Deliberately a
 * distinct call/class from [GeminiGroundedBusinessSearchProvider], mirroring
 * `eventDiscovery/geminiExtractionProvider.ts`'s two-step separation even
 * though both happen to be backed by the same underlying model today.
 *
 * Never throws and never invents: a missing key, network failure, or
 * malformed/unparseable JSON all resolve to an empty array — every fact in
 * an emitted [RawExtractedBusiness] must trace back to [GroundedBusinessSearchResult.groundedText],
 * never to the model's own untethered knowledge (enforced by prompt
 * instruction; `candidateValidation.ts` is the actual backstop that never
 * trusts this output blindly regardless).
 */
import { logger } from "firebase-functions/v2";
import { z } from "zod";
import {
  RawExtractedBusinessListSchema,
  type BusinessExtractionProvider,
  type DiscoverExternalBusinessesRequest,
  type GroundedBusinessSearchResult,
  type RawExtractedBusiness,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 15_000;

const EXTRACTION_JSON_INSTRUCTIONS = `Respond with strict JSON only: an array of objects, each shaped exactly like:
{
  "name": string,
  "description": string | null,
  "category": one of ["restaurant","cafe","retail","nightlife","service","fitness","arts_culture","outdoors","lodging","other"] | null,
  "address": string | null,
  "latitude": number | null,
  "longitude": number | null,
  "phone": string | null,
  "email": string | null,
  "websiteUrl": string | null,
  "sourceUrl": string (the exact URL this business's facts came from -- required),
  "sourceName": string (the site/publisher name -- required),
  "confidence": number between 0 and 1 (how well-supported every field above is by the source text),
  "permanentlyClosed": boolean | null (true only if the source text says this business is permanently closed)
}
Only extract facts explicitly present in the provided text. Never invent an address, phone number, coordinate, or URL. If a field isn't stated, use null. If nothing in the text describes a real business, return an empty array.`;

function buildExtractionPrompt(grounded: GroundedBusinessSearchResult, request: DiscoverExternalBusinessesRequest): string {
  const sourceList = grounded.sources.map((s) => `- ${s.title}: ${s.url}`).join("\n");
  return [
    `Extract a structured list of real local businesses near "${request.destinationLabel}", from the following search result text.`,
    "Search result text:",
    grounded.groundedText,
    "Known sources for this text (use the closest matching URL as sourceUrl for each business; never invent a URL not in this list or the text itself):",
    sourceList,
    EXTRACTION_JSON_INSTRUCTIONS,
  ].join("\n\n");
}

interface GeminiGenerateContentResponse {
  candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
}

export class GeminiBusinessExtractionProvider implements BusinessExtractionProvider {
  constructor(private readonly apiKey: string | undefined) {}

  async extract(grounded: GroundedBusinessSearchResult, request: DiscoverExternalBusinessesRequest): Promise<RawExtractedBusiness[]> {
    if (!this.apiKey) {
      logger.warn("GeminiBusinessExtractionProvider: no API key configured");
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
        logger.error("GeminiBusinessExtractionProvider: non-2xx response", { status: response.status });
        return [];
      }

      const payload = (await response.json()) as GeminiGenerateContentResponse;
      const rawText = payload.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!rawText) {
        logger.error("GeminiBusinessExtractionProvider: no text in response");
        return [];
      }

      const parsedJson: unknown = JSON.parse(rawText);
      const parsed = RawExtractedBusinessListSchema.safeParse(parsedJson);
      if (!parsed.success) {
        logger.error("GeminiBusinessExtractionProvider: response failed schema validation", {
          issues: (parsed as { error: z.ZodError }).error.issues.slice(0, 5),
        });
        return [];
      }
      return parsed.data;
    } catch (error) {
      logger.error("GeminiBusinessExtractionProvider: request failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      return [];
    } finally {
      clearTimeout(timeout);
    }
  }
}
