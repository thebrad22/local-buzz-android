/**
 * LocalBuzz admin/moderator custom-claim assignment — the tool that fills
 * the gap SECURITY.md §9 and PROJECT_STATE.md have flagged since Chunk 3/4:
 * "nothing in this repo currently grants the `admin`/`moderator` custom
 * claims `firestore.rules` checks for — those claims must be set manually
 * via the Admin SDK/Console until a trusted Function exists." This is that
 * trusted tool — a standalone CLI, not a callable, since a callable that
 * grants admin access can't itself require an existing admin caller (the
 * bootstrap problem: the very first admin has to come from somewhere).
 *
 * Follows `scripts/migrate-firestore.ts`'s exact safety-guardrail shape:
 *   - Requires an explicit `--project <firebase-project-id>` AND `--confirm`
 *     flag before touching real Auth state. Missing either aborts before
 *     doing anything — no implicit "current project" fallback, no
 *     environment variable can substitute for `--confirm`.
 *   - `--dry-run` previews the exact claim change without writing it.
 *   - Never invoked automatically: not wired into `npm run build`,
 *     `deploy-backend.sh`, app startup, or any CI step.
 *   - Refuses when `--project` looks like an emulator/demo project (starts
 *     with `demo-`) together with `--confirm` — that combination is
 *     nonsensical (the emulator's Auth doesn't need custom claims assigned
 *     this way; sign in as a test user with claims baked into the seed
 *     data instead) and almost always means a copy-pasted command meant
 *     for a different project.
 *
 * Requires a Firebase UID (never an email — emails can change/be reused;
 * look the UID up in the Firebase Console's Authentication tab first) and
 * real Application Default Credentials for the target project (run
 * `gcloud auth application-default login` first, or set
 * `GOOGLE_APPLICATION_CREDENTIALS` to a service-account key with the
 * Firebase Admin role) — this script never accepts or reads a raw
 * credential file path itself, only what ADC already resolves.
 *
 * Every successful assign/revoke writes an `adminAuditLogs` entry via the
 * Admin SDK (bypasses `firestore.rules`, same as every other admin write in
 * this chunk) so the very first grant is auditable too, not just
 * everything that happens afterward through the app.
 *
 * IMPORTANT — token refresh: an already-signed-in client does not see a
 * new custom claim until it gets a fresh ID token. The Android app must
 * call `getIdToken(true)` (force refresh) — or the user must fully sign
 * out and back in — before an admin/moderator claim just granted here
 * takes effect client-side. `firestore.rules`/backend callables always see
 * the change immediately regardless, since they read the token presented
 * on each request.
 *
 * Run from the `functions/` directory so Node resolves `firebase-admin`
 * from `functions/node_modules` (there is no root-level `package.json` in
 * this repo — see `functions/node_modules`, the only place that dependency
 * is installed):
 *
 *   cd functions
 *   NODE_PATH=node_modules node --experimental-strip-types \
 *     ../scripts/admin/assign-admin.ts \
 *     --project <firebase-project-id> --uid <firebase-uid> --role admin --confirm
 *
 * On Windows PowerShell:
 *   cd functions
 *   $env:NODE_PATH = "node_modules"
 *   node --experimental-strip-types ../scripts/admin/assign-admin.ts `
 *     --project <firebase-project-id> --uid <firebase-uid> --role admin --confirm
 *
 * Add `--revoke` to remove the role instead of granting it. `--role` must
 * be `admin` or `moderator` — granting `admin` implies `moderator` per
 * `firestore.rules`' `isModerator() { return hasRole('moderator') ||
 * isAdmin(); }`, so a plain admin grant does not also set a separate
 * `moderator: true` claim (redundant — `isModerator()` already covers it).
 */

interface ParsedArgs {
  readonly projectId: string | null;
  readonly uid: string | null;
  readonly role: "admin" | "moderator" | null;
  readonly revoke: boolean;
  readonly confirm: boolean;
  readonly dryRun: boolean;
}

function parseArgs(argv: readonly string[]): ParsedArgs {
  let projectId: string | null = null;
  let uid: string | null = null;
  let role: "admin" | "moderator" | null = null;
  let revoke = false;
  let confirm = false;
  let dryRun = false;

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--project") {
      projectId = argv[i + 1] ?? null;
      i++;
    } else if (arg === "--uid") {
      uid = argv[i + 1] ?? null;
      i++;
    } else if (arg === "--role") {
      const value = argv[i + 1] ?? "";
      role = value === "admin" || value === "moderator" ? value : null;
      i++;
    } else if (arg === "--revoke") {
      revoke = true;
    } else if (arg === "--confirm") {
      confirm = true;
    } else if (arg === "--dry-run") {
      dryRun = true;
    }
  }

  return { projectId, uid, role, revoke, confirm, dryRun };
}

async function main(): Promise<void> {
  const args = parseArgs(process.argv.slice(2));

  if (!args.projectId) {
    console.error("Refusing to run: missing required --project <firebase-project-id> flag.");
    process.exitCode = 1;
    return;
  }
  if (!args.uid) {
    console.error("Refusing to run: missing required --uid <firebase-uid> flag (use a UID, never an email).");
    process.exitCode = 1;
    return;
  }
  if (!args.role) {
    console.error('Refusing to run: missing or invalid --role flag — must be exactly "admin" or "moderator".');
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
  if (args.projectId.startsWith("demo-") && args.confirm) {
    console.error(
      `Refusing to run: "${args.projectId}" looks like an emulator/demo project id. ` +
        "This script is for real Firebase projects only — the Auth emulator doesn't need " +
        "custom claims assigned this way (bake them into your emulator seed data instead). " +
        "If this really is intentional, this script still refuses; use the Admin SDK directly " +
        "against the emulator in a throwaway script instead.",
    );
    process.exitCode = 1;
    return;
  }

  const action = args.revoke ? "revoke" : "grant";
  console.log(`${args.dryRun ? "[dry run] " : ""}Project: ${args.projectId}`);
  console.log(`${args.dryRun ? "[dry run] " : ""}Target UID: ${args.uid}`);
  console.log(`${args.dryRun ? "[dry run] " : ""}Action: ${action} "${args.role}"`);

  if (args.dryRun) {
    console.log("[dry run] No changes made. Re-run with --confirm (and without --dry-run) to apply.");
    return;
  }

  // Imported lazily, after every guardrail above has already passed, so a
  // missing/misconfigured `firebase-admin` install (or missing ADC) never
  // masks a simpler flag-usage mistake with a confusing stack trace.
  const { initializeApp, applicationDefault } = await import("firebase-admin/app");
  const { getAuth } = await import("firebase-admin/auth");
  const { getFirestore, FieldValue } = await import("firebase-admin/firestore");

  const app = initializeApp({ credential: applicationDefault(), projectId: args.projectId });
  const auth = getAuth(app);
  const firestore = getFirestore(app);

  const userRecord = await auth.getUser(args.uid);
  const existingClaims = { ...(userRecord.customClaims ?? {}) };
  const beforeSummary = `admin=${existingClaims.admin === true}, moderator=${existingClaims.moderator === true}`;

  // Preserve every unrelated existing claim — never overwrite the whole
  // claims object, only the one key this invocation targets.
  const nextClaims = { ...existingClaims };
  if (args.revoke) {
    delete nextClaims[args.role];
  } else {
    nextClaims[args.role] = true;
  }

  await auth.setCustomUserClaims(args.uid, nextClaims);

  const afterSummary = `admin=${nextClaims.admin === true}, moderator=${nextClaims.moderator === true}`;

  await firestore.collection("adminAuditLogs").add({
    schemaVersion: 1,
    actorUid: `cli:assign-admin.ts:${process.env.USER ?? process.env.USERNAME ?? "unknown"}`,
    actorRoles: ["admin"],
    actionType: "role_assignment_script",
    entityType: "user",
    entityId: args.uid,
    beforeSummary,
    afterSummary,
    reason: `${action} "${args.role}" via scripts/admin/assign-admin.ts`,
    requestId: null,
    createdAt: FieldValue.serverTimestamp(),
  });

  console.log(`Done. ${beforeSummary} -> ${afterSummary}`);
  console.log(
    "Reminder: the affected user's already-signed-in client(s) won't see this until they get a fresh ID token " +
      "(getIdToken(true) or a full sign-out/sign-in) — see this file's doc comment.",
  );
}

main().catch((error) => {
  console.error("assign-admin.ts failed:", error instanceof Error ? error.message : error);
  process.exitCode = 1;
});
