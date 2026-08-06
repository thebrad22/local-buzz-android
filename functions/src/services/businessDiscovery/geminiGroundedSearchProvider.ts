/**
 * Real `GroundedBusinessSearchProvider` — a plain `fetch` call to the Gemini
 * REST `generateContent` endpoint with the built-in Google Search grounding
 * tool enabled. Mirrors `eventDiscovery/geminiGroundedSearchProvider.ts`
 * exactly (same model, same endpoint, same fetch/timeout style, no new SDK
 * dependency) — the only difference is the prompt asks for real local
 * businesses near a point, not events in a date range.
 *
 * Never throws: any failure (missing key, network, non-2xx, no grounding
 * chunks) resolves to `null`, which `discoverExternalBusinessesHandler`
 * turns into an honest `service_not_configured`/empty response — never a
 * fabricated result.
 */
import { logger } from "firebase-functions/v2";
import type {
  DiscoverExternalBusinessesRequest,
  GroundedBusinessSearchProvider,
  GroundedSearchResult,
} from "../../contracts/businessDiscovery/businessDiscoveryContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 15_000;

function buildSearchPrompt(request: DiscoverExternalBusinessesRequest): string {
  const filters: string[] = [`Search radius: about ${request.radiusMiles} miles from latitude ${request.centerLat}, longitude ${request.centerLng}.`];
  if (request.category) filters.push(`Category of interest: ${request.category}.`);

  return [
    "Find real, currently operating local businesses (not events, not chains' generic corporate pages) near the given coordinates.",
    ...filters,
    "Only include businesses you can find on an official business website, an official map/directory listing (e.g. the business's own Google Business Profile), or an established local business directory.",
    "Do not include businesses you cannot find a specific source for. Do not guess an address, phone number, or website. Do not include a business that has permanently closed.",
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

  async search(request: DiscoverExternalBusinessesRequest): Promise<GroundedSearchResult | null> {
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
