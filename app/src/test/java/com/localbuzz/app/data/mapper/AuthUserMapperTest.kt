package com.localbuzz.app.data.mapper

import com.google.common.truth.Truth.assertThat
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserInfo
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.SignInMethod
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Minimal hand-written [UserInfo] fake — a plain interface, so no mocking
 * framework is needed for it (only [FirebaseUser]'s abstract-class surface
 * needs [mock]). */
private class FakeUserInfo(private val providerId: String) : UserInfo {
    override fun getPhotoUrl() = null
    override fun getDisplayName() = null
    override fun getEmail() = null
    override fun getPhoneNumber() = null
    override fun getProviderId() = providerId
    override fun getUid() = "provider-uid"
    override fun isEmailVerified() = false
}

private fun fakeFirebaseUser(
    uid: String = "uid-1",
    email: String? = "person@example.com",
    isEmailVerified: Boolean = false,
    displayName: String? = "Jordan",
    providerIds: List<String> = listOf(EmailAuthProvider.PROVIDER_ID),
): FirebaseUser {
    val user = mock<FirebaseUser>()
    whenever(user.uid).thenReturn(uid)
    whenever(user.email).thenReturn(email)
    whenever(user.isEmailVerified).thenReturn(isEmailVerified)
    whenever(user.displayName).thenReturn(displayName)
    whenever(user.photoUrl).thenReturn(null)
    whenever(user.providerData).thenReturn(providerIds.map { FakeUserInfo(it) })
    return user
}

class AuthUserMapperTest {

    @Test
    fun `toAuthUser maps every field`() {
        val user = fakeFirebaseUser(uid = "uid-1", email = "a@b.com", isEmailVerified = true, displayName = "Jordan")

        val authUser = user.toAuthUser()

        assertThat(authUser.uid).isEqualTo("uid-1")
        assertThat(authUser.email).isEqualTo("a@b.com")
        assertThat(authUser.isEmailVerified).isTrue()
        assertThat(authUser.displayName).isEqualTo("Jordan")
    }

    @Test
    fun `toAuthUser maps email provider to SignInMethod EMAIL`() {
        val user = fakeFirebaseUser(providerIds = listOf(EmailAuthProvider.PROVIDER_ID))
        assertThat(user.toAuthUser().signInMethods).containsExactly(SignInMethod.EMAIL)
    }

    @Test
    fun `toAuthUser maps google provider to SignInMethod GOOGLE`() {
        val user = fakeFirebaseUser(providerIds = listOf(GoogleAuthProvider.PROVIDER_ID))
        assertThat(user.toAuthUser().signInMethods).containsExactly(SignInMethod.GOOGLE)
    }

    @Test
    fun `toAuthUser ignores unrecognized provider ids`() {
        val user = fakeFirebaseUser(providerIds = listOf("firebase"))
        assertThat(user.toAuthUser().signInMethods).isEmpty()
    }

    @Test
    fun `null user maps to SignedOut`() {
        val user: FirebaseUser? = null
        assertThat(user.toAuthState()).isEqualTo(AuthState.SignedOut)
    }

    @Test
    fun `verified user maps to SignedInVerified`() {
        val user = fakeFirebaseUser(isEmailVerified = true)
        assertThat(user.toAuthState()).isInstanceOf(AuthState.SignedInVerified::class.java)
    }

    @Test
    fun `unverified user maps to SignedInUnverified`() {
        val user = fakeFirebaseUser(isEmailVerified = false)
        assertThat(user.toAuthState()).isInstanceOf(AuthState.SignedInUnverified::class.java)
    }
}
