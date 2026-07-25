/**
 * The single orchestration point every notification-sending Function calls
 * through (`NOTIFICATIONS.md` §"Preference enforcement" steps 1–7: load
 * preference → confirm consent → [caller already confirmed content
 * validity/block relationships before building the payload] → confirm
 * dedup → send → record result). Kept here, not duplicated per-Function, so
 * "preferences enabled/disabled", "marketing default false", and
 * "duplicate prevention" are each tested once against real behavior instead
 * of once per Function.
 */
import { logger } from "firebase-functions/v2";
import { writeNotification } from "./notificationWriter";
import { isCategoryEnabled } from "./preferenceGate";
import { FcmPushDeliveryService, type PushDeliveryService } from "./pushDeliveryService";
import {
  TYPE_TO_CATEGORY,
  type DispatchOutcome,
  type NotificationPayload,
} from "../../contracts/notifications/notificationContracts";

const defaultPushDeliveryService: PushDeliveryService = new FcmPushDeliveryService();

export async function dispatchNotification(
  payload: NotificationPayload,
  pushDeliveryService: PushDeliveryService = defaultPushDeliveryService,
): Promise<DispatchOutcome> {
  const category = TYPE_TO_CATEGORY[payload.type];
  if (category) {
    const enabled = await isCategoryEnabled(payload.uid, category);
    if (!enabled) {
      return { status: "skipped_preference" };
    }
  }

  const { created } = await writeNotification(payload);
  if (!created) {
    return { status: "skipped_duplicate" };
  }

  const pushOutcome = await pushDeliveryService.sendToUser(
    payload.uid,
    { title: payload.title, body: payload.body, imageUrl: payload.imageUrl },
    {
      type: payload.type,
      deepLink: payload.deepLink ?? "",
      ...(payload.data ?? {}),
    },
  );

  logger.info("notification dispatched", {
    type: payload.type,
    pushAttempted: pushOutcome.attempted,
    pushSucceeded: pushOutcome.succeeded,
    staleTokensRemoved: pushOutcome.staleTokensRemoved,
  });

  return { status: "sent", pushSent: pushOutcome.succeeded > 0, tokensDelivered: pushOutcome.succeeded };
}
