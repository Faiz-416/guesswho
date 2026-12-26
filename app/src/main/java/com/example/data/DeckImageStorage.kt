package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.model.CharacterCard
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class CompressedDeckImage(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
)

class DeckImageStorage(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val guestId: String,
) {
    private val localPhotosDir: File by lazy {
        File(context.filesDir, "deck_photos").apply { mkdirs() }
    }

    private val cloudCacheDir: File by lazy {
        File(context.cacheDir, "cloud_deck_images").apply { mkdirs() }
    }

    suspend fun saveCompressedUriToLocalFile(uri: Uri, prefix: String = "char"): String? =
        withContext(Dispatchers.IO) {
            try {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                saveCompressedBytesToLocalFile(rawBytes, prefix)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save picked photo", e)
                null
            }
        }

    suspend fun saveCompressedBytesToLocalFile(
        rawBytes: ByteArray,
        prefix: String = "char",
    ): String? = withContext(Dispatchers.IO) {
        val compressed = compressAndResizeToJpeg(rawBytes) ?: return@withContext null
        try {
            val dest = File(localPhotosDir, "${prefix}_${UUID.randomUUID()}.jpg")
            dest.writeBytes(compressed.bytes)
            dest.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing local compressed photo", e)
            null
        }
    }

    suspend fun ensureCloudImagesForCards(cards: List<CharacterCard>): List<CharacterCard> =
        coroutineScope {
            cards.map { card ->
                async {
                    val raw = card.photoPath.trim()
                    when {
                        raw.isBlank() -> card
                        isRemotePhotoRef(raw) -> card.copy(photoPath = raw)
                        else -> {
                            val cloudRef = uploadLocalPhotoRef(raw)
                            // Never leak local file paths or device URIs into shared rooms/public decks
                            card.copy(photoPath = cloudRef ?: "")
                        }
                    }
                }
            }.awaitAll()
        }

    private suspend fun uploadLocalPhotoRef(rawRef: String): String? = withContext(Dispatchers.IO) {
        if (guestId.isBlank() || !guestId.startsWith("guest_")) return@withContext null
        val rawBytes = readBytesFromLocalRef(rawRef) ?: return@withContext null
        val compressed = compressAndResizeToJpeg(rawBytes) ?: return@withContext null
        val imageId = "img_${sha256Hex(compressed.bytes).take(28)}"

        return@withContext try {
            val docRef = db.collection(COLLECTION_DECK_IMAGES).document(imageId)
            val existing = runCatching { docRef.get().await() }.getOrNull()
            if (existing == null || !existing.exists()) {
                docRef.set(
                    mapOf(
                        "uploaderUid" to guestId,
                        "contentType" to "image/jpeg",
                        "bytes" to Blob.fromBytes(compressed.bytes),
                        "width" to compressed.width,
                        "height" to compressed.height,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            runCatching { File(cloudCacheDir, "$imageId.jpg").writeBytes(compressed.bytes) }
            "$CLOUD_SCHEME://$imageId"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed uploading deck image $imageId", e)
            null
        }
    }

    suspend fun fetchCloudImageBytes(imageId: String): ByteArray? = withContext(Dispatchers.IO) {
        val cleanId = imageId.trim()
        if (cleanId.isBlank()) return@withContext null

        val cachedFile = File(cloudCacheDir, "$cleanId.jpg")
        if (cachedFile.exists() && cachedFile.length() >= 16L) {
            return@withContext runCatching { cachedFile.readBytes() }.getOrNull()
        }

        return@withContext try {
            val snapshot = db.collection(COLLECTION_DECK_IMAGES).document(cleanId).get().await()
            val bytes = snapshot.getBlob("bytes")?.toBytes() ?: return@withContext null
            if (bytes.size < 16) return@withContext null
            runCatching { cachedFile.writeBytes(bytes) }
            bytes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching cloud image $cleanId", e)
            null
        }
    }

    private fun readBytesFromLocalRef(rawRef: String): ByteArray? {
        return try {
            if (rawRef.startsWith("content://", ignoreCase = true) ||
                rawRef.startsWith("file://", ignoreCase = true)
            ) {
                context.contentResolver.openInputStream(Uri.parse(rawRef))?.use { it.readBytes() }
            } else {
                val file = File(rawRef)
                if (file.exists() && file.isFile) file.readBytes() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun compressAndResizeToJpeg(
        rawBytes: ByteArray,
        maxSizePx: Int = MAX_DIMENSION_PX,
    ): CompressedDeckImage? {
        if (rawBytes.isEmpty()) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            while (
                (boundsOpts.outWidth / sampleSize) > maxSizePx * 2 ||
                (boundsOpts.outHeight / sampleSize) > maxSizePx * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return null

            val rotationDegrees = readExifRotationDegrees(rawBytes)
            if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    decoded,
                    0,
                    0,
                    decoded.width,
                    decoded.height,
                    matrix,
                    true,
                )
                if (rotated !== decoded) {
                    decoded.recycle()
                    decoded = rotated
                }
            }

            val maxDim = maxOf(decoded.width, decoded.height)
            if (maxDim > maxSizePx) {
                val scale = maxSizePx.toFloat() / maxDim.toFloat()
                val targetW = (decoded.width * scale).toInt().coerceIn(1, maxSizePx)
                val targetH = (decoded.height * scale).toInt().coerceIn(1, maxSizePx)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled !== decoded) {
                    decoded.recycle()
                    decoded = scaled
                }
            }

            val finalWidth = decoded.width.coerceIn(1, maxSizePx)
            val finalHeight = decoded.height.coerceIn(1, maxSizePx)

            var compressedBytes = ByteArray(0)
            for (quality in intArrayOf(82, 70, 58, 45)) {
                val out = ByteArrayOutputStream()
                decoded.compress(Bitmap.CompressFormat.JPEG, quality, out)
                compressedBytes = out.toByteArray()
                if (compressedBytes.size <= MAX_UPLOAD_BYTES) break
            }
            decoded.recycle()

            if (compressedBytes.size < 16 || compressedBytes.size > MAX_UPLOAD_BYTES) {
                null
            } else {
                CompressedDeckImage(
                    bytes = compressedBytes,
                    width = finalWidth,
                    height = finalHeight,
                )
            }
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "OutOfMemoryError decoding deck photo", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed compressing deck photo", e)
            null
        }
    }

    private fun readExifRotationDegrees(rawBytes: ByteArray): Int {
        return try {
            ByteArrayInputStream(rawBytes).use { input ->
                val exif = ExifInterface(input)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "DeckImageStorage"
        const val COLLECTION_DECK_IMAGES = "deck_images"
        const val CLOUD_SCHEME = "whocloud"
        const val MAX_DIMENSION_PX = 512
        const val MAX_UPLOAD_BYTES = 340_000

        fun isRemotePhotoRef(raw: String): Boolean {
            val trimmed = raw.trim()
            return trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("$CLOUD_SCHEME://", ignoreCase = true)
        }
    }
}
