package com.localbuzz.app.domain.usecase.business

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.SpecialStatus
import org.junit.Test

class ContentLifecycleTest {

    @Test
    fun `draft and unpublished events can be published`() {
        assertThat(ContentLifecycle.canPublishEvent(EventStatus.DRAFT)).isTrue()
        assertThat(ContentLifecycle.canPublishEvent(EventStatus.UNPUBLISHED)).isTrue()
        assertThat(ContentLifecycle.canPublishEvent(EventStatus.PUBLISHED)).isFalse()
    }

    @Test
    fun `only published events can be unpublished`() {
        assertThat(ContentLifecycle.canUnpublishEvent(EventStatus.PUBLISHED)).isTrue()
        assertThat(ContentLifecycle.canUnpublishEvent(EventStatus.DRAFT)).isFalse()
    }

    @Test
    fun `removed events cannot be duplicated, edited, or deleted again`() {
        assertThat(ContentLifecycle.canDuplicateEvent(EventStatus.REMOVED)).isFalse()
        assertThat(ContentLifecycle.canEditEvent(EventStatus.REMOVED)).isFalse()
        assertThat(ContentLifecycle.canDeleteEvent(EventStatus.REMOVED)).isFalse()
    }

    @Test
    fun `non-removed events can be duplicated`() {
        assertThat(ContentLifecycle.canDuplicateEvent(EventStatus.CANCELLED)).isTrue()
        assertThat(ContentLifecycle.canDuplicateEvent(EventStatus.EXPIRED)).isTrue()
    }

    @Test
    fun `special lifecycle mirrors event lifecycle`() {
        assertThat(ContentLifecycle.canPublishSpecial(SpecialStatus.DRAFT)).isTrue()
        assertThat(ContentLifecycle.canUnpublishSpecial(SpecialStatus.PUBLISHED)).isTrue()
        assertThat(ContentLifecycle.canDuplicateSpecial(SpecialStatus.REMOVED)).isFalse()
        assertThat(ContentLifecycle.canDeleteSpecial(SpecialStatus.EXPIRED)).isTrue()
    }

    @Test
    fun `business can be published from draft or inactive only`() {
        assertThat(ContentLifecycle.canPublishBusiness(BusinessStatus.DRAFT)).isTrue()
        assertThat(ContentLifecycle.canPublishBusiness(BusinessStatus.INACTIVE)).isTrue()
        assertThat(ContentLifecycle.canPublishBusiness(BusinessStatus.SUSPENDED)).isFalse()
        assertThat(ContentLifecycle.canPublishBusiness(BusinessStatus.ACTIVE)).isFalse()
    }

    @Test
    fun `only active businesses can be deactivated`() {
        assertThat(ContentLifecycle.canDeactivateBusiness(BusinessStatus.ACTIVE)).isTrue()
        assertThat(ContentLifecycle.canDeactivateBusiness(BusinessStatus.DRAFT)).isFalse()
    }
}
