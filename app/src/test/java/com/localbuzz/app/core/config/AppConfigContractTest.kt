package com.localbuzz.app.core.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppConfigContractTest {

    @Test
    fun `clamps a value above the max bound`() {
        val spec = AppConfigContract.SPECS.getValue(AppConfigContract.KEY_FREE_DISCOVERY_QUOTA)
        assertThat(AppConfigContract.clampNumeric(AppConfigContract.KEY_FREE_DISCOVERY_QUOTA, 99999))
            .isEqualTo(spec.max?.toLong())
    }

    @Test
    fun `clamps a value below the min bound`() {
        val spec = AppConfigContract.SPECS.getValue(AppConfigContract.KEY_BUZZ_SLOW_MODE_SECONDS)
        assertThat(AppConfigContract.clampNumeric(AppConfigContract.KEY_BUZZ_SLOW_MODE_SECONDS, -50))
            .isEqualTo(spec.min?.toLong())
    }

    @Test
    fun `passes a value within bounds through unchanged`() {
        assertThat(AppConfigContract.clampNumeric(AppConfigContract.KEY_MAXIMUM_SEARCH_RADIUS, 25)).isEqualTo(25)
    }

    @Test
    fun `passes an unknown key's value through unchanged`() {
        assertThat(AppConfigContract.clampNumeric("someUnknownKey", 123456789)).isEqualTo(123456789)
    }

    @Test
    fun `every spec has a default matching its declared type`() {
        AppConfigContract.SPECS.forEach { (_, spec) ->
            when (spec.type) {
                ConfigValueType.STRING -> assertThat(spec.default).isInstanceOf(String::class.java)
                ConfigValueType.NUMBER -> assertThat(spec.default).isInstanceOf(Long::class.java)
                ConfigValueType.BOOLEAN -> assertThat(spec.default).isInstanceOf(Boolean::class.java)
            }
        }
    }
}
