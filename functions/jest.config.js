/**
 * Default Jest config: fast, no-network unit tests only (e.g.
 * healthCheck.test.ts). Security rules tests live under test/rules/ and run
 * separately via `npm run test:rules`, which requires the Firestore/Storage
 * emulators — see jest.rules.config.js.
 *
 * `test/eventDiscovery`, `test/businessDiscovery`, `test/notifications`, and
 * `test/account` are also excluded here — each is a directory
 * `jest.rules.config.js` already claims for its own live-emulator-only
 * tests (see that file's doc comment for the per-chunk reasoning), so
 * running plain `npm test` against them fails with a connection error
 * rather than a real code problem. Found by actually running `npm test` and
 * seeing all 24 failures resolve to exactly these directories — a
 * pre-existing gap this chunk's own new `test/account` tests also hit, not
 * something specific to any one chunk. Fixing it here (rather than only for
 * `test/account`) benefits all of them; each of their own
 * `FEATURE_STATUS.md`/`INTEGRATION_REQUIREMENTS.md` should be updated to
 * stop flagging it as still-open once reviewed together.
 * @type {import('jest').Config}
 */
module.exports = {
  preset: "ts-jest",
  testEnvironment: "node",
  rootDir: ".",
  roots: ["<rootDir>/src", "<rootDir>/test"],
  testMatch: ["**/*.test.ts"],
  testPathIgnorePatterns: [
    "/node_modules/",
    "<rootDir>/test/rules/",
    "<rootDir>/test/eventDiscovery/",
    "<rootDir>/test/businessDiscovery/",
    "<rootDir>/test/notifications/",
    "<rootDir>/test/account/",
  ],
  clearMocks: true,
};
