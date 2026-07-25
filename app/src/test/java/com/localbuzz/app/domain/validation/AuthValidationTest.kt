package com.localbuzz.app.domain.validation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AuthValidationTest {

    @Test
    fun `accepts a well-formed email`() {
        assertThat(AuthValidation.isValidEmail("alex@example.com")).isTrue()
    }

    @Test
    fun `accepts an email with a plus tag and subdomain`() {
        assertThat(AuthValidation.isValidEmail("alex+tag@mail.example.com")).isTrue()
    }

    @Test
    fun `trims surrounding whitespace before validating an email`() {
        assertThat(AuthValidation.isValidEmail("  alex@example.com  ")).isTrue()
    }

    @Test
    fun `rejects an email missing an at sign`() {
        assertThat(AuthValidation.isValidEmail("alexexample.com")).isFalse()
    }

    @Test
    fun `rejects an email missing a domain`() {
        assertThat(AuthValidation.isValidEmail("alex@")).isFalse()
    }

    @Test
    fun `rejects an email with a space`() {
        assertThat(AuthValidation.isValidEmail("alex example@example.com")).isFalse()
    }

    @Test
    fun `rejects a blank email`() {
        assertThat(AuthValidation.isValidEmail("")).isFalse()
    }

    @Test
    fun `accepts a password at exactly the minimum length`() {
        val password = "a".repeat(AuthValidation.MIN_PASSWORD_LENGTH)
        assertThat(AuthValidation.isValidPassword(password)).isTrue()
    }

    @Test
    fun `rejects a password one character under the minimum length`() {
        val password = "a".repeat(AuthValidation.MIN_PASSWORD_LENGTH - 1)
        assertThat(AuthValidation.isValidPassword(password)).isFalse()
    }

    @Test
    fun `matching passwords are considered a match`() {
        assertThat(AuthValidation.passwordsMatch("password123", "password123")).isTrue()
    }

    @Test
    fun `differing passwords are not a match`() {
        assertThat(AuthValidation.passwordsMatch("password123", "password456")).isFalse()
    }

    @Test
    fun `accepts a reasonable display name`() {
        assertThat(AuthValidation.isValidDisplayName("Jordan")).isTrue()
    }

    @Test
    fun `trims a display name before validating length`() {
        assertThat(AuthValidation.isValidDisplayName("  Jordan  ")).isTrue()
    }

    @Test
    fun `rejects a blank display name`() {
        assertThat(AuthValidation.isValidDisplayName("   ")).isFalse()
    }

    @Test
    fun `rejects a display name over the maximum length`() {
        val name = "a".repeat(AuthValidation.MAX_DISPLAY_NAME_LENGTH + 1)
        assertThat(AuthValidation.isValidDisplayName(name)).isFalse()
    }

    @Test
    fun `accepts a display name at exactly the maximum length`() {
        val name = "a".repeat(AuthValidation.MAX_DISPLAY_NAME_LENGTH)
        assertThat(AuthValidation.isValidDisplayName(name)).isTrue()
    }
}
