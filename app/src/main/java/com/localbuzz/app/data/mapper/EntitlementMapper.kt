package com.localbuzz.app.data.mapper

import com.localbuzz.app.data.dto.EntitlementDto
import com.localbuzz.app.domain.model.Entitlement

fun EntitlementDto.toDomain(): Entitlement = Entitlement(
    uid = uid,
    schemaVersion = schemaVersion,
    revenueCatAppUserId = revenueCatAppUserId,
    activeEntitlements = activeEntitlements,
    productIds = productIds,
    purchaseSource = purchaseSource,
    latestEventType = latestEventType,
    expirationDates = expirationDates.mapValues { it.value.toInstant() },
    willRenew = willRenew,
    billingIssueDetectedAt = billingIssueDetectedAt?.toInstant(),
    lastSyncedAt = lastSyncedAt?.toInstant(),
)
