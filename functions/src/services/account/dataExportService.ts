/**
 * Gathers a user's own data into one exportable JSON payload
 * (`ACCOUNT_PRIVACY.md` §Data export). Every query is scoped to the
 * requesting [uid] only — this module never reads another user's document.
 * Deliberately excludes (per the chunk spec): other users' private data,
 * moderation notes, admin audit logs, FCM tokens, payment tokens/identifiers,
 * verification evidence not owned by the user, and secret backend config.
 */
import { firestore } from "../../config/firebaseAdmin";

interface ExportSection<T> {
  count: number;
  items: T[];
}

function section<T>(items: T[]): ExportSection<T> {
  return { count: items.length, items };
}

/** Excludes moderator-only fields ("do not include moderation notes") from
 * a report the user filed as reporter — they may read their own report but
 * never its triage state. */
function omitModeratorOnlyFields(data: FirebaseFirestore.DocumentData): Record<string, unknown> {
  const result: Record<string, unknown> = { ...data };
  delete result.assignedModeratorUid;
  delete result.resolution;
  return result;
}

async function fetchOwnedAndManagedBusinessIds(uid: string): Promise<string[]> {
  const [owned, managed] = await Promise.all([
    firestore.collection("businesses").where("ownerUid", "==", uid).get(),
    firestore.collection("businesses").where("managerUids", "array-contains", uid).get(),
  ]);
  const ids = new Set<string>();
  owned.docs.forEach((doc) => ids.add(doc.id));
  managed.docs.forEach((doc) => ids.add(doc.id));
  return Array.from(ids);
}

/** Firestore's `in` operator caps at 30 values (10 pre-2024, raised since) —
 * chunked defensively rather than assuming a single user never exceeds it. */
async function fetchDocsWhereFieldIn(
  collectionPath: string,
  field: string,
  values: string[],
): Promise<FirebaseFirestore.QueryDocumentSnapshot[]> {
  if (values.length === 0) return [];
  const chunks: string[][] = [];
  for (let i = 0; i < values.length; i += 30) chunks.push(values.slice(i, i + 30));
  const results = await Promise.all(
    chunks.map((chunk) => firestore.collection(collectionPath).where(field, "in", chunk).get()),
  );
  return results.flatMap((snap) => snap.docs);
}

export interface DataExportPayload {
  exportedAt: string;
  uid: string;
  account: FirebaseFirestore.DocumentData | null;
  privateProfile: FirebaseFirestore.DocumentData | null;
  publicProfile: FirebaseFirestore.DocumentData | null;
  savedItems: ExportSection<FirebaseFirestore.DocumentData>;
  trips: ExportSection<FirebaseFirestore.DocumentData & { items: FirebaseFirestore.DocumentData[] }>;
  ownedOrManagedBusinesses: ExportSection<FirebaseFirestore.DocumentData>;
  authoredEvents: ExportSection<FirebaseFirestore.DocumentData>;
  authoredSpecials: ExportSection<FirebaseFirestore.DocumentData>;
  buzzMessagesAuthored: ExportSection<FirebaseFirestore.DocumentData>;
  blockedUsers: ExportSection<FirebaseFirestore.DocumentData>;
  reportsSubmitted: ExportSection<FirebaseFirestore.DocumentData>;
  entitlementSummary: FirebaseFirestore.DocumentData | null;
}

export async function buildDataExportPayload(uid: string): Promise<DataExportPayload> {
  const businessIds = await fetchOwnedAndManagedBusinessIds(uid);

  const [
    accountSnap,
    privateProfileSnap,
    publicProfileSnap,
    savedItemsSnap,
    tripsSnap,
    blockedUsersSnap,
    reportsSnap,
    entitlementSnap,
    ownedBusinessDocs,
    ownedEventDocs,
    businessLinkedEventDocs,
    ownedSpecialDocs,
    businessLinkedSpecialDocs,
    buzzMessagesSnap,
  ] = await Promise.all([
    firestore.collection("users").doc(uid).get(),
    firestore.doc(`users/${uid}/private/profile`).get(),
    firestore.collection("publicProfiles").doc(uid).get(),
    firestore.collection(`users/${uid}/savedItems`).get(),
    firestore.collection("trips").where("ownerUid", "==", uid).get(),
    firestore.collection(`blocks/${uid}/blockedUsers`).get(),
    firestore.collection("reports").where("reporterUid", "==", uid).get(),
    firestore.collection("entitlements").doc(uid).get(),
    fetchDocsWhereFieldIn("businesses", "__name__", businessIds),
    firestore.collection("events").where("ownerUid", "==", uid).get(),
    fetchDocsWhereFieldIn("events", "businessId", businessIds),
    firestore.collection("specials").where("ownerUid", "==", uid).get(),
    fetchDocsWhereFieldIn("specials", "businessId", businessIds),
    // Collection-group query — requires a `messages` collection-group index
    // on `authorUid` (see INTEGRATION_REQUIREMENTS.md; `firestore.indexes.json`
    // is out of this chunk's ownership).
    firestore.collectionGroup("messages").where("authorUid", "==", uid).get(),
  ]);

  const tripDocs = tripsSnap.docs;
  const tripsWithItems = await Promise.all(
    tripDocs.map(async (tripDoc) => {
      const itemsSnap = await firestore.collection(`trips/${tripDoc.id}/items`).get();
      return { id: tripDoc.id, ...tripDoc.data(), items: itemsSnap.docs.map((d) => ({ id: d.id, ...d.data() })) };
    }),
  );

  const dedupeById = (docs: FirebaseFirestore.QueryDocumentSnapshot[]) => {
    const seen = new Map<string, FirebaseFirestore.DocumentData>();
    docs.forEach((doc) => seen.set(doc.id, { id: doc.id, ...doc.data() }));
    return Array.from(seen.values());
  };

  interface EntitlementSummary {
    activeEntitlements: string[];
    productIds: string[];
    purchaseSource: string | null;
    willRenew: boolean;
    expirationDates: Record<string, unknown>;
  }

  const entitlementData = entitlementSnap.data() as Partial<EntitlementSummary> | undefined;
  const entitlementSummary: EntitlementSummary | null = entitlementData
    ? {
        activeEntitlements: entitlementData.activeEntitlements ?? [],
        productIds: entitlementData.productIds ?? [],
        purchaseSource: entitlementData.purchaseSource ?? null,
        willRenew: entitlementData.willRenew ?? false,
        expirationDates: entitlementData.expirationDates ?? {},
        // Deliberately excluded: revenueCatAppUserId, any raw webhook/receipt
        // data — "entitlement summary without sensitive payment data" (spec).
      }
    : null;

  return {
    exportedAt: new Date().toISOString(),
    uid,
    account: accountSnap.exists ? accountSnap.data()! : null,
    privateProfile: privateProfileSnap.exists ? privateProfileSnap.data()! : null,
    publicProfile: publicProfileSnap.exists ? publicProfileSnap.data()! : null,
    savedItems: section(savedItemsSnap.docs.map((d) => ({ id: d.id, ...d.data() }))),
    trips: section(tripsWithItems),
    ownedOrManagedBusinesses: section(dedupeById(ownedBusinessDocs)),
    authoredEvents: section(dedupeById([...ownedEventDocs.docs, ...businessLinkedEventDocs])),
    authoredSpecials: section(dedupeById([...ownedSpecialDocs.docs, ...businessLinkedSpecialDocs])),
    buzzMessagesAuthored: section(buzzMessagesSnap.docs.map((d) => ({ id: d.id, channelId: d.ref.parent.parent?.id, ...d.data() }))),
    blockedUsers: section(blockedUsersSnap.docs.map((d) => ({ id: d.id, ...d.data() }))),
    reportsSubmitted: section(
      reportsSnap.docs.map((d) => ({
        id: d.id,
        ...omitModeratorOnlyFields(d.data()),
      })),
    ),
    entitlementSummary,
  };
}
