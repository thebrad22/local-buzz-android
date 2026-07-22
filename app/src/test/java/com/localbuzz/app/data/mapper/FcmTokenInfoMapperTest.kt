package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.FcmTokenInfoDto
import com.localbuzz.app.domain.model.FcmPlatform
import org.junit.Assert.assertThrows
import org.junit.Test

class FcmTokenInfoMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = FcmTokenInfoDto(id = "tok-1", token = "abc123", platform = "android")
        val domain = dto.toDomain(uid = "uid-1")

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.platform).isEqualTo(FcmPlatform.ANDROID)
    }

    @Test
    fun `create map rejects a blank token`() {
        assertThrows(IllegalArgumentException::class.java) {
            fcmTokenCreateMap(token = "", platform = FcmPlatform.ANDROID, appVersion = null, deviceLabel = null)
        }
    }

    @Test
    fun `create map accepts a valid token`() {
        val map = fcmTokenCreateMap(token = "abc123", platform = FcmPlatform.ANDROID, appVersion = "0.1.0", deviceLabel = "Pixel 9")
        assertThat(map["token"]).isEqualTo("abc123")
        assertThat(map["platform"]).isEqualTo("android")
    }
}
