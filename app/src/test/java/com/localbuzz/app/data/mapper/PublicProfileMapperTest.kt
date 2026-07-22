package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.PublicProfileDto
import org.junit.Assert.assertThrows
import org.junit.Test

class PublicProfileMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = PublicProfileDto(uid = "uid-1", displayName = "Alex", supporterBadge = true)
        val domain = dto.toDomain()

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.displayName).isEqualTo("Alex")
        assertThat(domain.supporterBadge).isTrue()
    }

    @Test
    fun `create map never includes supporterBadge`() {
        val map = publicProfileCreateMap(displayName = "Alex", photoUrl = null)
        assertThat(map).doesNotContainKey("supporterBadge")
    }

    @Test
    fun `update map never includes supporterBadge`() {
        val map = publicProfileUpdateMap(displayName = "Alex", photoUrl = null, bio = "Hi", approximateAreaLabel = "Denver, CO")
        assertThat(map).doesNotContainKey("supporterBadge")
    }

    @Test
    fun `update map rejects an oversized bio`() {
        assertThrows(IllegalArgumentException::class.java) {
            publicProfileUpdateMap(displayName = null, photoUrl = null, bio = "x".repeat(281), approximateAreaLabel = null)
        }
    }

    @Test
    fun `update map rejects an oversized display name`() {
        assertThrows(IllegalArgumentException::class.java) {
            publicProfileUpdateMap(displayName = "x".repeat(61), photoUrl = null, bio = null, approximateAreaLabel = null)
        }
    }
}
