package com.localbuzz.app.feature.details.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Full Event-detail date/time text — distinct from
 * `feature.home.format.HomeDateTimeFormatter` (card-only, single line).
 * Always resolves in the event's own [ZoneId] (never silently converts to
 * the viewer's device zone — `DETAIL_SCREENS.md`), built entirely on
 * `java.time` `ZonedDateTime`/`Instant` so spring-forward/fall-back
 * transitions and overnight spans fall out of plain interval math rather
 * than manual hour arithmetic.
 */
object EventTimeFormatter {

    data class EventTimeDisplay(
        val startDateText: String,
        val startTimeText: String,
        val endTimeText: String?,
        /** Only non-null when [endAt] falls on a different calendar date
         * than [startAt] in the event's own zone (an overnight/multi-day
         * event) — never shown redundantly when they're the same day. */
        val endDateText: String?,
        /** Short zone abbreviation at the event's own instant (DST-correct
         * — e.g. "MST" in winter, "MDT" in summer for the same IANA zone). */
        val timezoneLabel: String,
        val isViewerInDifferentZone: Boolean,
        /** Only present when [isViewerInDifferentZone] — the same start
         * time rendered in the viewer's own zone, for context. */
        val viewerZoneNote: String?,
    )

    /**
     * [eventTimezoneId] is the event's own recorded IANA zone; falls back to
     * [viewerZone] when missing/unparseable rather than throwing — the same
     * "never silently drop timezone context, but never crash on bad data"
     * stance as `HomeDateRanges.zoneForEvent`. [locale] drives every
     * formatted string (`APP_SPEC.md`: "format according to device locale").
     */
    fun format(
        startAt: Instant,
        endAt: Instant?,
        eventTimezoneId: String?,
        viewerZone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): EventTimeDisplay {
        val dateFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", locale)
        val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", locale)
        val zoneAbbrFormatter = DateTimeFormatter.ofPattern("zzz", locale)
        val eventZone = eventTimezoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: viewerZone
        val zonedStart = startAt.atZone(eventZone)
        val zonedEnd = endAt?.atZone(eventZone)

        val endDateText = if (zonedEnd != null && zonedEnd.toLocalDate() != zonedStart.toLocalDate()) {
            zonedEnd.format(dateFormatter)
        } else {
            null
        }

        val viewerOffsetAtStart = viewerZone.rules.getOffset(startAt)
        val eventOffsetAtStart = eventZone.rules.getOffset(startAt)
        val differsFromViewer = viewerOffsetAtStart != eventOffsetAtStart
        val viewerNote = if (differsFromViewer) {
            val viewerZoned = startAt.atZone(viewerZone)
            "Your local time: ${viewerZoned.format(timeFormatter)} ${viewerZoned.format(zoneAbbrFormatter)}"
        } else {
            null
        }

        return EventTimeDisplay(
            startDateText = zonedStart.format(dateFormatter),
            startTimeText = zonedStart.format(timeFormatter),
            endTimeText = zonedEnd?.format(timeFormatter),
            endDateText = endDateText,
            timezoneLabel = zonedStart.format(zoneAbbrFormatter),
            isViewerInDifferentZone = differsFromViewer,
            viewerZoneNote = viewerNote,
        )
    }
}
