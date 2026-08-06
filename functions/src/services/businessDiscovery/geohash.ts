/**
 * Minimal standard base32 geohash encoder — server-side mirror of
 * `core/location/Geohash.kt`'s `encode()` (same base32 alphabet, same
 * longitude-first interleaved-bit algorithm, same default precision 9), so
 * an `unclaimed` business document written by this pipeline carries a
 * `geohash` value that composes correctly with
 * `BusinessRepository.queryActiveBusinessesNear`'s existing geohash-range
 * queries on the Android side. No other Cloud Function has needed to write
 * a `geohash` before now (`discoverExternalEvents` never persists to
 * Firestore itself), so this is intentionally its own small module rather
 * than a shared dependency neither side currently has.
 */
const BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";
const DEFAULT_PRECISION = 9;

export function encodeGeohash(latitude: number, longitude: number, precision: number = DEFAULT_PRECISION): string {
  let latMin = -90;
  let latMax = 90;
  let lonMin = -180;
  let lonMax = 180;
  let result = "";
  let bit = 0;
  let charBits = 0;
  let evenBit = true; // longitude first

  while (result.length < precision) {
    if (evenBit) {
      const mid = (lonMin + lonMax) / 2;
      if (longitude >= mid) {
        charBits = (charBits << 1) | 1;
        lonMin = mid;
      } else {
        charBits = charBits << 1;
        lonMax = mid;
      }
    } else {
      const mid = (latMin + latMax) / 2;
      if (latitude >= mid) {
        charBits = (charBits << 1) | 1;
        latMin = mid;
      } else {
        charBits = charBits << 1;
        latMax = mid;
      }
    }
    evenBit = !evenBit;

    bit += 1;
    if (bit === 5) {
      result += BASE32[charBits];
      bit = 0;
      charBits = 0;
    }
  }

  return result;
}
