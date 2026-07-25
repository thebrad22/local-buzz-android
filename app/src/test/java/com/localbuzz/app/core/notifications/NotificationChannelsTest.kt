package com.localbuzz.app.core.notifications

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NotificationChannelsTest {

    @Test
    fun `every known notification type maps to a defined channel id`() {
        val expected = mapOf(
            NotificationTypes.EVENT_REMINDER to NotificationChannelIds.EVENT_REMINDERS,
            NotificationTypes.EVENT_UPDATED to NotificationChannelIds.EVENT_UPDATES,
            NotificationTypes.EVENT_CANCELLED to NotificationChannelIds.EVENT_UPDATES,
            NotificationTypes.SPECIAL_EXPIRING to NotificationChannelIds.SPECIALS,
            NotificationTypes.WEEKEND_RECOMMENDATION to NotificationChannelIds.WEEKEND_RECOMMENDATIONS,
            NotificationTypes.BUZZ_REPLY to NotificationChannelIds.BUZZ,
            NotificationTypes.BUZZ_REACTION to NotificationChannelIds.BUZZ,
            NotificationTypes.BUSINESS_VERIFICATION to NotificationChannelIds.BUSINESS_UPDATES,
            NotificationTypes.BUSINESS_POST_EXPIRING to NotificationChannelIds.BUSINESS_UPDATES,
            NotificationTypes.TRIP_REMINDER to NotificationChannelIds.TRIP_REMINDERS,
            NotificationTypes.DATA_EXPORT_READY to NotificationChannelIds.ACCOUNT_SECURITY,
            NotificationTypes.ACCOUNT_DELETION_UPDATE to NotificationChannelIds.ACCOUNT_SECURITY,
        )

        expected.forEach { (type, channelId) ->
            assertThat(NotificationChannels.notificationTypeToChannelId(type)).isEqualTo(channelId)
        }
    }

    @Test
    fun `every NotificationTypes value is covered by the mapping test`() {
        // Guards against a new type being added to NotificationTypes without a
        // matching channel-mapping test case above.
        val coveredTypes = setOf(
            NotificationTypes.EVENT_REMINDER, NotificationTypes.EVENT_UPDATED, NotificationTypes.EVENT_CANCELLED,
            NotificationTypes.SPECIAL_EXPIRING, NotificationTypes.WEEKEND_RECOMMENDATION,
            NotificationTypes.BUZZ_REPLY, NotificationTypes.BUZZ_REACTION,
            NotificationTypes.BUSINESS_VERIFICATION, NotificationTypes.BUSINESS_POST_EXPIRING,
            NotificationTypes.TRIP_REMINDER, NotificationTypes.DATA_EXPORT_READY, NotificationTypes.ACCOUNT_DELETION_UPDATE,
        )
        assertThat(coveredTypes).isEqualTo(NotificationTypes.ALL)
    }

    @Test
    fun `unknown type falls back to account security channel`() {
        assertThat(NotificationChannels.notificationTypeToChannelId("something_unrecognized"))
            .isEqualTo(NotificationChannelIds.ACCOUNT_SECURITY)
    }

    @Test
    fun `weekend recommendations channel has vibration disabled, every other channel keeps it enabled`() {
        val weekendSpec = NotificationChannels.ALL.first { it.id == NotificationChannelIds.WEEKEND_RECOMMENDATIONS }
        assertThat(weekendSpec.enableVibration).isFalse()

        val otherSpecs = NotificationChannels.ALL.filterNot { it.id == NotificationChannelIds.WEEKEND_RECOMMENDATIONS }
        otherSpecs.forEach { assertThat(it.enableVibration).isTrue() }
    }

    @Test
    fun `exactly 8 channels are defined, one per NotificationChannelIds constant`() {
        val expectedIds = setOf(
            NotificationChannelIds.EVENT_REMINDERS, NotificationChannelIds.EVENT_UPDATES,
            NotificationChannelIds.SPECIALS, NotificationChannelIds.WEEKEND_RECOMMENDATIONS,
            NotificationChannelIds.BUZZ, NotificationChannelIds.BUSINESS_UPDATES,
            NotificationChannelIds.TRIP_REMINDERS, NotificationChannelIds.ACCOUNT_SECURITY,
        )
        assertThat(NotificationChannels.ALL.map { it.id }.toSet()).isEqualTo(expectedIds)
        assertThat(NotificationChannels.ALL).hasSize(8)
    }
}
