package com.localbuzz.app.feature.home.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PriceFormatterTest {

    @Test
    fun `formats a USD amount with the currency symbol`() {
        assertThat(PriceFormatter.formatPrice(9.5, "USD")).isEqualTo("$9.50")
    }

    @Test
    fun `falls back to USD when the currency code is missing or invalid`() {
        assertThat(PriceFormatter.formatPrice(5.0, null)).isEqualTo("$5.00")
        assertThat(PriceFormatter.formatPrice(5.0, "not-a-currency")).isEqualTo("$5.00")
    }

    @Test
    fun `computes a discount percentage when both prices are valid`() {
        assertThat(PriceFormatter.discountPercent(20.0, 10.0)).isEqualTo(50)
    }

    @Test
    fun `discount is null when either price is missing`() {
        assertThat(PriceFormatter.discountPercent(null, 10.0)).isNull()
        assertThat(PriceFormatter.discountPercent(20.0, null)).isNull()
    }

    @Test
    fun `discount is null when the offer is not actually cheaper`() {
        assertThat(PriceFormatter.discountPercent(10.0, 10.0)).isNull()
        assertThat(PriceFormatter.discountPercent(10.0, 15.0)).isNull()
    }

    @Test
    fun `discount is null when the original price is zero or negative`() {
        assertThat(PriceFormatter.discountPercent(0.0, 0.0)).isNull()
        assertThat(PriceFormatter.discountPercent(-5.0, -10.0)).isNull()
    }
}
