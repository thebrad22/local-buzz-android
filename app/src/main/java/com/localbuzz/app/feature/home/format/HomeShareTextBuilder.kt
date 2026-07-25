package com.localbuzz.app.feature.home.format

import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.Special
import java.time.ZoneId

/**
 * Plain-text Sharesheet summaries (`APP_SPEC.md` §"Share behavior") — no
 * deep link is included since App Links aren't configured yet; a raw
 * Firestore document ID is never exposed either way (`APP_SPEC.md`: "do not
 * expose internal Firestore IDs without a controlled deep-link format").
 */
object HomeShareTextBuilder {
    fun forEvent(event: Event, zone: ZoneId): String = buildString {
        appendLine(event.title)
        appendLine(HomeDateTimeFormatter.startDateTime(event.startAt, zone))
        if (!event.venueName.isNullOrBlank()) appendLine(event.venueName)
        if (!event.sourceUrl.isNullOrBlank()) appendLine(event.sourceUrl)
        append("Shared from LocalBuzz")
    }

    fun forSpecial(special: Special, businessName: String?, zone: ZoneId): String = buildString {
        appendLine(special.title)
        if (!businessName.isNullOrBlank()) appendLine(businessName)
        appendLine(HomeDateTimeFormatter.expirationLabel(special.expiresAt, java.time.Instant.now(), zone))
        append("Shared from LocalBuzz")
    }

    fun forBusiness(business: Business): String = buildString {
        appendLine(business.name)
        appendLine(business.category)
        if (!business.websiteUrl.isNullOrBlank()) appendLine(business.websiteUrl)
        append("Shared from LocalBuzz")
    }
}
