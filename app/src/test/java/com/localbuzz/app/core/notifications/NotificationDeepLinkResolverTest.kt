package com.localbuzz.app.core.notifications

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NotificationDeepLinkResolverTest {

    @Test
    fun `event reminder resolves to Event when eventId present`() {
        val destination = resolveNotificationDestination(NotificationTypes.EVENT_REMINDER, mapOf("eventId" to "event-1"))
        assertThat(destination).isEqualTo(NotificationDestination.Event("event-1"))
    }

    @Test
    fun `event updated and cancelled also resolve to Event`() {
        assertThat(resolveNotificationDestination(NotificationTypes.EVENT_UPDATED, mapOf("eventId" to "e1")))
            .isEqualTo(NotificationDestination.Event("e1"))
        assertThat(resolveNotificationDestination(NotificationTypes.EVENT_CANCELLED, mapOf("eventId" to "e1")))
            .isEqualTo(NotificationDestination.Event("e1"))
    }

    @Test
    fun `event reminder with missing eventId resolves to Unresolvable`() {
        val destination = resolveNotificationDestination(NotificationTypes.EVENT_REMINDER, emptyMap())
        assertThat(destination).isEqualTo(NotificationDestination.Unresolvable)
    }

    @Test
    fun `event reminder with blank eventId resolves to Unresolvable`() {
        val destination = resolveNotificationDestination(NotificationTypes.EVENT_REMINDER, mapOf("eventId" to "   "))
        assertThat(destination).isEqualTo(NotificationDestination.Unresolvable)
    }

    @Test
    fun `special expiring resolves to Special`() {
        val destination = resolveNotificationDestination(NotificationTypes.SPECIAL_EXPIRING, mapOf("specialId" to "special-1"))
        assertThat(destination).isEqualTo(NotificationDestination.Special("special-1"))
    }

    @Test
    fun `weekend recommendation prefers eventId then falls back to specialId`() {
        val eventDestination = resolveNotificationDestination(
            NotificationTypes.WEEKEND_RECOMMENDATION,
            mapOf("eventId" to "e1", "specialId" to "s1"),
        )
        assertThat(eventDestination).isEqualTo(NotificationDestination.Event("e1"))

        val specialDestination = resolveNotificationDestination(NotificationTypes.WEEKEND_RECOMMENDATION, mapOf("specialId" to "s1"))
        assertThat(specialDestination).isEqualTo(NotificationDestination.Special("s1"))

        val unresolvable = resolveNotificationDestination(NotificationTypes.WEEKEND_RECOMMENDATION, emptyMap())
        assertThat(unresolvable).isEqualTo(NotificationDestination.Unresolvable)
    }

    @Test
    fun `buzz reply and reaction resolve to BuzzThread when both ids present`() {
        val destination = resolveNotificationDestination(
            NotificationTypes.BUZZ_REPLY,
            mapOf("channelId" to "c1", "messageId" to "m1"),
        )
        assertThat(destination).isEqualTo(NotificationDestination.BuzzThread("c1", "m1"))

        val reaction = resolveNotificationDestination(
            NotificationTypes.BUZZ_REACTION,
            mapOf("channelId" to "c1", "messageId" to "m1"),
        )
        assertThat(reaction).isEqualTo(NotificationDestination.BuzzThread("c1", "m1"))
    }

    @Test
    fun `buzz reply with missing messageId resolves to Unresolvable`() {
        val destination = resolveNotificationDestination(NotificationTypes.BUZZ_REPLY, mapOf("channelId" to "c1"))
        assertThat(destination).isEqualTo(NotificationDestination.Unresolvable)
    }

    @Test
    fun `business verification and post expiring resolve to Business`() {
        assertThat(resolveNotificationDestination(NotificationTypes.BUSINESS_VERIFICATION, mapOf("businessId" to "b1")))
            .isEqualTo(NotificationDestination.Business("b1"))
        assertThat(resolveNotificationDestination(NotificationTypes.BUSINESS_POST_EXPIRING, mapOf("businessId" to "b1")))
            .isEqualTo(NotificationDestination.Business("b1"))
    }

    @Test
    fun `trip reminder resolves to Trip`() {
        val destination = resolveNotificationDestination(NotificationTypes.TRIP_REMINDER, mapOf("tripId" to "t1"))
        assertThat(destination).isEqualTo(NotificationDestination.Trip("t1"))
    }

    @Test
    fun `data export ready and account deletion update resolve to AccountArea`() {
        assertThat(resolveNotificationDestination(NotificationTypes.DATA_EXPORT_READY, emptyMap()))
            .isEqualTo(NotificationDestination.AccountArea)
        assertThat(resolveNotificationDestination(NotificationTypes.ACCOUNT_DELETION_UPDATE, emptyMap()))
            .isEqualTo(NotificationDestination.AccountArea)
    }

    @Test
    fun `unknown type resolves to Unresolvable`() {
        val destination = resolveNotificationDestination("something_unknown", mapOf("eventId" to "e1"))
        assertThat(destination).isEqualTo(NotificationDestination.Unresolvable)
    }
}
