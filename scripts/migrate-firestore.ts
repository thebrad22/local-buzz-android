/**
 * LocalBuzz Firestore migration framework — placeholder.
 *
 * No real migrations exist yet: every document this chunk writes has
 * `schemaVersion: 1` (see DATA_MODEL.md), so there is nothing to migrate
 * from. This file exists to establish the *shape* future migrations follow,
 * and its safety guardrails, before any migration is actually needed:
 *
 *   - Every migration is a plain object in the `MIGRATIONS` array below:
 *     { collection, fromVersion, toVersion, migrateDoc(data) => data }.
 *   - Migrations run through the Admin SDK (or a Cloud Function), never
 *     through a client — clients never perform privileged broad rewrites.
 *   - This script requires an explicit `--project <id>` AND `--confirm`
 *     flag. Missing either aborts before touching any data — there is no
 *     implicit "current project" fallback and no environment variable can
 *     substitute for `--confirm`.
 *   - Never invoked automatically: not wired into `npm run build`,
 *     `deploy-backend.sh`, app startup, or any CI step. It only ever runs
 *     when a human explicitly invokes it with both flags.
 *
 * Run with (requires Node 22.6+ for native TS support):
 *   node --experimental-strip-types scripts/migrate-firestore.ts \
 *     --project <firebase-project-id> --confirm
 *
 * Add `--dry-run` to see what a migration *would* do without writing
 * anything — always do this before a real run against a real project.
 */

interface Migration {
  readonly collection: string;
  readonly fromVersion: number;
  readonly toVersion: number;
  readonly description: string;
  /** Pure transform — given the old document data, return the new shape. */
  migrateDoc(data: Record<string, unknown>): Record<string, unknown>;
}

// Empty on purpose — see the file doc comment. Add entries here when a
// real schema change needs migrating (e.g. `{ collection: "events",
// fromVersion: 1, toVersion: 2, description: "...", migrateDoc: (d) => ({
// ...d, newField: computeDefault(d) }) }`).
const MIGRATIONS: readonly Migration[] = [];

interface ParsedArgs {
  readonly projectId: string | null;
  readonly confirm: boolean;
  readonly dryRun: boolean;
}

function parseArgs(argv: readonly string[]): ParsedArgs {
  let projectId: string | null = null;
  let confirm = false;
  let dryRun = false;

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--project") {
      projectId = argv[i + 1] ?? null;
      i++;
    } else if (arg === "--confirm") {
      confirm = true;
    } else if (arg === "--dry-run") {
      dryRun = true;
    }
  }

  return { projectId, confirm, dryRun };
}

async function main(): Promise<void> {
  const args = parseArgs(process.argv.slice(2));

  if (!args.projectId) {
    console.error("Refusing to run: missing required --project <firebase-project-id> flag.");
    process.exitCode = 1;
    return;
  }

  if (!args.dryRun && !args.confirm) {
    console.error(
      `Refusing to run against project "${args.projectId}" without --confirm ` +
        "(add --dry-run instead if you just want to preview what would happen).",
    );
    process.exitCode = 1;
    return;
  }

  if (MIGRATIONS.length === 0) {
    console.log(
      `No migrations registered — every LocalBuzz collection is currently at schemaVersion 1. ` +
        `Nothing to do for project "${args.projectId}".`,
    );
    return;
  }

  console.log(`${args.dryRun ? "[dry run] " : ""}Target project: ${args.projectId}`);
  for (const migration of MIGRATIONS) {
    console.log(
      `${args.dryRun ? "[dry run] " : ""}Would migrate ${migration.collection} ` +
        `v${migration.fromVersion} -> v${migration.toVersion}: ${migration.description}`,
    );
    // Real execution (Admin SDK batched reads/writes, schemaVersion-gated
    // per document, progress logging) is implemented once the first real
    // migration is registered above — deliberately not built speculatively
    // ahead of an actual schema change.
  }
}

main().catch((error) => {
  console.error("Migration script failed:", error instanceof Error ? error.message : error);
  process.exitCode = 1;
});
