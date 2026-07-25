package com.localbuzz.app.domain.usecase.explore

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class QueryNormalizerTest {

    @Test
    fun `normalize trims, lowercases, and collapses internal whitespace`() {
        assertThat(QueryNormalizer.normalize("  Downtown   Jazz Night  ")).isEqualTo("downtown jazz night")
    }

    @Test
    fun `isBlank is true for empty or whitespace-only text`() {
        assertThat(QueryNormalizer.isBlank("")).isTrue()
        assertThat(QueryNormalizer.isBlank("   ")).isTrue()
        assertThat(QueryNormalizer.isBlank("jazz")).isFalse()
    }

    @Test
    fun `empty query matches everything`() {
        assertThat(QueryNormalizer.matches("downtown jazz night", "")).isTrue()
    }

    @Test
    fun `whole-title prefix match`() {
        assertThat(QueryNormalizer.matches("downtown jazz night", "down")).isTrue()
    }

    @Test
    fun `a later word's prefix also matches`() {
        assertThat(QueryNormalizer.matches("downtown jazz night", "jazz")).isTrue()
        assertThat(QueryNormalizer.matches("downtown jazz night", "nig")).isTrue()
    }

    @Test
    fun `no match when no word starts with the query`() {
        assertThat(QueryNormalizer.matches("downtown jazz night", "azz")).isFalse()
        assertThat(QueryNormalizer.matches("downtown jazz night", "xyz")).isFalse()
    }

    @Test
    fun `does not claim typo tolerance -- a misspelled prefix does not match`() {
        assertThat(QueryNormalizer.matches("downtown jazz night", "jaz z")).isFalse()
        assertThat(QueryNormalizer.matches("downtown jazz night", "jasz")).isFalse()
    }
}
