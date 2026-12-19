package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

private const val TAG = "MediaStorageHelper"
private const val MAX_IMAGE_DIMENSION = 1024
private const val MAX_INLINE_BYTES = 18L * 1024L * 1024L
private const val MAX_TEXT_CHARS = 120_000
private const val CHAT_MEDIA_DIR = "chat_media"
private const val SHARED_IMAGES_DIR = "shared_images"
private const val CAMERA_CAPTURES_DIR = "camera_captures"

private val TEXT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "json", "csv", "tsv", "xml", "html", "htm",
    "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "c", "cpp", "h",
    "rs", "go", "rb", "php", "sh", "yaml", "yml", "toml", "ini", "gradle",
    "sql", "log", "properties", "env", "css"
)

object MediaStorageHelper {

    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = MAX_IMAGE_DIMENSION): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val origW = boundsOptions.outWidth
            val origH = boundsOptions.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val scale = minOf(
                1f,
                maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            )
            val scaled = if (scale < 1f) {
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            applyExifRotation(context, uri, scaled)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode bitmap from URI", e)
            null
        }
    }

    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        return try {
            val matrix = Matrix().apply { postRotate(degrees) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        } catch (_: Exception) {
            bitmap
        }
    }

    fun readAttachedFile(context: Context, uri: Uri): Result<AttachedFileData> {
        return try {
            var fileName = "document"
            var reportedSize = -1L

            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex >= 0) {
                        cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }?.let {
                            fileName = it
                        }
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        reportedSize = cursor.getLong(sizeIndex)
                    }
                }
            }

            if (reportedSize > MAX_INLINE_BYTES) {
                return Result.failure(IllegalArgumentException("File exceeds the 18 MB limit."))
            }

            val ext = fileName.substringAfterLast('.', "").lowercase()
            val detectedMime = context.contentResolver.getType(uri)
                ?.takeIf { it.isNotBlank() }
                ?: inferMimeFromExtension(ext)

            if (detectedMime.startsWith("image/")) {
                val bitmap = decodeScaledBitmap(context, uri, MAX_IMAGE_DIMENSION)
                    ?: return Result.failure(IllegalArgumentException("Could not decode image file."))
                return Result.success(
                    AttachedFileData(
                        name = fileName,
                        mimeType = detectedMime,
                        sizeBytes = if (reportedSize > 0) reportedSize else 0L,
                        kind = AttachmentKind.IMAGE,
                        bitmap = bitmap
                    )
                )
            }

            val rawBytes = readBoundedBytes(context, uri, MAX_INLINE_BYTES)
                ?: return Result.failure(
                    IllegalArgumentException("Could not read file or file is larger than 18 MB.")
                )

            val isTextFile = detectedMime.startsWith("text/") ||
                detectedMime == "application/json" ||
                detectedMime == "application/xml" ||
                detectedMime == "application/javascript" ||
                ext in TEXT_EXTENSIONS

            if (isTextFile) {
                val text = rawBytes.toString(Charsets.UTF_8).take(MAX_TEXT_CHARS)
                return Result.success(
                    AttachedFileData(
                        name = fileName,
                        mimeType = detectedMime,
                        sizeBytes = rawBytes.size.toLong(),
                        kind = AttachmentKind.TEXT_DOCUMENT,
                        extractedText = text
                    )
                )
            }

            Result.success(
                AttachedFileData(
                    name = fileName,
                    mimeType = detectedMime,
                    sizeBytes = rawBytes.size.toLong(),
                    kind = AttachmentKind.BINARY_INLINE,
                    bytes = rawBytes
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read attached file", e)
            Result.failure(e)
        }
    }

    private fun readBoundedBytes(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return null
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun inferMimeFromExtension(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "txt", "log", "md", "markdown", "kt", "java", "py", "sh", "yaml", "yml" -> "text/plain"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "mp4" -> "video/mp4"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }

    fun saveChatBitmapLocally(context: Context, messageId: String, bitmap: Bitmap) {
        if (messageId.isBlank()) return
        try {
            val dir = File(context.filesDir, CHAT_MEDIA_DIR).apply { mkdirs() }
            val file = File(dir, "$messageId.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cache chat image locally", e)
        }
    }

    fun loadChatBitmapLocally(context: Context, messageId: String): Bitmap? {
        if (messageId.isBlank()) return null
        return try {
            val file = File(File(context.filesDir, CHAT_MEDIA_DIR), "$messageId.png")
            if (!file.exists()) return null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached chat image", e)
            null
        }
    }

    fun writeBitmapToUri(context: Context, uri: Uri, bitmap: Bitmap): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export image to URI", e)
            false
        }
    }

    fun createShareImageUri(context: Context, bitmap: Bitmap): Uri? {
        return try {
            val dir = File(context.cacheDir, SHARED_IMAGES_DIR).apply { mkdirs() }
            val file = File(dir, "mini_gemini_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create shareable image URI", e)
            null
        }
    }

    fun createCameraCaptureUri(context: Context): Pair<Uri, File>? {
        return try {
            val dir = File(context.cacheDir, CAMERA_CAPTURES_DIR).apply { mkdirs() }
            val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            if (!file.exists()) {
                file.createNewFile()
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            uri to file
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create camera capture URI", e)
            null
        }
    }
}
