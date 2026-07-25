/**
 * Real `ItineraryOptimizationProvider` backed by the Gemini API — a plain
 * `fetch` call to the REST `generateContent` endpoint (no
 * `@google/generative-ai` SDK dependency; matches
 * `geminiModerationProvider.ts`'s existing shape, Node 22's built-in
 * `fetch`, and this chunk's own package boundary). Requests structured JSON
 * output constrained to `GeminiOptimizationResponseSchema`.
 *
 * **Never throws.** Every failure mode — missing API key, network error,
 * timeout, non-2xx response, malformed/unparseable JSON, a response that
 * fails schema validation — degrades to a non-`"ok"`
 * `ItineraryOptimizationProviderResult`, so `optimizeTrip.ts` can fall back
 * to `BasicOptimizationAdapter` without ever needing a try/catch around
 * `optimize()`.
 */
import { logger } from "firebase-functions/v2";
import {
  GeminiOptimizationResponseSchema,
  type ItineraryOptimizationProvider,
  type ItineraryOptimizationProviderInput,
  type ItineraryOptimizationProviderResult,
} from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";

const GEMINI_MODEL = "gemini-2.0-flash";
const GEMINI_ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const REQUEST_TIMEOUT_MS = 15_000;

function buildPrompt(input: ItineraryOptimizationProviderInput): string {
  const { request, items } = input;
  return [
    "You are an itinerary-optimization assistant for a local-events trip planner.",
    "You may ONLY propose: moving a non-fixed item to a different day, reordering items within a day, keeping an item as-is, suggesting removal of an item, suggesting an optional alternative activity, or suggesting an optional break.",
    "You must NEVER invent or alter any factual detail (title, address, coordinates, price, venue, start/end time, ticket link, source). Items marked isFixed must never be moved or reordered.",
    "Respond with strict JSON only, matching exactly this shape (no extra fields):",
    '{ "dayPlans": [{"date": "yyyy-MM-dd", "itemIds": string[]}], "changes": [{"itemId": string, "changeType": "move"|"reorder"|"keep"|"suggest_removal"|"suggest_alternative"|"add_optional_break", "oldDay": string|null, "newDay": string|null, "oldOrder": number|null, "newOrder": number|null, "reason": string}], "warnings": [{"type": "conflict_remaining"|"conflict_resolved"|"distance"|"time"|"low_confidence", "itemIds": string[], "message": string}], "alternatives": [{"forItemId": string|null, "title": string, "description": string}], "summary": string, "limitations": string[] }',
    `Preferences: pace=${request.pace}, transportMode=${request.transportMode}, minimizeTravel=${request.minimizeTravel}, maximumActivitiesPerDay=${request.maximumActivitiesPerDay ?? "none"}, budgetSensitivity=${request.budgetSensitivity ?? "none"}, prioritizeInterests=${(request.prioritizeInterests ?? []).join(",") || "none"}.`,
    request.additionalSafeConstraints ? `Additional user notes: ${JSON.stringify(request.additionalSafeConstraints)}` : "",
    "Trip items (minimal fields only):",
    JSON.stringify(items),
  ]
    .filter(Boolean)
    .join("\n");
}

export class GeminiItineraryOptimizationProvider implements ItineraryOptimizationProvider {
  constructor(private readonly apiKey: string | undefined) {}

  async optimize(input: ItineraryOptimizationProviderInput): Promise<ItineraryOptimizationProviderResult> {
    if (!this.apiKey) {
      logger.warn("GeminiItineraryOptimizationProvider: no API key configured, unavailable");
      return { status: "unavailable", modelName: GEMINI_MODEL, response: null };
    }
    if (input.items.length === 0) {
      return { status: "unavailable", modelName: GEMINI_MODEL, response: null };
    }

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(`${GEMINI_ENDPOINT_BASE}/${GEMINI_MODEL}:generateContent?key=${this.apiKey}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          contents: [{ parts: [{ text: buildPrompt(input) }] }],
          generationConfig: { responseMimeType: "application/json", temperature: 0.2 },
        }),
      });

      if (!response.ok) {
        logger.error("GeminiItineraryOptimizationProvider: non-2xx response", { status: response.status });
        return { status: "unavailable", modelName: GEMINI_MODEL, response: null };
      }

      const payload = (await response.json()) as {
        candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
      };
      const rawText = payload.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!rawText) {
        logger.error("GeminiItineraryOptimizationProvider: no text in response");
        return { status: "invalid_response", modelName: GEMINI_MODEL, response: null };
      }

      let parsedJson: unknown;
      try {
        parsedJson = JSON.parse(rawText);
      } catch {
        logger.error("GeminiItineraryOptimizationProvider: response was not valid JSON");
        return { status: "invalid_response", modelName: GEMINI_MODEL, response: null };
      }

      const parsed = GeminiOptimizationResponseSchema.safeParse(parsedJson);
      if (!parsed.success) {
        logger.error("GeminiItineraryOptimizationProvider: response failed schema validation", { issues: parsed.error.issues });
        return { status: "invalid_response", modelName: GEMINI_MODEL, response: null };
      }
      return { status: "ok", modelName: GEMINI_MODEL, response: parsed.data };
    } catch (error) {
      const timedOut = error instanceof Error && error.name === "AbortError";
      logger.error("GeminiItineraryOptimizationProvider: request failed", {
        message: error instanceof Error ? error.message : "unknown error",
        timedOut,
      });
      return { status: timedOut ? "timeout" : "unavailable", modelName: GEMINI_MODEL, response: null };
    } finally {
      clearTimeout(timeout);
    }
  }
}
