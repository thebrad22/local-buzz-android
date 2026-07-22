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

  await firestore.collection("businesses").doc("sample-business-verified-1").set({
    schemaVersion: 1,
    ownerUid: "sample-user-1",
    managerUids: [],
    name: "Sample Corner Cafe (Demo)",
    normalizedName: "sample corner cafe (demo)",
    slug: "sample-corner-cafe-demo",
    category: "food",
    description: "Emulator-only sample business — not a real cafe.",
    email: "hello@samplecornercafe.example",
    phone: null,
    websiteUrl: null,
    socialLinks: {},
    address: { line1: "123 Sample St", line2: null, city: "Denver", state: "CO", postalCode: "80202", country: "US" },
    geo: new GeoPoint(DENVER.latitude, DENVER.longitude),
    geohash: DENVER_GEOHASH,
    city: "Denver",
    state: "CO",
    country: "US",
    timezone: "America/Denver",
    hours: null,
    logoUrl: null,
    coverImageUrl: null,
    verificationStatus: "verified",
    verificationMethod: "manual",
    status: "active",
    profileCompleteness: 80,
    createdAt: now,
    updatedAt: now,
    publishedAt: now,
  });

  const unverifiedLat = DENVER.latitude + 0.01;
  const unverifiedLon = DENVER.longitude + 0.01;
  await firestore.collection("businesses").doc("sample-business-unverified-1").set({
    schemaVersion: 1,
    ownerUid: "sample-user-1",
    managerUids: [],
    name: "Sample New Bakery (Demo, Unverified)",
    normalizedName: "sample new bakery (demo, unverified)",
    slug: "sample-new-bakery-demo",
    category: "food",
    description: "Emulator-only sample business awaiting verification.",
    email: null,
    phone: null,
    websiteUrl: null,
    socialLinks: {},
    address: null,
    geo: new GeoPoint(unverifiedLat, unverifiedLon),
    geohash: encodeGeohash(unverifiedLat, unverifiedLon),
    city: "Denver",
    state: "CO",
    country: "US",
    timezone: "America/Denver",
    hours: null,
    logoUrl: null,
    coverImageUrl: null,
    verificationStatus: "unverified",
    verificationMethod: null,
    status: "draft",
    profileCompleteness: 30,
    createdAt: now,
    updatedAt: now,
    publishedAt: null,
  });
}

async function seedEvents(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();
  const events = [
    { id: "sample-event-1", title: "Sample Food Truck Friday (Demo)", category: "food", hoursFromNow: 24 },
    { id: "sample-event-2", title: "Sample Live Jazz Night (Demo)", category: "live_music", hoursFromNow: 48 },
    { id: "sample-event-3", title: "Sample Farmers Market (Demo)", category: "community", hoursFromNow: 72 },
  ];

  for (const event of events) {
    const startAt = Timestamp.fromMillis(now.toMillis() + event.hoursFromNow * 60 * 60 * 1000);
    await firestore.collection("events").doc(event.id).set({
      schemaVersion: 1,
      ownerUid: "sample-user-1",
      businessId: "sample-business-verified-1",
      organizerName: null,
      title: event.title,
      normalizedTitle: event.title.toLowerCase(),
      description: "Emulator-only sample event — not a real event.",
      category: event.category,
      imageUrl: null,
      venueName: "Sample Corner Cafe (Demo)",
      address: null,
      geo: new GeoPoint(DENVER.latitude, DENVER.longitude),
      geohash: DENVER_GEOHASH,
      city: "Denver",
      state: "CO",
      country: "US",
      timezone: "America/Denver",
      startAt,
      endAt: null,
      recurrence: null,
      cost: { type: "free", minAmount: null, maxAmount: null, currency: null, displayLabel: "Free" },
      ticketUrl: null,
      familyFriendly: true,
      ageRestriction: null,
      capacity: null,
      sourceType: "business",
      sourceUrl: null,
      sourceName: null,
      sourceRetrievedAt: null,
      sourceConfidence: null,
      verificationStatus: "business_verified",
      status: "published",
      sponsored: false,
      popularityScore: 0,
      createdAt: now,
      updatedAt: now,
      publishedAt: now,
      cancelledAt: null,
    });
  }
}

async function seedSpecials(firestore, GeoPoint, Timestamp) {
  const now = Timestamp.now();
  const specials = [
    { id: "sample-special-1", title: "Sample Happy Hour (Demo)", daysUntilExpiry: 7 },
    { id: "sample-special-2", title: "Sample 20% Off Pastries (Demo)", daysUntilExpiry: 14 },
  ];

  for (const special of specials) {
    const expiresAt = Timestamp.fromMillis(now.toMillis() + special.daysUntilExpiry * 24 * 60 * 60 * 1000);
    await firestore.collection("specials").doc(special.id).set({
      schemaVersion: 1,
      ownerUid: "sample-user-1",
      businessId: "sample-business-verified-1",
      title: special.title,
      normalizedTitle: special.title.toLowerCase(),
      description: "Emulator-only sample special — not a real offer.",
      imageUrl: null,
      originalPrice: 10,
      offerPrice: 8,
      currency: "USD",
      couponCode: null,
      terms: null,
      startsAt: now,
      expiresAt,
      redemptionUrl: null,
      redemptionInstructions: "Show this screen at checkout (sample only).",
      inStore: true,
      online: false,
      quantityCap: null,
      address: null,
      geo: new GeoPoint(DENVER.latitude, DENVER.longitude),
      geohash: DENVER_GEOHASH,
      city: "Denver",
      state: "CO",
      country: "US",
      timezone: "America/Denver",
      status: "published",
      sponsored: false,
      popularityScore: 0,
      createdAt: now,
      updatedAt: now,
      publishedAt: now,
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
