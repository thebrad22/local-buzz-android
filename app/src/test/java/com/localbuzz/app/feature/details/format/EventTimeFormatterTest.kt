package com.localbuzz.app.feature.details.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class EventTimeFormatterTest {

    @Test
    fun `formats start date and time in the event's own zone`() {
        val start = Instant.parse("2026-07-24T20:00:00Z") // Friday 14:00 MDT
        val display = EventTimeFormatter.format(start, null, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(display.startTimeText).isEqualTo("2:00 PM")
        assertThat(display.timezoneLabel).isEqualTo("MDT")
    }

    @Test
    fun `missing end time omits the end time text rather than fabricating one`() {
        val start = Instant.parse("2026-07-24T20:00:00Z")
        val display = EventTimeFormatter.format(start, null, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(display.endTimeText).isNull()
        assertThat(display.endDateText).isNull()
    }

    @Test
    fun `end date is shown only when it falls on a different calendar day than start`() {
        val start = Instant.parse("2026-07-24T23:00:00Z") // Friday 17:00 MDT
        val sameDayEnd = Instant.parse("2026-07-25T01:00:00Z") // Friday 19:00 MDT
        val overnightEnd = Instant.parse("2026-07-25T09:00:00Z") // Saturday 03:00 MDT

        val sameDay = EventTimeFormatter.format(start, sameDayEnd, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(sameDay.endDateText).isNull()

        val overnight = EventTimeFormatter.format(start, overnightEnd, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(overnight.endDateText).isNotNull()
    }

    @Test
    fun `falls back to the viewer zone when the event timezone is missing`() {
        val start = Instant.parse("2026-07-24T20:00:00Z")
        val display = EventTimeFormatter.format(start, null, null, ZoneId.of("America/New_York"), Locale.US)
        assertThat(display.startTimeText).isEqualTo("4:00 PM") // 20:00 UTC in EDT
    }

    @Test
    fun `falls back to the viewer zone when the event timezone is unparseable`() {
        val start = Instant.parse("2026-07-24T20:00:00Z")
        val display = EventTimeFormatter.format(start, null, "Not/AZone", ZoneId.of("America/New_York"), Locale.US)
        assertThat(display.startTimeText).isEqualTo("4:00 PM")
    }

    @Test
    fun `notes the viewer's local time when it differs from the event zone`() {
        val start = Instant.parse("2026-07-24T20:00:00Z")
        val display = EventTimeFormatter.format(start, null, "America/Denver", ZoneId.of("America/New_York"), Locale.US)
        assertThat(display.isViewerInDifferentZone).isTrue()
        assertThat(display.viewerZoneNote).isNotNull()
    }

    @Test
    fun `no viewer note when the event zone matches the viewer zone`() {
        val start = Instant.parse("2026-07-24T20:00:00Z")
        val display = EventTimeFormatter.format(start, null, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(display.isViewerInDifferentZone).isFalse()
        assertThat(display.viewerZoneNote).isNull()
    }

    @Test
    fun `zone abbreviation reflects daylight saving correctly across a DST boundary`() {
        val summer = Instant.parse("2026-07-24T20:00:00Z")
        val winter = Instant.parse("2026-01-24T20:00:00Z")
        val summerDisplay = EventTimeFormatter.format(summer, null, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        val winterDisplay = EventTimeFormatter.format(winter, null, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(summerDisplay.timezoneLabel).isEqualTo("MDT")
        assertThat(winterDisplay.timezoneLabel).isEqualTo("MST")
    }

    @Test
    fun `overnight event spanning midnight formats both start and end correctly`() {
        val start = Instant.parse("2026-07-25T04:00:00Z") // Friday 22:00 MDT
        val end = Instant.parse("2026-07-25T08:00:00Z") // Saturday 02:00 MDT
        val display = EventTimeFormatter.format(start, end, "America/Denver", ZoneId.of("America/Denver"), Locale.US)
        assertThat(display.startTimeText).isEqualTo("10:00 PM")
        assertThat(display.endTimeText).isEqualTo("2:00 AM")
        assertThat(display.endDateText).isNotNull()
    }
}
