package com.localbuzz.app.data.repository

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
import com.localbuzz.app.domain.repository.ProfileImageRepository
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.inject.Inject

/**
 * Uploads to `users/{uid}/profile/{uuid}.jpg` (DATA_MODEL.md §10, already
 * an owner-writable Storage path from Chunk 3 — no rules change needed).
 * Always re-encodes to JPEG via [Bitmap.compress] before upload: this both
 * bounds file size and — since [Bitmap] never carries over the original
 * file's EXIF block — strips metadata "for free", satisfying APP_SPEC.md's
 * "strip unnecessary metadata when practical" without extra code.
 */
class FirebaseProfileImageRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val firebaseAvailability: FirebaseAvailability,
    private val storageLazy: Lazy<FirebaseStorage>,
    private val dispatcherProvider: DispatcherProvider,
) : ProfileImageRepository {

    override suspend fun uploadProfileImage(
        uid: String,
        localImageUri: Uri,
        onProgress: (Float) -> Unit,
    ): DomainResult<String> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)

        return withContext(dispatcherProvider.io) {
            runCatchingFirestore {
                val compressed = compressImage(localImageUri)
                val fileName = "${UUID.randomUUID()}.jpg"
                val ref = storageLazy.get().reference.child("$STORAGE_PREFIX/$uid/$STORAGE_SUBPATH/$fileName")

                val uploadTask = ref.putBytes(compressed)
                uploadTask.addOnProgressListener { snapshot ->
                    if (snapshot.totalByteCount > 0) {
                        onProgress(snapshot.bytesTransferred.toFloat() / snapshot.totalByteCount)
                    }
                }
                uploadTask.await()
                ref.downloadUrl.await().toString()
            }
        }
    }

    override suspend fun deleteProfileImage(uid: String, downloadUrl: String): DomainResult<Unit> {
        if (!firebaseAvailability.isConfigured) return DomainResult.Failure(DomainError.BackendUnavailable)

        return withContext(dispatcherProvider.io) {
            runCatchingFirestore {
                storageLazy.get().getReferenceFromUrl(downloadUrl).delete().await()
                Unit
            }
        }
    }

    /** Two-pass decode (bounds first, then a sampled full decode) so a huge
     * original image is never fully loaded into memory before scaling —
     * the standard Android-recommended pattern for this. */
    private fun compressImage(uri: Uri): ByteArray {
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
        while (bytes.size > MAX_UPLOAD_BYTES && quality > MIN_JPEG_QUALITY) {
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
        const val STORAGE_PREFIX = "users"
        const val STORAGE_SUBPATH = "profile"
        const val MAX_DIMENSION_PX = 1600
        const val INITIAL_JPEG_QUALITY = 85
        const val MIN_JPEG_QUALITY = 50
        const val JPEG_QUALITY_STEP = 10
        const val MAX_UPLOAD_BYTES = 5 * 1024 * 1024L
    }
}
