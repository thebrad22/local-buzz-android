package com.localbuzz.app.feature.details.format

import com.localbuzz.app.core.navigation.LocalBuzzDeepLinks
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.feature.home.format.HomeDateTimeFormatter
import java.time.Instant
import java.time.ZoneId

/**
 * Detail-screen Sharesheet text — a superset of
 * `feature.home.format.HomeShareTextBuilder`'s card-share text: this one
 * includes the centralized LocalBuzz deep link (`DEEP_LINKS.md`) and states
 * cancelled/expired status explicitly, since sharing *from* the full detail
 * screen (where that status is already visible) should carry it forward
 * rather than silently sharing stale-looking info. Never includes a raw
 * Firestore document ID — only the controlled `localbuzz.app/...` link.
 */
object DetailShareTextBuilder {
    fun forEvent(event: Event, zone: ZoneId): String = buildString {
        appendLine(event.title)
        if (event.status == EventStatus.CANCELLED) appendLine("This event has been cancelled.")
        if (event.status == EventStatus.EXPIRED) appendLine("This event has ended.")
        appendLine(HomeDateTimeFormatter.startDateTime(event.startAt, zone))
        if (!event.venueName.isNullOrBlank()) appendLine(event.venueName)
        appendLine(LocalBuzzDeepLinks.eventUrl(event.id))
        if (!event.sourceUrl.isNullOrBlank()) appendLine(event.sourceUrl)
        append("Shared from LocalBuzz")
    }

    fun forSpecial(special: Special, businessName: String?, zone: ZoneId, now: Instant = Instant.now()): String = buildString {
        appendLine(special.title)
        if (!businessName.isNullOrBlank()) appendLine(businessName)
        if (special.status == SpecialStatus.EXPIRED || !special.expiresAt.isAfter(now)) {
            appendLine("This offer has expired.")
        } else {
            appendLine(SpecialExpirationFormatter.format(special.expiresAt, now, zone))
        }
        if (!special.couponCode.isNullOrBlank()) appendLine("Code: ${special.couponCode}")
        appendLine(LocalBuzzDeepLinks.specialUrl(special.id))
        if (!special.redemptionUrl.isNullOrBlank()) appendLine(special.redemptionUrl)
        append("Shared from LocalBuzz")
    }

    fun forBusiness(business: Business): String = buildString {
        appendLine(business.name)
        appendLine(business.category)
        appendLine(LocalBuzzDeepLinks.businessUrl(business.id))
        if (!business.websiteUrl.isNullOrBlank()) appendLine(business.websiteUrl)
        append("Shared from LocalBuzz")
    }
}
