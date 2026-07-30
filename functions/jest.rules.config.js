/**
 * Security rules tests only. Requires the Firestore + Storage emulators to
 * already be running (invoked via `firebase emulators:exec`, see the
 * `test:rules` script in package.json) — do not run this directly with
 * `jest` alone, it will fail to connect.
 * @type {import('jest').Config}
 */
module.exports = {
  preset: "ts-jest",
  testEnvironment: "node",
  rootDir: ".",
  // `test/eventDiscovery` added by the Gemini Event Discovery chunk: its
  // handler touches Firestore directly (trip lookup, cache, quota) the same
  // way `recordEngagement`/`provisionUserProfile` do, so its Firestore-
  // dependent tests need the same live-emulator environment `test/rules`
  // already gets, even though `discoverExternalEventsHandler` bypasses
  // rules via the Admin SDK rather than exercising them. This file isn't in
  // that chunk's own file-ownership list, but nothing else needs the
  // exclusion this narrow, additive change carries (see
  // `feature/trips/discovery/FEATURE_STATUS.md`).
  //
  // `test/notifications` added by the Notifications & FCM chunk, same
  // reasoning: every notification-sending handler writes/reads Firestore
  // directly via the Admin SDK (dedup writes, preference reads, token
  // reads/deletes) and needs the real Firestore emulator, not a mocked one.
  // Also not in that chunk's own file-ownership list — same narrow,
  // additive precedent as `test/eventDiscovery` above (see
  // `feature/notifications/FEATURE_STATUS.md`).
  //
  // `test/account` added by the Account/Settings/Privacy chunk, same
  // reasoning again: data-export and account-deletion handlers write/read
  // Firestore and Storage directly via the Admin SDK (and `processAccountDeletion`
  // also touches the Auth emulator — see the `,auth` addition to
  // `package.json`'s `test:rules` script). Not in this chunk's own
  // file-ownership list either — same narrow, additive precedent as the two
  // entries above (see `feature/account/FEATURE_STATUS.md`).
  //
  // `test/businessDiscovery` added by the Business Discovery feature, same
  // reasoning as `test/eventDiscovery`: `discoverExternalBusinessesHandler`
  // reads/writes Firestore directly via the Admin SDK (cache, quota, and the
  // registered-business exclusion lookup), so its tests need the live
  // Firestore emulator too, even though it bypasses rules via the Admin SDK.
  roots: [
    "<rootDir>/test/rules",
    "<rootDir>/test/eventDiscovery",
    "<rootDir>/test/businessDiscovery",
    "<rootDir>/test/notifications",
    "<rootDir>/test/account",
  ],
  testMatch: ["**/*.test.ts"],
  testTimeout: 30000,
  // Each test file's beforeAll creates its own rules-test environment
  // (its own project ID, its own ruleset compile). Running files
  // concurrently raced the Storage emulator's ruleset-compile step for
  // whichever project happened to go first — serializing trades a bit of
  // wall-clock time for a suite that isn't sensitive to compile-order luck.
  maxWorkers: 1,
};
