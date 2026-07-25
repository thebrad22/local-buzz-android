/**
 * Used whenever no Gemini API key is configured — keeps this project
 * compiling and `optimizeTrip` callable with zero Gemini secrets (this
 * chunk's explicit brief: "The project must compile without Gemini
 * secrets"). Always reports `"unavailable"` so `optimizeTrip.ts` falls back
 * to `BasicOptimizationAdapter` automatically.
 */
import type {
  ItineraryOptimizationProvider,
  ItineraryOptimizationProviderInput,
  ItineraryOptimizationProviderResult,
} from "../../contracts/itineraryOptimization/itineraryOptimizationContracts";

export class DisabledItineraryOptimizationProvider implements ItineraryOptimizationProvider {
  optimize(_input: ItineraryOptimizationProviderInput): Promise<ItineraryOptimizationProviderResult> {
    return Promise.resolve({ status: "unavailable", modelName: "disabled", response: null });
  }
}
