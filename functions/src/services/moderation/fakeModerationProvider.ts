/**
 * Deterministic, keyword-based `ModerationProvider` — used in the emulator/
 * test environment and as the constructor default for
 * `moderateBuzzMessageHandler` (BUZZ.md §4), so this function is fully
 * exercisable and the project builds with **zero Gemini key configured**
 * (the brief's explicit requirement). Never calls out to any network.
 */
import type { ModerationInput, ModerationProvider, ModerationResult } from "../../contracts/moderation/moderationContracts";

const KEYWORD_LABELS: ReadonlyArray<{ pattern: RegExp; label: ModerationResult["label"]; confidence: number }> = [
  { pattern: /\bviagra\b|\bfree money\b|\bclick here\b/i, label: "spam", confidence: 0.95 },
  { pattern: /\bkill yourself\b|\bharass/i, label: "harassment", confidence: 0.95 },
  { pattern: /\bnude\b|\bexplicit photo\b/i, label: "explicit", confidence: 0.9 },
  { pattern: /\bwire transfer\b|\bbitcoin wallet\b|\bcrypto investment\b/i, label: "scam", confidence: 0.9 },
  { pattern: /\bi will hurt you\b|\bthreat\b/i, label: "violence", confidence: 0.9 },
  { pattern: /\b\d{3}-\d{2}-\d{4}\b|\bmy address is\b/i, label: "personal_information", confidence: 0.85 },
  { pattern: /\bunrelated topic\b/i, label: "off_topic", confidence: 0.6 },
  { pattern: /\bmaybe unsafe\b/i, label: "uncertain", confidence: 0.4 },
];

export class FakeModerationProvider implements ModerationProvider {
  moderate(input: ModerationInput): Promise<ModerationResult> {
    const text = input.text ?? "";
    for (const rule of KEYWORD_LABELS) {
      if (rule.pattern.test(text)) {
        return Promise.resolve({ label: rule.label, confidence: rule.confidence });
      }
    }
    return Promise.resolve({ label: "safe", confidence: 0.99 });
  }
}
