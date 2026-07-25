package com.localbuzz.app.core.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.net.toUri
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.GeoLocation
import java.time.ZoneId

/**
 * Safe Android `Intent` builders for external actions Home's cards trigger
 * (maps, dialer, browser, Sharesheet). Never assumes a specific app (e.g.
 * Google Maps) is installed — falls back to a browser URL for directions —
 * and every launch is guarded so a device with no matching app never
 * crashes the app (`APP_SPEC.md`: "do not assume Google Maps is
 * installed").
 */
object ExternalIntents {

    /** No-op if neither [geo] nor [address] is available — callers should
     * only surface a "Directions" action when one of the two exists. */
    fun launchDirections(context: Context, geo: GeoLocation?, address: Address?, label: String) {
        val query = when {
            geo != null -> "${geo.latitude},${geo.longitude}"
            address != null -> addressLine(address)
            else -> return
        }
        if (query.isBlank()) return
        val geoUri = "geo:0,0?q=${Uri.encode(query)}(${Uri.encode(label)})".toUri()
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
        val fallbackUrl = "https://www.google.com/maps/search/?api=1&query=${Uri.encode(query)}"
        launchOrFallbackToBrowser(context, mapIntent, fallbackUrl)
    }

    fun launchShare(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, null)) }
    }

    /** `ACTION_DIAL`, not `ACTION_CALL` — opens the dialer pre-filled rather
     * than placing the call directly, so no `CALL_PHONE` runtime permission
     * is ever needed. */
    fun launchCall(context: Context, phoneNumber: String) {
        val intent = Intent(Intent.ACTION_DIAL, "tel:${Uri.encode(phoneNumber)}".toUri())
        runCatching { context.startActivity(intent) }
    }

    /** No-op if [url] doesn't pass [SafeUrl] (unsafe scheme, malformed, or
     * blank) — never opens `javascript:`/`file:`/`content:`/`intent:`/`data:`
     * (`APP_SPEC.md`). Callers that need to know *why* nothing happened
     * should check `SafeUrl.isSafe` themselves before offering the action. */
    fun launchWebsite(context: Context, url: String) {
        val safe = SafeUrl.sanitize(url) ?: return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, safe.toUri())) }
    }

    /**
     * Delegates to the device's calendar app via `ACTION_INSERT` — never
     * requests `WRITE_CALENDAR`/writes an event directly, so the user always
     * confirms (or edits) before it's actually saved (`APP_SPEC.md`: "do not
     * write directly into the calendar without user confirmation"). Missing
     * [Event.endAt] defaults to a 2-hour duration (documented, not silently
     * assumed) rather than omitting an end time, since `CalendarContract`
     * requires *some* end instant for a non-all-day event. A no-op (returns
     * `false`) if no calendar app is installed to handle the intent.
     */
    fun launchAddToCalendar(context: Context, event: Event, zone: ZoneId): Boolean {
        val startMillis = event.startAt.toEpochMilli()
        val endMillis = event.endAt?.toEpochMilli() ?: (startMillis + DEFAULT_EVENT_DURATION_MILLIS)
        val location = listOfNotNull(event.venueName, event.address?.line1, event.city).joinToString(", ").ifBlank { null }
        val descriptionParts = listOfNotNull(
            event.description?.take(500),
            SafeUrl.sanitize(event.ticketUrl) ?: SafeUrl.sanitize(event.sourceUrl),
        )
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE, event.title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
            if (location != null) putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            if (descriptionParts.isNotEmpty()) putExtra(CalendarContract.Events.DESCRIPTION, descriptionParts.joinToString("\n"))
        }
        return try {
            context.startActivity(intent)
            true
        } catch (error: ActivityNotFoundException) {
            false
        }
    }

    /** Documented default duration for a calendar entry when [Event.endAt]
     * is missing — see [launchAddToCalendar]'s doc comment. */
    private const val DEFAULT_EVENT_DURATION_MILLIS = 2 * 60 * 60 * 1000L

    private fun launchOrFallbackToBrowser(context: Context, primary: Intent, fallbackUrl: String) {
        try {
            context.startActivity(primary)
        } catch (error: ActivityNotFoundException) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUrl.toUri())) }
        }
    }

    /** Copies [text] to the clipboard (address, coupon code) — callers show
     * their own confirmation snackbar/toast; this never copies without an
     * explicit user tap (`APP_SPEC.md`: "avoid copying sensitive content
     * automatically"). */
    fun copyToClipboard(context: Context, label: String, text: String) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return
        manager.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    }

    private fun addressLine(address: Address): String =
        listOfNotNull(address.line1, address.city, address.state, address.postalCode).joinToString(", ")
}
