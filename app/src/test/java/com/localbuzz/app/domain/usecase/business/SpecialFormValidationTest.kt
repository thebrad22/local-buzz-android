package com.localbuzz.app.domain.usecase.business

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class SpecialFormValidationTest {

    private val start: Instant = Instant.parse("2026-08-01T18:00:00Z")

    @Test
    fun `blank title is invalid`() {
        assertThat(SpecialFormValidation.validateTitle("")).isNotNull()
    }

    @Test
    fun `expiration before start is invalid`() {
        assertThat(SpecialFormValidation.validateDates(start, start.minusSeconds(60))).isNotNull()
    }

    @Test
    fun `expiration after start is valid`() {
        assertThat(SpecialFormValidation.validateDates(start, start.plusSeconds(3600))).isNull()
    }

    @Test
    fun `negative original price is invalid`() {
        assertThat(SpecialFormValidation.validatePrices(-5.0, 10.0)).isNotEmpty()
    }

    @Test
    fun `offer price equal to original price is invalid`() {
        assertThat(SpecialFormValidation.validatePrices(20.0, 20.0)).isNotEmpty()
    }

    @Test
    fun `offer price lower than original price is valid`() {
        assertThat(SpecialFormValidation.validatePrices(20.0, 10.0)).isEmpty()
    }

    @Test
    fun `null prices are valid (free promotion)`() {
        assertThat(SpecialFormValidation.validatePrices(null, null)).isEmpty()
    }

    @Test
    fun `coupon code over the max length is invalid`() {
        assertThat(SpecialFormValidation.validateCouponCode("a".repeat(41))).isNotNull()
    }

    @Test
    fun `redemption url without scheme is invalid`() {
        assertThat(SpecialFormValidation.validateRedemptionUrl("example.com/redeem")).isNotNull()
    }

    @Test
    fun `zero quantity cap is invalid`() {
        assertThat(SpecialFormValidation.validateQuantityCap(0)).isNotNull()
    }

    @Test
    fun `neither in-store nor online is invalid`() {
        assertThat(SpecialFormValidation.validateRedemptionChannel(inStore = false, online = false)).isNotNull()
    }

    @Test
    fun `in-store only is valid`() {
        assertThat(SpecialFormValidation.validateRedemptionChannel(inStore = true, online = false)).isNull()
    }

    @Test
    fun `full valid form has no errors`() {
        val errors = SpecialFormValidation.validate(
            title = "Happy Hour", description = "Half off apps.", startsAt = start, expiresAt = start.plusSeconds(7200),
            originalPrice = 20.0, offerPrice = 10.0, couponCode = "HAPPY10", redemptionUrl = null,
            quantityCap = null, inStore = true, online = false,
        )
        assertThat(errors).isEmpty()
    }
}
