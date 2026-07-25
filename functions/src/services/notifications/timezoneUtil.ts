/**
 * Minimal timezone helpers for the notifications backend — deliberately
 * small (no new dependency added to `package.json`, which this chunk isn't
 * allowed to edit). Uses only `Intl`, already available in the Node 22
 * runtime.
 */

/** `yyyy-MM-dd` for [date] as it reads in [timeZone] (IANA name). Falls
 * back to UTC for a missing/invalid zone rather than throwing — a bad
 * timezone string on a document should never crash a scheduled run. */
export function dateKeyInTimezone(date: Date, timeZone: string | null | undefined): string {
  const zone = timeZone && isValidTimeZone(timeZone) ? timeZone : "UTC";
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: zone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(date);
}

const validTimezoneCache = new Map<string, boolean>();

function isValidTimeZone(timeZone: string): boolean {
  const cached = validTimezoneCache.get(timeZone);
  if (cached !== undefined) return cached;
  let valid: boolean;
  try {
    // Probing for a RangeError is the only way to validate an IANA zone name.
    Intl.DateTimeFormat(undefined, { timeZone });
    valid = true;
  } catch {
    valid = false;
  }
  validTimezoneCache.set(timeZone, valid);
  return valid;
}
