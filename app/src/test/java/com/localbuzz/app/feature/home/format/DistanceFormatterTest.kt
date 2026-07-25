package com.localbuzz.app.feature.home.format

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DistanceFormatterTest {
    @Test
    fun `very close distances show as Nearby`() {
        assertThat(DistanceFormatter.format(0.05)).isEqualTo("Nearby")
    }

    @Test
    fun `sub-10-mile distances show one decimal place`() {
        assertThat(DistanceFormatter.format(2.34)).isEqualTo("2.3 mi")
    }

    @Test
    fun `10-mile-and-above distances round to whole miles`() {
        assertThat(DistanceFormatter.format(12.7)).isEqualTo("13 mi")
    }

    @Test
    fun `rejects a negative distance`() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            DistanceFormatter.format(-1.0)
        }
    }
}
