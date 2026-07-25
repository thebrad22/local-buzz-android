/**
 * Deterministic, no-network `ItineraryOptimizationProvider` — used under the
 * emulator and as the default in tests (`FakeModerationProvider`'s
 * pattern), so this Function is fully exercisable and the project builds
 * with **zero Gemini key configured**. Reuses `BasicOptimizationAdapter`'s
 * deterministic grouping as its base, then layers on one illustrative
 * alternative-activity suggestion so proposal-preview tests have real
 * `alternatives`/`limitations` content to assert against without ever
 * calling Gemini.
 */
import type {
  GeminiOptimizationResponse,
  ItineraryOptimizationProvider,
  ItineraryOptimizationProviderInput,
  ItineraryOptimizationProviderResult,
} from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";
import { buildBasicOptimizationResponse } from "./basicOptimizationAdapter";

export class FakeItineraryOptimizationProvider implements ItineraryOptimizationProvider {
  optimize(input: ItineraryOptimizationProviderInput): Promise<ItineraryOptimizationProviderResult> {
    const base = buildBasicOptimizationResponse(input);
    const response: GeminiOptimizationResponse = {
      ...base,
      alternatives:
        input.items.length > 0
          ? [
              {
                forItemId: null,
                title: "Consider a short coffee break",
                description: "An optional break between activities — not saved automatically unless you add it.",
              },
            ]
          : [],
      limitations: [...base.limitations, "This is a simulated Gemini response (fake provider, no network call made)."],
    };
    return Promise.resolve({ status: "ok", modelName: "fake-gemini", response });
  }
}
