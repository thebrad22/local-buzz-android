/**
 * Real `GroundedBusinessSearchProvider` — a plain `fetch` call to the Gemini
 * REST `generateContent` endpoint with the built-in Google Search grounding
 * tool enabled (no `@google/generative-ai` SDK dependency, mirroring
 * `eventDiscovery/geminiGroundedSearchProvider.ts`). Grounding is what makes
 * this a *search*, not a guess — the model's own training data is never
 * treated as a source of live business facts (`APP_SPEC.md` §6.5).
 *
 * Never throws: any failure (missing key, network, non-2xx, no grounding
 * chunks) resolves to `null`, which `discoverExternalBusinessesHandler`
 * turns into an honest `SERVICE_NOT_CONFIGURED`/failure response — never a
 * fabricated result.
 */
import { logger } from "firebase-functions/v2";
import type {
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedBusinessSearchResult,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 15_000;

function buildSearchPrompt(request: DiscoverExternalBusinessesRequest): string {
  const filters: string[] = [];
  if (request.categories.length > 0) filters.push(`Categories of interest: ${request.categories.join(", ")}.`);
  filters.push(`Search radius: about ${request.radiusMiles} miles from the destination.`);

  return [
    `Find real, currently operating local businesses in or near "${request.destinationLabel}".`,
    ...filters,
    "Only include businesses you can find on an official business website, a mapping/directory service, or a local chamber of commerce/tourism site.",
    "Do not include businesses you cannot find a specific source for. Do not guess names, addresses, phone numbers, or websites. Exclude any business you find explicitly marked as permanently closed.",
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

export class GeminiGroundedBusinessSearchProvider implements GroundedBusinessSearchProvider {
  constructor(private readonly apiKey: string | undefined) {}

  async search(request: DiscoverExternalBusinessesRequest): Promise<GroundedBusinessSearchResult | null> {
    if (!this.apiKey) {
      logger.warn("GeminiGroundedBusinessSearchProvider: no API key configured");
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
        logger.error("GeminiGroundedBusinessSearchProvider: non-2xx response", { status: response.status });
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
      logger.error("GeminiGroundedBusinessSearchProvider: request failed", {
        message: error instanceof Error ? error.message : "unknown error",
      });
      return null;
    } finally {
      clearTimeout(timeout);
    }
  }
}
