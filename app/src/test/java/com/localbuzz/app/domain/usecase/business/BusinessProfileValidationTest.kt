package com.localbuzz.app.domain.usecase.business

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.domain.model.Address
import org.junit.Test

class BusinessProfileValidationTest {

    @Test
    fun `blank name is invalid`() {
        assertThat(BusinessProfileValidation.validateName("")).isNotNull()
    }

    @Test
    fun `name over the max length is invalid`() {
        val tooLong = "a".repeat(121)
        assertThat(BusinessProfileValidation.validateName(tooLong)).isNotNull()
    }

    @Test
    fun `valid name passes`() {
        assertThat(BusinessProfileValidation.validateName("Joe's Diner")).isNull()
    }

    @Test
    fun `description over the max length is invalid`() {
        assertThat(BusinessProfileValidation.validateDescription("a".repeat(2001))).isNotNull()
    }

    @Test
    fun `null description is valid (optional field)`() {
        assertThat(BusinessProfileValidation.validateDescription(null)).isNull()
    }

    @Test
    fun `malformed email is invalid`() {
        assertThat(BusinessProfileValidation.validateEmail("not-an-email")).isNotNull()
    }

    @Test
    fun `valid email passes`() {
        assertThat(BusinessProfileValidation.validateEmail("owner@example.com")).isNull()
    }

    @Test
    fun `blank email is valid (optional field)`() {
        assertThat(BusinessProfileValidation.validateEmail("")).isNull()
    }

    @Test
    fun `phone with letters is invalid`() {
        assertThat(BusinessProfileValidation.validatePhone("call-me-maybe")).isNotNull()
    }

    @Test
    fun `formatted phone number passes`() {
        assertThat(BusinessProfileValidation.validatePhone("+1 (555) 123-4567")).isNull()
    }

    @Test
    fun `url without http scheme is invalid`() {
        assertThat(BusinessProfileValidation.validateUrl("www.example.com")).isNotNull()
    }

    @Test
    fun `https url passes`() {
        assertThat(BusinessProfileValidation.validateUrl("https://example.com")).isNull()
    }

    @Test
    fun `blank category is invalid`() {
        assertThat(BusinessProfileValidation.validateCategory(null)).isNotNull()
    }

    @Test
    fun `address missing every field reports every error`() {
        val errors = BusinessProfileValidation.validateAddress(Address("", null, "", "", "", ""))
        assertThat(errors).hasSize(5)
    }

    @Test
    fun `complete address has no errors`() {
        val errors = BusinessProfileValidation.validateAddress(
            Address("123 Main St", null, "Denver", "CO", "80202", "US"),
        )
        assertThat(errors).isEmpty()
    }
}
