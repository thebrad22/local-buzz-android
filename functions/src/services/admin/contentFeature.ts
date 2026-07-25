/**
 * Feature/unfeature editorial placement for events, specials, and
 * businesses. Sets a plain `featured: boolean` field directly on the
 * entity's own document via the Admin SDK — `firestore.rules` already lets
 * an admin write *any* field on these three collections
 * (`allow update: if isAdmin() || (...)`, where the admin branch has no
 * field allowlist at all), so this needs no rules change to work today.
 *
 * **Known gap, flagged rather than silently worked around**: `Event.kt`/
 * `Special.kt`/`Business.kt` (the Kotlin domain models) don't declare a
 * `featured` field yet — those files aren't in this chunk's owned file set
 * (`domain/model/` belongs to whichever chunk owns each entity). This
 * callable and the `featured` Firestore field are fully functional today;
 * displaying a "Featured" badge anywhere in the consumer-facing app (Home,
 * Explore, detail screens) needs that follow-up model change, tracked in
 * `feature/admin/INTEGRATION_REQUIREMENTS.md`. `featureContent` never
 * touches `sponsored` — that remains a separate, paid-placement-only field
 * per `ADMIN_OPERATIONS.md`'s content-operations vocabulary.
 */
import { firestore } from "../../config/firebaseAdmin";
import { FieldValue } from "firebase-admin/firestore";
import type { FeaturableEntityType } from "../../contracts/admin/schemas";
import { writeAuditLogInTransaction } from "./auditLog";

export class FeaturableEntityNotFoundError extends Error {}

const ENTITY_COLLECTION: Record<FeaturableEntityType, string> = {
  event: "events",
  special: "specials",
  business: "businesses",
};

export interface FeatureToggleInput {
  readonly actorUid: string;
  readonly actorRoleLabels: readonly string[];
  readonly entityType: FeaturableEntityType;
  readonly entityId: string;
  readonly featured: boolean;
}

export interface FeatureToggleResult {
  readonly entityType: FeaturableEntityType;
  readonly entityId: string;
  readonly featured: boolean;
}

export async function setContentFeaturedHandler(input: FeatureToggleInput): Promise<FeatureToggleResult> {
  const ref = firestore.collection(ENTITY_COLLECTION[input.entityType]).doc(input.entityId);

  await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      throw new FeaturableEntityNotFoundError(`${input.entityType} ${input.entityId} does not exist`);
    }
    const wasFeatured = (snap.data()?.featured as boolean | undefined) ?? false;

    tx.update(ref, { featured: input.featured, updatedAt: FieldValue.serverTimestamp() });

    writeAuditLogInTransaction(tx, {
      actorUid: input.actorUid,
      actorRoles: input.actorRoleLabels,
      actionType: input.featured ? "content_featured" : "content_unfeatured",
      entityType: input.entityType,
      entityId: input.entityId,
      beforeSummary: `featured=${wasFeatured}`,
      afterSummary: `featured=${input.featured}`,
    });
  });

  return { entityType: input.entityType, entityId: input.entityId, featured: input.featured };
}
