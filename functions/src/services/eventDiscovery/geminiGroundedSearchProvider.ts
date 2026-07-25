/**
 * Real `GroundedEventSearchProvider` — a plain `fetch` call to the Gemini
 * REST `generateContent` endpoint with the built-in Google Search grounding
 * tool enabled (no `@google/generative-ai` SDK dependency, matching
 * `geminiModerationProvider.ts`'s precedent: this chunk owns
 * `functions/src/services/eventDiscovery/` only, and Node 22 has a built-in
 * `fetch`). Grounding is what makes this a *search*, not a guess — the
 * model's own training data is never treated as a source of live event
 * facts (`APP_SPEC.md` §6.5).
 *
 * Never throws: any failure (missing key, network, non-2xx, no grounding
 * chunks) resolves to `null`, which `discoverExternalEventsHandler` turns
 * into an honest `SERVICE_NOT_CONFIGURED`/failure response — never a
 * fabricated result.
 */
import { logger } from "firebase-functions/v2";
import type {
  DiscoverExternalEventsRequest,
  GroundedEventSearchProvider,
  GroundedSearchResult,
} from "../../contracts/eventDiscovery/eventDiscoveryContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 15_000;

function buildSearchPrompt(request: DiscoverExternalEventsRequest): string {
  const filters: string[] = [];
  if (request.categories.length > 0) filters.push(`Categories of interest: ${request.categories.join(", ")}.`);
  if (request.freeOnly) filters.push("Only free events.");
  if (request.familyFriendly) filters.push("Only family-friendly events.");
  filters.push(`Search radius: about ${request.radiusMiles} miles from the destination.`);

  return [
    `Find real, currently scheduled public events happening in or near "${request.destinationLabel}" between ${request.startDate} and ${request.endDate} (local time zone ${request.destinationTimezone}).`,
    ...filters,
    "Only include events you can find on an official venue site, official organizer site, government/tourism site, an established ticketing platform, or an official event page.",
    "Do not include events you cannot find a specific source for. Do not guess dates, times, venues, or prices.",
  ].join("\n");
}

interface GeminiGenerateContentResponse {
  candidates?: Array<{
    content?: { parts?: Array<{ text?: string }> };
    groundingMetadata?: {
      groundingChunks?: Array<{ web?: { uri?: string; title?: string } }>;
    };
  }>;
}

export class GeminiGroundedEventSearchProvider implements GroundedEventSearchProvider {
  constructor(private readonly apiKey: string | undefined) {}

  async search(request: DiscoverExternalEventsRequest): Promise<GroundedSearchResult | null> {
    if (!this.apiKey) {
      logger.warn("GeminiGroundedEventSearchProvider: no API key configured");
      return null;
    }

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(`${GEMINI_ENDPOINT_BASE}/${GEMINI_MODEL}:generateContent?key=${this.apiKey}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          contents: [{ parts: [{ text: buildSearchPrompt(request) }] }],
          tools: [{ google_search: {} }],
          generationConfig: { temperature: 0 },
        }),
      });

      if (!response.ok) {
        logger.error("GeminiGroundedEventSearchProvider: non-2xx response", { status: response.status });
        return null;
      }

      const payload = (await response.json()) as GeminiGenerateContentResponse;
      const candidate = payload.candidates?.[0];
      const groundedText = candidate?.content?.parts?.map((p) => p.text ?? "").join("\n") ?? "";
      const chunks = candidate?.groundingMetadata?.groundingChunks ?? [];
      const sources = chunks
        .map((chunk) => chunk.web)
        .filter((web): web is { uri: string; title?: string } => Boolean(web?.uri))
        .map((web) => ({ url: web.uri, title: web.title ?? web.uri }));

      if (!groundedText.trim() || sources.length === 0) {
        // No grounded evidence at all -- an honest "found nothing", not a
        // reason to fall back to the model's own ungrounded guess.
        return null;
      }

      return { groundedText, sources };
    } catch (error) {
      logger.error("GeminiGroundedEventSearchProvider: request failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      return null;
    } finally {
      clearTimeout(timeout);
    }
  }
}
