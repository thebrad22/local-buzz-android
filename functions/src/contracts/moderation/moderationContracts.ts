/**
 * Shared types for the Buzz moderation backend (BUZZ.md §4). Kept separate
 * from `functions/src/functions/moderation/moderateBuzzMessage.ts` so a
 * provider implementation (`functions/src/services/moderation/`) never has
 * to import the callable itself, and so tests can import just the types.
 */
import { z } from "zod";

/** The brief's exact structured-label list. */
export const MODERATION_LABELS = [
  "safe",
  "spam",
  "harassment",
  "explicit",
  "scam",
  "violence",
  "personal_information",
  "off_topic",
  "uncertain",
] as const;

export type ModerationLabel = (typeof MODERATION_LABELS)[number];

/** Labels that hide the message outright — never `removed` (that stays a manual moderator action, never automated). */
export const REJECTING_LABELS: ReadonlySet<ModerationLabel> = new Set([
  "spam",
  "harassment",
  "explicit",
  "scam",
  "violence",
  "personal_information",
]);

/** Short, user-facing copy per rejecting label — never the raw provider output. */
export const REJECTION_REASONS: Record<string, string> = {
  spam: "This looks like spam.",
  harassment: "This message may violate our harassment policy.",
  explicit: "This message may contain explicit content.",
  scam: "This message may be a scam attempt.",
  violence: "This message may reference violence.",
  personal_information: "This message may contain personal information.",
};

/** Minimal input a provider needs — never more than the message's own content (brief: "minimal personal data"). */
export interface ModerationInput {
  readonly text: string | null;
  readonly imageUrl: string | null;
}

export interface ModerationResult {
  readonly label: ModerationLabel;
  /** 0..1 — how confident the provider is in [label]. */
  readonly confidence: number;
}

/**
 * A provider that returns a well-formed [ModerationResult] and never
 * throws — any internal failure (network, parsing, missing config) is the
 * provider's own responsibility to degrade to `{ label: "uncertain",
 * confidence: 0 }` (the brief's "safe fallback when Gemini is
 * unavailable"), not something callers have to catch.
 */
export interface ModerationProvider {
  moderate(input: ModerationInput): Promise<ModerationResult>;
}

export const ModerateBuzzMessageRequestSchema = z.object({
  channelId: z.string().min(1).max(200),
  messageId: z.string().min(1).max(200),
});

export type ModerateBuzzMessageRequest = z.infer<typeof ModerateBuzzMessageRequestSchema>;

export interface ModerateBuzzMessageResponse {
  /** Only ever "approved" (no-op/off-topic/uncertain) or "hidden" — never "removed" (brief: no automated permanent bans). */
  readonly status: "approved" | "hidden";
  readonly labels: string[];
  readonly rejectionReason: string | null;
}

/** The raw shape expected back from a real Gemini structured-output call — validated before trusting anything from it. */
export const GeminiModerationOutputSchema = z.object({
  label: z.enum(MODERATION_LABELS),
  confidence: z.number().min(0).max(1),
});
