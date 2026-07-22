package com.localbuzz.app.domain.repository

import android.net.Uri
import com.localbuzz.app.domain.error.DomainResult

/**
 * Uploads to `users/{uid}/profile/{uuid}.jpg` (DATA_MODEL.md §10). [Uri] is
 * used directly (rather than a custom wrapper) as the one deliberate
 * exception to this project's "domain never imports a platform type"
 * convention — representing "a local file the user picked via the system
 * Photo Picker" without it would need a wrapper adding no real value on an
 * Android-only app.
 */
interface ProfileImageRepository {
    /** Compresses [localImageUri] before upload, uploads under a UUID
     * filename (never the original filename), and returns the Storage
     * download URL on success. [onProgress] reports 0f..1f. */
    suspend fun uploadProfileImage(
        uid: String,
        localImageUri: Uri,
        onProgress: (Float) -> Unit = {},
    ): DomainResult<String>

    /** Deletes a previously-uploaded image at [downloadUrl]. Callers must
     * only invoke this *after* a replacement upload has already succeeded
     * (APP_SPEC.md: never delete the old image before the new one succeeds). */
    suspend fun deleteProfileImage(uid: String, downloadUrl: String): DomainResult<Unit>
}
