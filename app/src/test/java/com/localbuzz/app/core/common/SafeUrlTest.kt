package com.localbuzz.app.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SafeUrlTest {

    @Test
    fun `https URL is safe`() {
        assertThat(SafeUrl.isSafe("https://example.com/tickets")).isTrue()
    }

    @Test
    fun `http URL is safe`() {
        assertThat(SafeUrl.isSafe("http://example.com")).isTrue()
    }

    @Test
    fun `bare domain without scheme is normalized and safe`() {
        assertThat(SafeUrl.isSafe("example.com/tickets")).isTrue()
    }

    @Test
    fun `javascript scheme is never safe`() {
        assertThat(SafeUrl.isSafe("javascript:alert(1)")).isFalse()
    }

    @Test
    fun `file scheme is never safe`() {
        assertThat(SafeUrl.isSafe("file:///etc/passwd")).isFalse()
    }

    @Test
    fun `content scheme is never safe`() {
        assertThat(SafeUrl.isSafe("content://com.example/data")).isFalse()
    }

    @Test
    fun `intent scheme is never safe`() {
        assertThat(SafeUrl.isSafe("intent://example.com#Intent;scheme=https;end")).isFalse()
    }

    @Test
    fun `data scheme is never safe`() {
        assertThat(SafeUrl.isSafe("data:text/html,<script>alert(1)</script>")).isFalse()
    }

    @Test
    fun `null is not safe`() {
        assertThat(SafeUrl.isSafe(null)).isFalse()
    }

    @Test
    fun `blank string is not safe`() {
        assertThat(SafeUrl.isSafe("   ")).isFalse()
    }

    @Test
    fun `sanitize returns null for an unsafe URL`() {
        assertThat(SafeUrl.sanitize("javascript:alert(1)")).isNull()
    }

    @Test
    fun `sanitize returns the normalized URL for a safe one`() {
        assertThat(SafeUrl.sanitize("example.com")).isEqualTo("https://example.com")
    }
}
