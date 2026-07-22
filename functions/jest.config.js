/**
 * Default Jest config: fast, no-network unit tests only (e.g.
 * healthCheck.test.ts). Security rules tests live under test/rules/ and run
 * separately via `npm run test:rules`, which requires the Firestore/Storage
 * emulators — see jest.rules.config.js.
 * @type {import('jest').Config}
 */
module.exports = {
  preset: "ts-jest",
  testEnvironment: "node",
  rootDir: ".",
  roots: ["<rootDir>/src", "<rootDir>/test"],
  testMatch: ["**/*.test.ts"],
  testPathIgnorePatterns: ["/node_modules/", "<rootDir>/test/rules/"],
  clearMocks: true,
};
