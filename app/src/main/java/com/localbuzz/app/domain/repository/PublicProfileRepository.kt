package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.PublicProfile
import kotlinx.coroutines.flow.Flow

interface PublicProfileRepository {
    suspend fun getPublicProfile(uid: String): DomainResult<PublicProfile>
    fun observePublicProfile(uid: String): Flow<DomainResult<PublicProfile>>

    /** Fallback-only — see [com.localbuzz.app.domain.repository.UserRepository.createUserAccount]'s
     * doc comment; real creation goes through the trusted provisioning
     * callable (`firestore.rules` denies clients creating `publicProfiles/{uid}`
     * directly). */
    suspend fun createPublicProfile(uid: String, displayName: String?, photoUrl: String?): DomainResult<Unit>
    suspend fun updatePublicProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        bio: String?,
        approximateAreaLabel: String?,
    ): DomainResult<Unit>
}
