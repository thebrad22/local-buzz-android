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
  roots: ["<rootDir>/test/rules"],
  testMatch: ["**/*.test.ts"],
  testTimeout: 30000,
  // Each test file's beforeAll creates its own rules-test environment
  // (its own project ID, its own ruleset compile). Running files
  // concurrently raced the Storage emulator's ruleset-compile step for
  // whichever project happened to go first — serializing trades a bit of
  // wall-clock time for a suite that isn't sensitive to compile-order luck.
  maxWorkers: 1,
};
