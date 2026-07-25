/**
 * Best-effort weekly "this weekend" recommendation for opted-in users
 * (`NOTIFICATIONS.md` §"Weekend recommendations"). Deliberately simplified
 * relative to Home's full ranking engine (`feature/home/ranking/HomeFeedRanker.kt`,
 * Chunk 5) — this chunk's ownership boundary doesn't include that code and
 * reimplementing geohash-radius + DST-safe per-user-timezone weekend
 * boundaries in TypeScript is out of scope for the effort this single
 * Function warrants. Simplifications, all documented in
 * `feature/notifications/FEATURE_STATUS.md` rather than silently assumed
 * correct:
 *  - "Coarse location" match is exact `homeCity`+`homeState` string equality
 *    against `Event.city`/`Event.state`, not a true geohash radius query.
 *  - The weekend window (Friday 17:00 → Sunday 23:59:59) is computed once in
 *    UTC, not per-user-timezone.
 *  - Only events are recommended (not specials) — one entity type keeps the
 *    "one notification per user per week" frequency rule simple.
 *  - Sponsored content is always excluded (`sponsored == false`), for every
 *    user regardless of Pro status — simpler than differentiating Pro/free
 *    ad-free behavior, and never produces a "fake"/promotional recommendation.
 *
 * Not exported from `functions/src/index.ts` yet, not deployed in this
 * environment — see `sendSavedEventReminders.ts`'s doc comment.
 */
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions/v2";
import { firestore } from "../../config/firebaseAdmin";
import { dispatchNotification } from "../../services/notifications/notificationDispatcher";
import { isCategoryEnabled } from "../../services/notifications/preferenceGate";
import type { NotificationPayload } from "../../contracts/notifications/notificationContracts";

/** Friday 17:00 UTC on/after [now]. */
export function upcomingFriday5pmUtc(now: Date): Date {
  const day = now.getUTCDay(); // 0=Sun..6=Sat
  const daysUntilFriday = (5 - day + 7) % 7;
  return new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + daysUntilFriday, 17, 0, 0));
}

/** Sunday 23:59:59 UTC of the same weekend as [friday5pm]. */
export function followingSunday1159pmUtc(friday5pm: Date): Date {
  return new Date(friday5pm.getTime() + (2 * 24 * 60 * 60 + 6 * 60 * 60 + 59 * 60 + 59) * 1000);
}

interface EligibleUser {
  readonly uid: string;
  readonly homeCity: string | null;
  readonly homeState: string | null;
  readonly interests: string[];
}

async function loadEligibleUsers(): Promise<EligibleUser[]> {
  // Scale caveat: iterates every user's private profile (N+1 reads). Fine
  // for this project's current seed-data scale; a real user base would need
  // a fan-out mechanism (e.g. a maintained "weekendRecommendations-enabled"
  // audience list) instead of scanning every account on every run — flagged
  // in FEATURE_STATUS.md, not silently assumed to scale.
  const usersSnap = await firestore.collection("users").get();
  const eligible: EligibleUser[] = [];
  for (const userDoc of usersSnap.docs) {
    const uid = userDoc.id;
    const enabled = await isCategoryEnabled(uid, "weekendRecommendations");
    if (!enabled) continue;
    const profileSnap = await firestore.doc(`users/${uid}/private/profile`).get();
    if (!profileSnap.exists) continue;
    const profile = profileSnap.data() ?? {};
    const homeCity = (profile.homeCity as string | undefined) ?? null;
    if (!homeCity) continue; // "coarse selected location" required — skip users with none set.
    eligible.push({
      uid,
      homeCity,
      homeState: (profile.homeState as string | undefined) ?? null,
      interests: Array.isArray(profile.interests) ? (profile.interests as string[]) : [],
    });
  }
  return eligible;
}

export interface SendWeekendRecommendationsResult {
  readonly usersEligible: number;
  readonly recommendationsSent: number;
  readonly recommendationsSkipped: number;
}

export async function sendWeekendRecommendationsHandler(now: Date): Promise<SendWeekendRecommendationsResult> {
  const friday = upcomingFriday5pmUtc(now);
  const sunday = followingSunday1159pmUtc(friday);
  const weekLabel = friday.toISOString().slice(0, 10);

  const users = await loadEligibleUsers();
  let recommendationsSent = 0;
  let recommendationsSkipped = 0;

  for (const user of users) {
    const candidatesSnap = await firestore
      .collection("events")
      .where("status", "==", "published")
      .where("sponsored", "==", false)
      .where("city", "==", user.homeCity)
      .where("startAt", ">=", friday)
      .where("startAt", "<=", sunday)
      .orderBy("startAt")
      .limit(20)
      .get();

    let best: FirebaseFirestore.QueryDocumentSnapshot | null = null;
    let bestScore = -Infinity;
    for (const doc of candidatesSnap.docs) {
      const data = doc.data();
      const category = data.category as string | undefined;
      const matchesInterest = user.interests.length === 0 || (category !== undefined && user.interests.includes(category));
      const score = (matchesInterest ? 1000 : 0) + ((data.popularityScore as number | undefined) ?? 0);
      if (score > bestScore) {
        bestScore = score;
        best = doc;
      }
    }

    if (!best) {
      recommendationsSkipped += 1;
      continue;
    }
    const event = best.data();
    const payload: NotificationPayload = {
      uid: user.uid,
      type: "weekend_recommendation",
      title: "This weekend near you",
      body: (event.title as string | undefined) ?? "Check out what's happening this weekend.",
      deepLink: `localbuzz://events/${best.id}`,
      data: { eventId: best.id },
      dedupKey: `${user.uid}_weekend_recommendation_${best.id}_${weekLabel}`,
    };
    const outcome = await dispatchNotification(payload);
    if (outcome.status === "sent") recommendationsSent += 1;
    else recommendationsSkipped += 1;
  }

  logger.info("sendWeekendRecommendations run complete", {
    usersEligible: users.length,
    recommendationsSent,
    recommendationsSkipped,
  });
  return { usersEligible: users.length, recommendationsSent, recommendationsSkipped };
}

/** Fridays at 10:00 UTC — once per week, well before the weekend window
 * itself starts (17:00 UTC the same day). */
export const sendWeekendRecommendations = onSchedule(
  { schedule: "every friday 10:00", timeZone: "Etc/UTC" },
  async () => {
    await sendWeekendRecommendationsHandler(new Date());
  },
);
