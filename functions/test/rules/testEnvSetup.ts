/**
 * Shared Firestore + Storage rules-test environment setup. Not itself a
 * test file (no `.test.ts` suffix, so Jest's `testMatch` skips it) — each
 * `*.rules.test.ts` file calls [createRulesTestEnv] in its own `beforeAll`.
 */
import * as fs from "fs";
import * as path from "path";
import { initializeTestEnvironment, type RulesTestEnvironment } from "@firebase/rules-unit-testing";

const REPO_ROOT = path.resolve(__dirname, "../../..");

export async function createRulesTestEnv(projectId: string): Promise<RulesTestEnvironment> {
  return initializeTestEnvironment({
    projectId,
    firestore: {
      rules: fs.readFileSync(path.join(REPO_ROOT, "firestore.rules"), "utf8"),
      host: "localhost",
      port: 8080,
    },
    storage: {
      rules: fs.readFileSync(path.join(REPO_ROOT, "storage.rules"), "utf8"),
      host: "localhost",
      port: 9199,
    },
  });
}
