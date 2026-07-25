package com.localbuzz.app.data.datasource.business

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.firebase.storage.FirebaseStorage
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.mapper.runCatchingFirestore
import com.localbuzz.app.domain.error.DomainError
import com.localbuzz.app.domain.error.DomainResult
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject

/**
 * Business-asset uploads (logo, cover, event/special images, verification
 * documents). Paths exactly match `storage.rules`:
 * ```
 * businesses/{businessId}/logo/{fileName}
 * businesses/{businessId}/cover/{fileName}
 * businesses/{businessId}/events/{eventId}/{fileName}
 * businesses/{businessId}/specials/{specialId}/{fileName}
 * businesses/{businessId}/verification/{requestId}/{fileName}
 * ```
 * Filenames are always a generated UUID, never the user's original name.
 *
 * **Known limitation (see `feature/business/INTEGRATION_REQUIREMENTS.md`):**
 * every one of these paths is currently an **admin-only write** in
 * `storage.rules` (`PROJECT_STATE.md`'s "Known deviation" — the documented,
 * tested cross-service ownership check failed at runtime, so business-asset
 * writes fall back to admin-only until a trusted upload path exists). Every
 * upload here will fail with [DomainError.PermissionDenied] for a real
 * owner/manager until that rule changes — this code is correct and ready
 * for the moment it does, not a placeholder.
 */
class BusinessMediaDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val firebaseAvailability: FirebaseAvailability,
    private val storageLazy: Lazy<FirebaseStorage>,
    private val dispatcherProvider: DispatcherProvider,
) {
    suspend fun uploadLogo(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String> =
        uploadImage("businesses/$businessId/logo", localImageUri, MAX_IMAGE_UPLOAD_BYTES, onProgress)

    suspend fun uploadCover(businessId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String> =
        uploadImage("businesses/$businessId/cover", localImageUri, MAX_IMAGE_UPLOAD_BYTES, onProgress)

    suspend fun uploadEventImage(businessId: String, eventId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String> =
        uploadImage("businesses/$businessId/events/$eventId", localImageUri, MAX_IMAGE_UPLOAD_BYTES, onProgress)

    suspend fun uploadSpecialImage(businessId: String, specialId: String, localImageUri: Uri, onProgress: (Float) -> Unit = {}): DomainResult<String> =
        uploadImage("businesses/$businessId/specials/$specialId", localImageUri, MAX_IMAGE_UPLOAD_BYTES, onProgress)

    /** [mimeType] must be `application/pdf` or `image/jpeg`/`image/png` — matches `storage.rules`'
     * `isPermittedDocumentType()` for the verification path exactly; anything else fails fast
     * client-side rather than uploading and being rejected by rules. */
    suspend fun uploadVerificationDocument(
        businessId: String,
        requestId: String,
        localUri: Uri,
        mimeType: String,
        onProgress: (Float) -> Unit = {},
    ): DomainResult<String> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        if (mimeType !in PERMITTED_DOCUMENT_TYPES) {
            return DomainResult.Failure(DomainError.Validation("Upload a PDF or JPEG/PNG image."))
        }

        return withContext(dispatcherProvider.io) {
            runCatchingFirestore {
                val bytes = if (mimeType == "application/pdf") readRawBytes(localUri) else compressImage(localUri)
                require(bytes.size <= MAX_VERIFICATION_UPLOAD_BYTES) { "File is too large (max 15 MB)." }
                val extension = if (mimeType == "application/pdf") "pdf" else "jpg"
                val fileName = "${UUID.randomUUID()}.$extension"
                val ref = storageLazy.get().reference.child("businesses/$businessId/verification/$requestId/$fileName")
                val uploadTask = ref.putBytes(bytes)
                uploadTask.addOnProgressListener { snapshot ->
                    if (snapshot.totalByteCount > 0) onProgress(snapshot.bytesTransferred.toFloat() / snapshot.totalByteCount)
                }
                uploadTask.await()
                ref.path
            }
        }
    }

    private suspend fun uploadImage(
        storagePrefix: String,
        localImageUri: Uri,
        maxUploadBytes: Long,
        onProgress: (Float) -> Unit,
    ): DomainResult<String> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)

        return withContext(dispatcherProvider.io) {
            runCatchingFirestore {
                val compressed = compressImage(localImageUri, maxUploadBytes)
                val fileName = "${UUID.randomUUID()}.jpg"
                val ref = storageLazy.get().reference.child("$storagePrefix/$fileName")
                val uploadTask = ref.putBytes(compressed)
                uploadTask.addOnProgressListener { snapshot ->
                    if (snapshot.totalByteCount > 0) onProgress(snapshot.bytesTransferred.toFloat() / snapshot.totalByteCount)
                }
                uploadTask.await()
                ref.downloadUrl.await().toString()
            }
        }
    }

    /** Delete a previously-uploaded asset — callers must only invoke this after a replacement upload has already succeeded. */
    suspend fun deleteByDownloadUrl(downloadUrl: String): DomainResult<Unit> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)
        return withContext(dispatcherProvider.io) {
            runCatchingFirestore {
                storageLazy.get().getReferenceFromUrl(downloadUrl).delete().await()
                Unit
            }
        }
    }

    private fun readRawBytes(uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Could not read file.")

    private fun compressImage(uri: Uri, maxUploadBytes: Long = MAX_IMAGE_UPLOAD_BYTES): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not a valid image." }

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalArgumentException("Could not decode image.")

        var quality = INITIAL_JPEG_QUALITY
        var bytes = bitmap.toJpegBytes(quality)
        while (bytes.size > maxUploadBytes && quality > MIN_JPEG_QUALITY) {
            quality -= JPEG_QUALITY_STEP
            bytes = bitmap.toJpegBytes(quality)
        }
        return bytes
    }

    private fun Bitmap.toJpegBytes(quality: Int): ByteArray =
        ByteArrayOutputStream().use { output ->
            compress(Bitmap.CompressFormat.JPEG, quality, output)
            output.toByteArray()
        }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        var largestSide = maxOf(width, height)
        while (largestSide / 2 >= maxDimension) {
            inSampleSize *= 2
            largestSide /= 2
        }
        return inSampleSize
    }

    private companion object {
        const val MAX_DIMENSION_PX = 2000
        const val INITIAL_JPEG_QUALITY = 85
        const val MIN_JPEG_QUALITY = 50
        const val JPEG_QUALITY_STEP = 10
        const val MAX_IMAGE_UPLOAD_BYTES = 10 * 1024 * 1024L
        const val MAX_VERIFICATION_UPLOAD_BYTES = 15 * 1024 * 1024L
        val PERMITTED_DOCUMENT_TYPES = setOf("application/pdf", "image/jpeg", "image/png")
    }
}
