package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.localbuzz.app.data.dto.UserAccountDto
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.domain.model.UserRole
import org.junit.Test

class UserAccountMapperTest {

    @Test
    fun `maps a well-formed DTO to domain`() {
        val dto = UserAccountDto(
            uid = "uid-1",
            schemaVersion = 1,
            email = "a@example.com",
            displayName = "Alex",
            photoUrl = "https://example.com/a.jpg",
            roles = listOf("user", "business_owner"),
            onboardingComplete = true,
            accountStatus = "active",
            isBusinessOwner = true,
        )

        val domain = dto.toDomain()

        assertThat(domain.uid).isEqualTo("uid-1")
        assertThat(domain.roles).containsExactly(UserRole.USER, UserRole.BUSINESS_OWNER)
        assertThat(domain.accountStatus).isEqualTo(AccountStatus.ACTIVE)
        assertThat(domain.onboardingComplete).isTrue()
    }

    @Test
    fun `unrecognized role and status strings map to UNKNOWN instead of throwing`() {
        val dto = UserAccountDto(roles = listOf("future_role"), accountStatus = "future_status")
        val domain = dto.toDomain()

        assertThat(domain.roles).containsExactly(UserRole.UNKNOWN)
        assertThat(domain.accountStatus).isEqualTo(AccountStatus.UNKNOWN)
    }

    @Test
    fun `create map forces safe defaults regardless of caller intent`() {
        val map = userAccountCreateMap(email = "a@example.com", displayName = "Alex", photoUrl = null)

        assertThat(map["roles"]).isEqualTo(listOf("user"))
        assertThat(map["accountStatus"]).isEqualTo("active")
        assertThat(map["isBusinessOwner"]).isEqualTo(false)
        assertThat(map["onboardingComplete"]).isEqualTo(false)
    }

    @Test
    fun `self-service update map never contains protected fields`() {
        val map = userAccountSelfServiceUpdateMap(displayName = "New Name")

        assertThat(map).containsKey("displayName")
        assertThat(map).doesNotContainKey("roles")
        assertThat(map).doesNotContainKey("accountStatus")
        assertThat(map).doesNotContainKey("isBusinessOwner")
    }

    @Test
    fun `self-service update map only includes fields that were actually passed`() {
        val map = userAccountSelfServiceUpdateMap()

        assertThat(map).doesNotContainKey("displayName")
        assertThat(map).doesNotContainKey("photoUrl")
        assertThat(map).doesNotContainKey("onboardingComplete")
        assertThat(map).containsKey("updatedAt")
    }
}
