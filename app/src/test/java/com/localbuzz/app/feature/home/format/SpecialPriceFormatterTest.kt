package com.localbuzz.app.feature.home.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SpecialPriceFormatterTest {

    @Test
    fun `shows both prices and a discount when both are valid`() {
        val display = SpecialPriceFormatter.format(originalPrice = 20.0, offerPrice = 10.0, currencyCode = "USD")
        assertThat(display.originalPriceText).isEqualTo("$20.00")
        assertThat(display.offerPriceText).isEqualTo("$10.00")
        assertThat(display.discountLabel).isEqualTo("50% off")
        assertThat(display.hasPriceInfo).isTrue()
    }

    @Test
    fun `never shows a crossed-out original price when it is missing`() {
        val display = SpecialPriceFormatter.format(originalPrice = null, offerPrice = 10.0, currencyCode = "USD")
        assertThat(display.originalPriceText).isNull()
        assertThat(display.offerPriceText).isEqualTo("$10.00")
        assertThat(display.discountLabel).isNull()
    }

    @Test
    fun `a zero offer price displays as Free`() {
        val display = SpecialPriceFormatter.format(originalPrice = 15.0, offerPrice = 0.0, currencyCode = "USD")
        assertThat(display.offerPriceText).isEqualTo("Free")
    }

    @Test
    fun `no price info at all reports hasPriceInfo false for a non-price promotion`() {
        val display = SpecialPriceFormatter.format(originalPrice = null, offerPrice = null, currencyCode = null)
        assertThat(display.hasPriceInfo).isFalse()
        assertThat(display.originalPriceText).isNull()
        assertThat(display.offerPriceText).isNull()
    }

    @Test
    fun `does not compute a discount when the offer is not cheaper`() {
        val display = SpecialPriceFormatter.format(originalPrice = 10.0, offerPrice = 10.0, currencyCode = "USD")
        assertThat(display.discountLabel).isNull()
    }
}
