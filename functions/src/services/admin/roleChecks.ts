/**
 * Server-side "does this caller hold a trusted admin/moderator role" check —
 * reused by every callable under `functions/src/functions/admin/`. Mirrors
 * `firestore.rules`' `hasRole()`/`isAdmin()`/`isModerator()` helpers, but
 * reads the decoded ID-token claims bag directly the same way
 * `reviewVerificationRequest.ts`/`moderateBuzzMessage.ts` already do
 * (`request.auth.token?.admin === true` / `?.moderator === true`) — Admin
 * SDK callables bypass Firestore rules entirely, so this check (not the
 * rules engine) is the only enforcement point for these callables. See
 * `services/business/businessAuthorization.ts` for the equivalent
 * single-purpose-assert pattern this mirrors.
 */
import type { CallableRequest } from "firebase-functions/v2/https";

export class AdminAuthorizationError extends Error {}

export interface ActorRoles {
  readonly isAdmin: boolean;
  readonly isModerator: boolean;
}

/** Pure — takes the already-decoded claims bag rather than the whole
 * request, so it's directly unit-testable with a plain object literal. */
export function actorRolesFromClaims(claims: Record<string, unknown> | undefined): ActorRoles {
  const isAdmin = claims?.admin === true;
  const isModerator = isAdmin || claims?.moderator === true;
  return { isAdmin, isModerator };
}

export function actorRolesFromRequest(request: CallableRequest<unknown>): ActorRoles {
  return actorRolesFromClaims(request.auth?.token);
}

/** Role labels for `adminAuditLogs.actorRoles` — always at least `["user"]`
 * so an audit record never has an empty roles array. */
export function actorRoleLabels(roles: ActorRoles): string[] {
  const labels: string[] = [];
  if (roles.isAdmin) labels.push("admin");
  if (roles.isModerator && !roles.isAdmin) labels.push("moderator");
  return labels.length > 0 ? labels : ["user"];
}

export function assertIsAdmin(roles: ActorRoles): void {
  if (!roles.isAdmin) {
    throw new AdminAuthorizationError("This action requires admin access.");
  }
}

export function assertIsModerator(roles: ActorRoles): void {
  if (!roles.isModerator) {
    throw new AdminAuthorizationError("This action requires moderator access.");
  }
}
