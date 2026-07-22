package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.BlockDto
import org.junit.Assert.assertThrows
import org.junit.Test

class BlockMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val domain = BlockDto(blockedUid = "uid-2").toDomain(uid = "uid-1")
        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.blockedUid).isEqualTo("uid-2")
    }

    @Test
    fun `create map rejects a user blocking themselves`() {
        assertThrows(IllegalArgumentException::class.java) {
            blockCreateMap(uid = "uid-1", blockedUid = "uid-1")
        }
    }

    @Test
    fun `create map accepts blocking a different user`() {
        val map = blockCreateMap(uid = "uid-1", blockedUid = "uid-2")
        assertThat(map).containsKey("createdAt")
    }
}
