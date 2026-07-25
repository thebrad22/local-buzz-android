/**
 * Writes a small, deterministic, clearly-labeled sample dataset to the
 * running Firestore emulator via the Admin SDK (which always bypasses
 * `firestore.rules` — emulated or not, by design). Every seeded document ID
 * is fixed so re-running this script is idempotent and tests stay
 * repeatable, and every public-facing piece of content has "Sample" or
 * "Demo" in its name so it can never be confused with real data.
 *
 * Not part of the TypeScript build (see tsconfig.json's `include`) and not
 * deployed — this only ever runs against a local emulator, invoked by
 * scripts/seed-emulator.sh, which refuses to proceed unless
 * FIRESTORE_EMULATOR_HOST is set (see assertEmulatorEnv below — the Admin
 * SDK only ever talks to the emulator while that variable is present, so
 * there is no path from this script to a real project).
 */
"use strict";

const admin = require("firebase-admin");

function assertEmulatorEnv() {
  if (!process.env.FIRESTORE_EMULATOR_HOST) {
    throw new Error(
      "FIRESTORE_EMULATOR_HOST is not set — refusing to run against a real " +
        "Firestore project. Run this via scripts/seed-emulator.sh, which sets " +
        "the emulator host environment variables before invoking this script.",
    );
  }
}

// Minimal geohash encoder (mirrors app/src/main/.../core/location/Geohash.kt)
// so seeded geo points and their geohash strings are actually consistent —
// useful for manually exercising the radius-query repositories against the
// emulator.
const BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";
function encodeGeohash(latitude, longitude, precision = 9) {
  let latRange = [-90, 90];
  let lonRange = [-180, 180];
  let result = "";
  let bit = 0;
  let charBits = 0;
  let evenBit = true;

  while (result.length < precision) {
    if (evenBit) {
      const mid = (lonRange[0] + lonRange[1]) / 2;
      if (longitude >= mid) {
        charBits = (charBits << 1) | 1;
        lonRange[0] = mid;
      } else {
        charBits = charBits << 1;
        lonRange[1] = mid;
      }
    } else {
      const mid = (latRange[0] + latRange[1]) / 2;
      if (latitude >= mid) {
        charBits = (charBits << 1) | 1;
        latRange[0] = mid;
      } else {
        charBits = charBits << 1;
        latRange[1] = mid;
      }
    }
    evenBit = !evenBit;
    bit++;
    if (bit === 5) {
      result += BASE32[charBits];
      bit = 0;
      charBits = 0;
    }
  }
  return result;
}

// Denver, CO — a fixed, clearly-fictional-content anchor point for every
// sample geo-tagged document below.
const DENVER = { latitude: 39.7392, longitude: -104.9903 };
const DENVER_GEOHASH = encodeGeohash(DENVER.latitude, DENVER.longitude);

// A spread of offsets from DENVER so Chunk 5's radius/geohash-bound queries
// (Home discovery feed) have real variety to exercise, roughly:
//   NEAR ~0.5mi, CLOSE ~1.4mi, MODERATE ~2.9mi, FARTHER ~5mi, EDGE ~11mi,
//   OUTSIDE_RADIUS ~150mi (clearly beyond any Home search-radius preset).
function offsetPoint(latDegOffset, lonDegOffset) {
  return { latitude: DENVER.latitude + latDegOffset, longitude: DENVER.longitude + lonDegOffset };
}
const NEAR = offsetPoint(0.005, 0.005);
const CLOSE = offsetPoint(0.02, 0.0);
const MODERATE = offsetPoint(0.03, -0.03);
const FARTHER = offsetPoint(0.07, 0.02);
const EDGE = offsetPoint(0.15, -0.1);
const OUTSIDE_RADIUS = offsetPoint(1.6, 1.6);

function hoursFromNow(now, hours) {
  return admin.firestore.Timestamp.fromMillis(now.toMillis() + hours * 60 * 60 * 1000);
}
function daysFromNow(now, days) {
  return hoursFromNow(now, days * 24);
}
/** The upcoming (or current, if today already is one) Saturday at 8pm UTC —
 * an approximate "definitely this weekend" instant for seed data; the real
 * weekend-boundary algorithm (`HomeDateRanges.kt`) is unit-tested
 * separately and doesn't need to be replicated exactly here. */
function nextWeekendTimestamp(now) {
  const date = now.toDate();
  const day = date.getUTCDay(); // 0 Sun .. 6 Sat
  const daysUntilSaturday = (6 - day + 7) % 7;
  const saturday = new Date(date.getTime() + daysUntilSaturday * 24 * 60 * 60 * 1000);
  saturday.setUTCHours(20, 0, 0, 0);
  return admin.firestore.Timestamp.fromDate(saturday);
}

async function seedUsersAndProfiles(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();

  await firestore.collection("users").doc("sample-user-1").set({
    schemaVersion: 1,
    email: "sample.user@localbuzz.example",
    displayName: "Sample User",
    photoUrl: null,
    roles: ["user"],
    onboardingComplete: true,
    accountStatus: "active",
    isBusinessOwner: true,
    createdAt: now,
    updatedAt: now,
    lastActiveAt: now,
  });

  await firestore.collection("users").doc("sample-user-1").collection("private").doc("profile").set({
    schemaVersion: 1,
    dateOfBirth: null,
    gender: null,
    homeLocationLabel: "Denver, CO (Sample)",
    homeGeo: new GeoPoint(DENVER.latitude, DENVER.longitude),
    homeGeohash: DENVER_GEOHASH,
    homeCity: "Denver",
    homeState: "CO",
    homeCountry: "US",
    timezone: "America/Denver",
    searchRadiusMiles: 25,
    interests: ["food", "live_music"],
    notificationPreferences: {
      savedEventReminders: true,
      eventChanges: true,
      expiringSpecials: true,
      weekendRecommendations: true,
      buzzReplies: true,
      businessVerification: true,
      businessPostExpiration: true,
      tripReminders: true,
      marketing: false,
    },
    recentLocationLabels: [],
    createdAt: now,
    updatedAt: now,
  });

  await firestore.collection("publicProfiles").doc("sample-user-1").set({
    schemaVersion: 1,
    displayName: "Sample User",
    photoUrl: null,
    bio: "Emulator-only sample account — not a real person.",
    approximateAreaLabel: "Denver, CO",
    supporterBadge: false,
    createdAt: now,
    updatedAt: now,
  });

  // A second, Pro-entitled sample account for exercising Buzz-posting UI later.
  await firestore.collection("users").doc("sample-user-pro-1").set({
    schemaVersion: 1,
    email: "sample.pro.user@localbuzz.example",
    displayName: "Sample Pro User",
    photoUrl: null,
    roles: ["user"],
    onboardingComplete: true,
    accountStatus: "active",
    isBusinessOwner: false,
    createdAt: now,
    updatedAt: now,
    lastActiveAt: now,
  });

  await firestore.collection("publicProfiles").doc("sample-user-pro-1").set({
    schemaVersion: 1,
    displayName: "Sample Pro User",
    photoUrl: null,
    bio: "Emulator-only sample Pro account.",
    approximateAreaLabel: "Denver, CO",
    supporterBadge: true,
    createdAt: now,
    updatedAt: now,
  });
}

async function seedBusinesses(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();

  const businesses = [
    {
      id: "sample-business-verified-1",
      name: "Sample Corner Cafe (Demo)",
      category: "food",
      point: DENVER,
      status: "active",
      verificationStatus: "verified",
      verificationMethod: "manual",
      profileCompleteness: 80,
      createdDaysAgo: 10, // recent -> "New on LocalBuzz"
      phone: "+13035551000",
      websiteUrl: "https://samplecornercafe.example",
    },
    {
      id: "sample-business-unverified-1",
      name: "Sample New Bakery (Demo, Unverified)",
      category: "food",
      point: CLOSE,
      status: "draft",
      verificationStatus: "unverified",
      verificationMethod: null,
      profileCompleteness: 30,
      createdDaysAgo: 5,
      phone: null,
      websiteUrl: null,
    },
    {
      id: "sample-business-verified-2",
      name: "Sample Live Music Lounge (Demo)",
      category: "live_music",
      point: MODERATE,
      status: "active",
      verificationStatus: "verified",
      verificationMethod: "domain_email",
      profileCompleteness: 90,
      createdDaysAgo: 200, // old -> not "New on LocalBuzz"
      phone: "+13035552000",
      websiteUrl: "https://samplelivemusiclounge.example",
    },
    {
      id: "sample-business-verified-3",
      name: "Sample Community Market (Demo)",
      category: "community",
      point: FARTHER,
      status: "active",
      verificationStatus: "verified",
      verificationMethod: "manual",
      profileCompleteness: 70,
      createdDaysAgo: 45,
      phone: null,
      websiteUrl: "https://samplecommunitymarket.example",
    },
    {
      id: "sample-business-suspended-1",
      name: "Sample Suspended Business (Demo)",
      category: "food",
      point: NEAR,
      status: "suspended",
      verificationStatus: "verified",
      verificationMethod: "manual",
      profileCompleteness: 60,
      createdDaysAgo: 100,
      phone: null,
      websiteUrl: null,
    },
    {
      id: "sample-business-inactive-1",
      name: "Sample Inactive Business (Demo)",
      category: "outdoors",
      point: EDGE,
      status: "inactive",
      verificationStatus: "unverified",
      verificationMethod: null,
      profileCompleteness: 40,
      createdDaysAgo: 300,
      phone: null,
      websiteUrl: null,
    },
    {
      id: "sample-business-far-1",
      name: "Sample Distant City Business (Demo)",
      category: "food",
      point: OUTSIDE_RADIUS,
      status: "active",
      verificationStatus: "verified",
      verificationMethod: "manual",
      profileCompleteness: 85,
      createdDaysAgo: 2, // recent, but should never show up in a Denver-radius query
      phone: null,
      websiteUrl: null,
    },
  ];

  // Weekly hours for sample-business-verified-1 (Cafe) -- ordinary daytime
  // hours, Sunday closed -- exercises the normal open/closed calculation.
  const cafeHours = {
    timezone: "America/Denver",
    weekly: {
      monday: { closed: false, intervals: [{ opensAt: "07:00", closesAt: "18:00" }] },
      tuesday: { closed: false, intervals: [{ opensAt: "07:00", closesAt: "18:00" }] },
      wednesday: { closed: false, intervals: [{ opensAt: "07:00", closesAt: "18:00" }] },
      thursday: { closed: false, intervals: [{ opensAt: "07:00", closesAt: "18:00" }] },
      friday: { closed: false, intervals: [{ opensAt: "07:00", closesAt: "20:00" }] },
      saturday: { closed: false, intervals: [{ opensAt: "08:00", closesAt: "20:00" }] },
      sunday: { closed: true, intervals: [] },
    },
    specialHours: [],
  };
  // Weekly hours for sample-business-verified-2 (Live Music Lounge) --
  // includes a genuine overnight interval (Fri/Sat close after midnight) so
  // `BusinessHoursCalculator`/`BusinessOpenStatusFormatter`'s overnight-
  // interval handling has real seed data to exercise, not just unit tests.
  const loungeHours = {
    timezone: "America/Denver",
    weekly: {
      monday: { closed: true, intervals: [] },
      tuesday: { closed: true, intervals: [] },
      wednesday: { closed: false, intervals: [{ opensAt: "17:00", closesAt: "23:00" }] },
      thursday: { closed: false, intervals: [{ opensAt: "17:00", closesAt: "23:00" }] },
      friday: { closed: false, intervals: [{ opensAt: "17:00", closesAt: "02:00" }] },
      saturday: { closed: false, intervals: [{ opensAt: "17:00", closesAt: "02:00" }] },
      sunday: { closed: false, intervals: [{ opensAt: "16:00", closesAt: "22:00" }] },
    },
    specialHours: [],
  };
  const businessHoursById = {
    "sample-business-verified-1": cafeHours,
    "sample-business-verified-2": loungeHours,
    // Every other sample business intentionally keeps hours: null -- exercises
    // "Hours unavailable" (`sample-business-verified-3`, unverified/suspended/
    // inactive/far businesses never assumed closed just because hours are missing).
  };

  for (const business of businesses) {
    const createdAt = daysFromNow(now, -business.createdDaysAgo);
    await firestore.collection("businesses").doc(business.id).set({
      schemaVersion: 1,
      ownerUid: "sample-user-1",
      managerUids: [],
      name: business.name,
      normalizedName: business.name.toLowerCase(),
      slug: business.id,
      category: business.category,
      description: "Emulator-only sample business — not a real business.",
      email: null,
      phone: business.phone,
      websiteUrl: business.websiteUrl,
      socialLinks: {},
      address: {
        line1: "123 Sample St", line2: null, city: "Denver", state: "CO", postalCode: "80202", country: "US",
      },
      geo: new GeoPoint(business.point.latitude, business.point.longitude),
      geohash: encodeGeohash(business.point.latitude, business.point.longitude),
      city: "Denver",
      state: "CO",
      country: "US",
      timezone: "America/Denver",
      hours: businessHoursById[business.id] ?? null,
      logoUrl: null,
      coverImageUrl: null,
      verificationStatus: business.verificationStatus,
      verificationMethod: business.verificationMethod,
      status: business.status,
      profileCompleteness: business.profileCompleteness,
      createdAt,
      updatedAt: now,
      publishedAt: business.status === "active" ? createdAt : null,
    });
  }
}

async function seedEvents(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();
  const weekend = nextWeekendTimestamp(now);

  const events = [
    // Today, close, published -- exercises the "Happening Today" section.
    {
      id: "sample-event-today-food",
      title: "Sample Food Truck Friday (Demo)",
      category: "food",
      point: NEAR,
      startAt: hoursFromNow(now, 3),
      endAt: hoursFromNow(now, 6),
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 40,
    },
    // This weekend, published -- exercises "This Weekend".
    {
      id: "sample-event-weekend-music",
      title: "Sample Live Jazz Night (Demo)",
      category: "live_music",
      point: CLOSE,
      startAt: weekend,
      endAt: hoursFromNow(weekend, 3),
      status: "published",
      cost: { type: "fixed", minAmount: 15, maxAmount: null, currency: "USD", displayLabel: null },
      sponsored: false,
      popularityScore: 60,
    },
    {
      id: "sample-event-weekend-market",
      title: "Sample Farmers Market (Demo)",
      category: "community",
      point: MODERATE,
      startAt: weekend,
      endAt: null,
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 30,
    },
    // Future events across several categories/distances.
    {
      id: "sample-event-future-sports",
      title: "Sample Rec League Kickball (Demo)",
      category: "sports",
      point: FARTHER,
      startAt: daysFromNow(now, 5),
      endAt: hoursFromNow(daysFromNow(now, 5), 2),
      status: "published",
      cost: { type: "fixed", minAmount: 5, maxAmount: null, currency: "USD", displayLabel: null },
      sponsored: false,
      popularityScore: 20,
    },
    {
      id: "sample-event-future-family",
      title: "Sample Family Fun Day (Demo)",
      category: "family",
      point: MODERATE,
      startAt: daysFromNow(now, 6),
      endAt: null,
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 25,
    },
    {
      id: "sample-event-future-outdoors",
      title: "Sample Sunrise Hike (Demo)",
      category: "outdoors",
      point: EDGE,
      startAt: daysFromNow(now, 8),
      endAt: hoursFromNow(daysFromNow(now, 8), 3),
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 15,
    },
    {
      id: "sample-event-future-arts",
      title: "Sample Gallery Opening (Demo)",
      category: "arts_culture",
      point: CLOSE,
      startAt: daysFromNow(now, 10),
      endAt: null,
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 35,
    },
    {
      id: "sample-event-future-nightlife",
      title: "Sample Rooftop Trivia Night (Demo)",
      category: "nightlife",
      point: NEAR,
      startAt: daysFromNow(now, 2),
      endAt: hoursFromNow(daysFromNow(now, 2), 2),
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 45,
    },
    // Sponsored sample content -- exercises sponsored labeling/placement.
    {
      id: "sample-event-sponsored",
      title: "Sample Sponsored Grand Opening (Demo)",
      category: "food",
      point: MODERATE,
      startAt: hoursFromNow(now, 36),
      endAt: null,
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: true,
      popularityScore: 50,
    },
    // Overnight event -- starts before local midnight, ends after (Today-section edge case).
    {
      id: "sample-event-overnight",
      title: "Sample Late Night Dance Party (Demo)",
      category: "nightlife",
      point: CLOSE,
      startAt: hoursFromNow(now, 10),
      endAt: hoursFromNow(now, 15),
      status: "published",
      cost: { type: "range", minAmount: 10, maxAmount: 25, currency: "USD", displayLabel: null },
      sponsored: false,
      popularityScore: 55,
    },
    // Distant -- must never appear in a Denver-radius query.
    {
      id: "sample-event-far-away",
      title: "Sample Distant City Concert (Demo)",
      category: "live_music",
      point: OUTSIDE_RADIUS,
      startAt: hoursFromNow(now, 24),
      endAt: null,
      status: "published",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 10,
    },
    // Non-published statuses -- must never appear in any Home query.
    {
      id: "sample-event-expired",
      title: "Sample Expired Wine Tasting (Demo)",
      category: "food",
      point: NEAR,
      startAt: daysFromNow(now, -10),
      endAt: daysFromNow(now, -10),
      status: "expired",
      cost: { type: "fixed", minAmount: 20, maxAmount: null, currency: "USD", displayLabel: null },
      sponsored: false,
      popularityScore: 5,
    },
    {
      id: "sample-event-cancelled",
      title: "Sample Cancelled Block Party (Demo)",
      category: "community",
      point: CLOSE,
      startAt: hoursFromNow(now, 20),
      endAt: null,
      status: "cancelled",
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      sponsored: false,
      popularityScore: 5,
    },
    {
      id: "sample-event-draft",
      title: "Sample Draft Pop-Up (Demo)",
      category: "community",
      point: MODERATE,
      startAt: daysFromNow(now, 3),
      endAt: null,
      status: "draft",
      cost: { type: "unknown", minAmount: null, maxAmount: null, currency: null, displayLabel: null },
      sponsored: false,
      popularityScore: 0,
    },
    // Externally-discovered, source-backed -- exercises Event detail's
    // source-disclosure card (Chunk 6): never business-verified, always
    // shows "Verify event details before traveling or purchasing tickets."
    {
      id: "sample-event-source-backed",
      title: "Sample Downtown Street Fair (Demo)",
      category: "festival",
      point: CLOSE,
      startAt: daysFromNow(now, 4),
      endAt: hoursFromNow(daysFromNow(now, 4), 6),
      status: "published",
      cost: { type: "unknown", minAmount: null, maxAmount: null, currency: null, displayLabel: null },
      sponsored: false,
      popularityScore: 25,
      sourceType: "external",
      sourceUrl: "https://example.com/sample-source-calendar/street-fair",
      sourceName: "Sample External Events Calendar (Demo)",
      sourceConfidence: 0.7,
      verificationStatus: "source_backed",
    },
    // Fixed-price, ticketed, capacity-capped, age-restricted, not
    // family-friendly -- exercises every optional Event-detail field at once.
    {
      id: "sample-event-ticketed",
      title: "Sample Comedy Night 21+ (Demo)",
      category: "nightlife",
      point: NEAR,
      startAt: daysFromNow(now, 7),
      endAt: hoursFromNow(daysFromNow(now, 7), 2),
      status: "published",
      cost: { type: "fixed", minAmount: 22, maxAmount: null, currency: "USD", displayLabel: null },
      sponsored: false,
      popularityScore: 40,
      ticketUrl: "https://example.com/sample-tickets/comedy-night",
      capacity: 80,
      ageRestriction: "21+",
      familyFriendly: false,
    },
  ];

  for (const event of events) {
    const isExternal = event.sourceType === "external";
    await firestore.collection("events").doc(event.id).set({
      schemaVersion: 1,
      ownerUid: "sample-user-1",
      businessId: isExternal ? null : "sample-business-verified-1",
      organizerName: isExternal ? "Sample Downtown Business Association (Demo)" : null,
      title: event.title,
      normalizedTitle: event.title.toLowerCase(),
      description: "Emulator-only sample event — not a real event.",
      category: event.category,
      imageUrl: null,
      venueName: isExternal ? "Sample Downtown Plaza (Demo)" : "Sample Corner Cafe (Demo)",
      address: null,
      geo: new GeoPoint(event.point.latitude, event.point.longitude),
      geohash: encodeGeohash(event.point.latitude, event.point.longitude),
      city: "Denver",
      state: "CO",
      country: "US",
      timezone: "America/Denver",
      startAt: event.startAt,
      endAt: event.endAt,
      recurrence: null,
      cost: event.cost,
      ticketUrl: event.ticketUrl ?? null,
      familyFriendly: event.familyFriendly ?? true,
      ageRestriction: event.ageRestriction ?? null,
      capacity: event.capacity ?? null,
      sourceType: event.sourceType ?? "business",
      sourceUrl: event.sourceUrl ?? null,
      sourceName: event.sourceName ?? null,
      sourceRetrievedAt: event.sourceType === "external" ? now : null,
      sourceConfidence: event.sourceConfidence ?? null,
      verificationStatus: event.verificationStatus ?? "business_verified",
      status: event.status,
      sponsored: event.sponsored,
      popularityScore: event.popularityScore,
      createdAt: now,
      updatedAt: now,
      publishedAt: event.status === "published" ? now : null,
      cancelledAt: event.status === "cancelled" ? now : null,
    });
  }
}

async function seedSpecials(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();

  const specials = [
    {
      id: "sample-special-happy-hour",
      title: "Sample Happy Hour (Demo)",
      point: NEAR,
      startsAt: hoursFromNow(now, -2),
      expiresAt: daysFromNow(now, 5),
      originalPrice: 12,
      offerPrice: 8,
      sponsored: false,
      popularityScore: 30,
      status: "published",
      couponCode: "SAMPLE10",
      redemptionUrl: "https://example.com/sample-redeem/happy-hour",
    },
    // Expires later today -- exercises the "Ends today" urgency label
    // (`SpecialExpirationFormatter`) without needing a real countdown timer.
    {
      id: "sample-special-expiring-today",
      title: "Sample Expiring Today Taco Deal (Demo)",
      point: CLOSE,
      startsAt: hoursFromNow(now, -6),
      expiresAt: hoursFromNow(now, 4),
      originalPrice: 9,
      offerPrice: 6,
      sponsored: false,
      popularityScore: 35,
      status: "published",
      couponCode: null,
      redemptionUrl: null,
    },
    {
      id: "sample-special-pastries",
      title: "Sample 20% Off Pastries (Demo)",
      point: CLOSE,
      startsAt: hoursFromNow(now, -1),
      expiresAt: daysFromNow(now, 14),
      originalPrice: 10,
      offerPrice: 8,
      sponsored: false,
      popularityScore: 20,
      status: "published",
    },
    {
      id: "sample-special-sponsored",
      title: "Sample Sponsored Weekend Brunch (Demo)",
      point: MODERATE,
      startsAt: hoursFromNow(now, -1),
      expiresAt: daysFromNow(now, 3),
      originalPrice: 25,
      offerPrice: 18,
      sponsored: true,
      popularityScore: 50,
      status: "published",
    },
    {
      id: "sample-special-free",
      title: "Sample Free Appetizer With Entree (Demo)",
      point: FARTHER,
      startsAt: hoursFromNow(now, -3),
      expiresAt: daysFromNow(now, 20),
      originalPrice: null,
      offerPrice: 0,
      sponsored: false,
      popularityScore: 10,
      status: "published",
    },
    {
      id: "sample-special-far-away",
      title: "Sample Distant City Discount (Demo)",
      point: OUTSIDE_RADIUS,
      startsAt: hoursFromNow(now, -1),
      expiresAt: daysFromNow(now, 7),
      originalPrice: 15,
      offerPrice: 10,
      sponsored: false,
      popularityScore: 5,
      status: "published",
    },
    // Non-published statuses -- must never appear in any Home query.
    {
      id: "sample-special-expired",
      title: "Sample Expired Discount (Demo)",
      point: EDGE,
      startsAt: daysFromNow(now, -20),
      expiresAt: daysFromNow(now, -5),
      originalPrice: 20,
      offerPrice: 15,
      sponsored: false,
      popularityScore: 0,
      status: "expired",
    },
    {
      id: "sample-special-draft",
      title: "Sample Draft Punch Card Deal (Demo)",
      point: MODERATE,
      startsAt: now,
      expiresAt: daysFromNow(now, 30),
      originalPrice: null,
      offerPrice: null,
      sponsored: false,
      popularityScore: 0,
      status: "draft",
    },
  ];

  for (const special of specials) {
    await firestore.collection("specials").doc(special.id).set({
      schemaVersion: 1,
      ownerUid: "sample-user-1",
      businessId: "sample-business-verified-1",
      title: special.title,
      normalizedTitle: special.title.toLowerCase(),
      description: "Emulator-only sample special — not a real offer.",
      imageUrl: null,
      originalPrice: special.originalPrice,
      offerPrice: special.offerPrice,
      currency: "USD",
      couponCode: special.couponCode ?? null,
      terms: "Emulator-only sample terms: one per customer, dine-in only.",
      startsAt: special.startsAt,
      expiresAt: special.expiresAt,
      redemptionUrl: special.redemptionUrl ?? null,
      redemptionInstructions: "Show this screen at checkout (sample only).",
      inStore: true,
      online: false,
      quantityCap: null,
      address: null,
      geo: new GeoPoint(special.point.latitude, special.point.longitude),
      geohash: encodeGeohash(special.point.latitude, special.point.longitude),
      city: "Denver",
      state: "CO",
      country: "US",
      timezone: "America/Denver",
      status: special.status,
      sponsored: special.sponsored,
      popularityScore: special.popularityScore,
      createdAt: now,
      updatedAt: now,
      publishedAt: special.status === "published" ? now : null,
    });
  }
}

async function seedBuzz(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();

  await firestore.collection("buzzChannels").doc("sample-channel-denver").set({
    schemaVersion: 1,
    name: "Denver, CO — The Buzz (Sample)",
    locationLabel: "Denver, CO",
    city: "Denver",
    state: "CO",
    country: "US",
    center: new GeoPoint(DENVER.latitude, DENVER.longitude),
    geohash: DENVER_GEOHASH,
    radiusMiles: 25,
    status: "active",
    slowModeSeconds: 0,
    minimumAccountAgeHours: 0,
    createdAt: now,
    updatedAt: now,
  });

  await firestore
    .collection("buzzChannels")
    .doc("sample-channel-denver")
    .collection("messages")
    .doc("sample-message-1")
    .set({
      schemaVersion: 1,
      authorUid: "sample-user-1",
      text: "Welcome to the sample Denver Buzz channel! (emulator-only message)",
      imageUrl: null,
      replyToMessageId: null,
      reactionCounts: {},
      moderationStatus: "approved",
      moderationLabels: [],
      createdAt: now,
      editedAt: null,
      deletedAt: null,
    });
}

async function seedTrip(firestore, Timestamp) {
  const now = Timestamp.now();

  await firestore.collection("trips").doc("sample-trip-1").set({
    schemaVersion: 1,
    ownerUid: "sample-user-1",
    name: "Sample Denver Weekend (Demo)",
    destinationLabel: "Denver, CO",
    destinationGeo: null,
    destinationGeohash: null,
    destinationCity: "Denver",
    destinationState: "CO",
    destinationCountry: "US",
    timezone: "America/Denver",
    startDate: "2026-08-01",
    endDate: "2026-08-03",
    interests: ["food", "live_music"],
    travelerType: null,
    budget: "$$",
    pace: "balanced",
    transportMode: "walking",
    status: "active",
    createdAt: now,
    updatedAt: now,
  });

  const items = [
    { id: "sample-trip-1-item-1", title: "Sample dinner at Corner Cafe (Demo)", sortOrder: 0, date: "2026-08-01" },
    { id: "sample-trip-1-item-2", title: "Sample farmers market visit (Demo)", sortOrder: 1, date: "2026-08-02" },
  ];
  for (const item of items) {
    await firestore.collection("trips").doc("sample-trip-1").collection("items").doc(item.id).set({
      schemaVersion: 1,
      type: "custom",
      eventId: null,
      externalEventSnapshot: null,
      title: item.title,
      date: item.date,
      startTime: null,
      endTime: null,
      timezone: "America/Denver",
      venueName: null,
      address: null,
      geo: null,
      costLabel: null,
      sourceType: "user_submitted",
      sourceUrl: null,
      sourceName: null,
      verificationStatus: "unverified",
      notes: "Emulator-only sample itinerary item.",
      sortOrder: item.sortOrder,
      isFixed: false,
      createdAt: now,
      updatedAt: now,
    });
  }
}

async function seedEntitlements(firestore, Timestamp) {
  const now = Timestamp.now();

  await firestore.collection("entitlements").doc("sample-user-1").set({
    schemaVersion: 1,
    revenueCatAppUserId: null,
    activeEntitlements: [],
    productIds: [],
    purchaseSource: null,
    latestEventType: null,
    expirationDates: {},
    willRenew: false,
    billingIssueDetectedAt: null,
    lastSyncedAt: now,
  });

  await firestore.collection("entitlements").doc("sample-user-pro-1").set({
    schemaVersion: 1,
    revenueCatAppUserId: "sample-revenuecat-id",
    activeEntitlements: ["pro"],
    productIds: ["pro_monthly"],
    purchaseSource: "play_store",
    latestEventType: "INITIAL_PURCHASE",
    expirationDates: { pro_monthly: Timestamp.fromMillis(now.toMillis() + 30 * 24 * 60 * 60 * 1000) },
    willRenew: true,
    billingIssueDetectedAt: null,
    lastSyncedAt: now,
  });
}

/**
 * `users/{uid}/savedItems/{entityType}_{entityId}` (Chunk 6) — deterministic
 * IDs matching `FirestorePaths.savedItemId`. Seeds saves under BOTH sample
 * users so the Saved Items screen has real content to render, including one
 * deliberately-unavailable case: `sample-user-pro-1` (not the owner) saves
 * `sample-event-draft`, which stays owner-only-readable, so the Saved
 * screen must render it as "This item is no longer available" rather than
 * crashing or silently dropping it.
 */
async function seedSavedItems(firestore, Timestamp) {
  const now = Timestamp.now();

  async function save(uid, entityType, entityId) {
    const id = `${entityType}_${entityId}`;
    await firestore.collection("users").doc(uid).collection("savedItems").doc(id).set({
      schemaVersion: 1,
      entityType,
      entityId,
      createdAt: now,
    });
  }

  await save("sample-user-1", "event", "sample-event-today-food");
  await save("sample-user-1", "event", "sample-event-cancelled");
  await save("sample-user-1", "special", "sample-special-happy-hour");
  await save("sample-user-1", "special", "sample-special-expired");
  await save("sample-user-1", "business", "sample-business-verified-2");

  await save("sample-user-pro-1", "event", "sample-event-weekend-music");
  await save("sample-user-pro-1", "special", "sample-special-expiring-today");
  await save("sample-user-pro-1", "business", "sample-business-verified-1");
  // Deliberately unavailable: sample-user-pro-1 doesn't own this draft event.
  await save("sample-user-pro-1", "event", "sample-event-draft");
}

async function seedAppConfig(firestore, Timestamp) {
  await firestore.collection("appConfig").doc("categories").set({
    schemaVersion: 1,
    isPublic: true,
    categories: [
      "food", "live_music", "nightlife", "sports", "family", "outdoors",
      "arts_culture", "shopping", "community", "festival", "wellness", "travel", "other",
    ],
    updatedAt: Timestamp.now(),
  });
}

async function main() {
  assertEmulatorEnv();

  const projectId = process.env.GCLOUD_PROJECT || "demo-localbuzz";
  admin.initializeApp({ projectId });
  const firestore = admin.firestore();
  const { GeoPoint, Timestamp } = admin.firestore;

  await seedUsersAndProfiles(firestore, GeoPoint, Timestamp);
  await seedBusinesses(firestore, GeoPoint, Timestamp);
  await seedEvents(firestore, GeoPoint, Timestamp);
  await seedSpecials(firestore, GeoPoint, Timestamp);
  await seedBuzz(firestore, GeoPoint, Timestamp);
  await seedTrip(firestore, Timestamp);
  await seedEntitlements(firestore, Timestamp);
  await seedAppConfig(firestore, Timestamp);
  await seedSavedItems(firestore, Timestamp);

  const seededAt = new Date().toISOString();
  await firestore.collection("_emulatorSeed").doc("marker").set({
    label: "LocalBuzz emulator-only seed data — never present in a real project",
    seededAt,
  });

  console.log(`Seeded LocalBuzz sample dataset into project "${projectId}" at ${seededAt}.`);
  console.log("All seeded public content is clearly labeled Sample/Demo — see functions/scripts/seed-emulator-data.js.");
}

main().catch((error) => {
  console.error("Emulator seeding failed:", error instanceof Error ? error.message : error);
  process.exitCode = 1;
});
