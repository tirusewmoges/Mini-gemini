package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val MAX_CLOUD_BINARY_BYTES = 520 * 1024
private const val MAX_CLOUD_TEXT_CHARS = 350_000

class CloudFileRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val authProvider: () -> FirebaseAuth = { Firebase.auth }
) {
    constructor(
        db: FirebaseFirestore,
        auth: FirebaseAuth = Firebase.auth
    ) : this(dbProvider = { db }, authProvider = { auth })

    constructor(context: Context) : this(
        dbProvider = {
            val appContext = context.applicationContext
            FirebaseFirestore.getInstance(
                appContext.getString(R.string.firestore_database_id)
            )
        }
    )

    private val dbLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { dbProvider() }
    private val authLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { authProvider() }
    private val auth: FirebaseAuth get() = authLazy.value

    private suspend fun firestore(): FirebaseFirestore = withContext(Dispatchers.IO) {
        dbLazy.value
    }

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Files.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Authenticated user changed; refusing cross-user operation.")
        }
        return uid
    }

    fun observeCloudFiles(userId: String): Flow<List<CloudFile>> = flow {
        val uid = requireUserId(userId)
        val db = firestore()
        val path = "users/$uid/files"
        emitAll(
            db.collection("users").document(uid).collection("files")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudFile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<CloudFile> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun uploadAttachedFile(
        userId: String,
        file: AttachedFileData
    ): Result<String> {
        var docPath = "users/$userId/files"
        return try {
            val uid = requireUserId(userId)
            val db = firestore()
            val docRef = db.collection("users").document(uid).collection("files").document()
            docPath = docRef.path

            val safeName = file.name.trim().ifBlank { "cloud_file" }.take(120)
            val payload = withContext(Dispatchers.IO) {
                when (file.kind) {
                    AttachmentKind.IMAGE -> {
                        val bmp = file.bitmap
                            ?: throw IllegalArgumentException("Image bitmap is unavailable for upload.")
                        val compressed = compressBitmapForCloud(bmp)
                        val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
                        if (b64.length > 740_000) {
                            throw IllegalArgumentException("Image stays too large after compression for Cloud Sync.")
                        }
                        mapOf(
                            "userId" to uid,
                            "name" to safeName,
                            "mimeType" to "image/jpeg",
                            "kind" to CloudFileKind.IMAGE.name,
                            "sizeBytes" to compressed.size.toLong(),
                            "preview" to "Image • ${bmp.width}×${bmp.height}".take(300),
                            "base64Data" to b64,
                            "pinned" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    }

                    AttachmentKind.TEXT_DOCUMENT -> {
                        val text = file.extractedText.orEmpty().take(MAX_CLOUD_TEXT_CHARS)
                        val bytesSize = text.toByteArray(Charsets.UTF_8).size.toLong()
                        val snippet = text.replace('\n', ' ').trim().take(280)
                        mapOf(
                            "userId" to uid,
                            "name" to safeName,
                            "mimeType" to file.mimeType.take(120).ifBlank { "text/plain" },
                            "kind" to CloudFileKind.TEXT.name,
                            "sizeBytes" to bytesSize,
                            "preview" to snippet.ifBlank { "Text document" },
                            "contentText" to text,
                            "pinned" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    }

                    AttachmentKind.BINARY_INLINE -> {
                        val raw = file.bytes
                            ?: throw IllegalArgumentException("File bytes are unavailable for upload.")
                        if (raw.size > MAX_CLOUD_BINARY_BYTES) {
                            throw IllegalArgumentException(
                                "Documents over 520 KB can still be analyzed directly in chat; smaller PDFs & files sync to Cloud Files."
                            )
                        }
                        val b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
                        mapOf(
                            "userId" to uid,
                            "name" to safeName,
                            "mimeType" to file.mimeType.take(120).ifBlank { "application/octet-stream" },
                            "kind" to CloudFileKind.DOCUMENT.name,
                            "sizeBytes" to raw.size.toLong(),
                            "preview" to "${file.mimeType.substringAfter('/').uppercase()} • ${formatReadableBytes(raw.size.toLong())}".take(300),
                            "base64Data" to b64,
                            "pinned" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    }
                }
            }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun uploadBitmap(
        userId: String,
        bitmap: Bitmap,
        fileName: String
    ): Result<String> {
        val safeName = fileName.trim().ifBlank { "gemini_image_${System.currentTimeMillis()}.jpg" }
        return uploadAttachedFile(
            userId = userId,
            file = AttachedFileData(
                name = safeName,
                mimeType = "image/jpeg",
                sizeBytes = 0L,
                kind = AttachmentKind.IMAGE,
                bitmap = bitmap
            )
        )
    }

    suspend fun saveTextNote(
        userId: String,
        title: String,
        text: String
    ): Result<String> {
        val safeName = title.trim().ifBlank { "gemini_note.md" }.take(120)
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cannot save an empty note to Cloud Files."))
        }
        return uploadAttachedFile(
            userId = userId,
            file = AttachedFileData(
                name = safeName,
                mimeType = "text/markdown",
                sizeBytes = trimmed.toByteArray(Charsets.UTF_8).size.toLong(),
                kind = AttachmentKind.TEXT_DOCUMENT,
                extractedText = trimmed
            )
        )
    }

    suspend fun updateCloudFile(
        userId: String,
        fileId: String,
        name: String? = null,
        pinned: Boolean? = null
    ): Result<Unit> {
        val docPath = "users/$userId/files/$fileId"
        return try {
            val uid = requireUserId(userId)
            require(fileId.isNotBlank()) { "Cloud file ID cannot be blank." }
            val db = firestore()
            val docRef = db.collection("users").document(uid).collection("files").document(fileId)
            val updates = buildMap<String, Any> {
                if (name != null) {
                    put("name", name.trim().ifBlank { "Untitled file" }.take(120))
                }
                if (pinned != null) {
                    put("pinned", pinned)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudFile(userId: String, fileId: String): Result<Unit> {
        val docPath = "users/$userId/files/$fileId"
        return try {
            val uid = requireUserId(userId)
            require(fileId.isNotBlank()) { "Cloud file ID cannot be blank." }
            val db = firestore()
            db.collection("users").document(uid).collection("files").document(fileId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toAttachedFileData(cloudFile: CloudFile): AttachedFileData? = withContext(Dispatchers.IO) {
        when (cloudFile.fileKind) {
            CloudFileKind.TEXT -> {
                val text = cloudFile.contentText ?: cloudFile.preview
                AttachedFileData(
                    name = cloudFile.name,
                    mimeType = cloudFile.mimeType.ifBlank { "text/plain" },
                    sizeBytes = cloudFile.sizeBytes,
                    kind = AttachmentKind.TEXT_DOCUMENT,
                    extractedText = text
                )
            }

            CloudFileKind.IMAGE -> {
                val b64 = cloudFile.base64Data ?: return@withContext null
                val raw = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                    ?: return@withContext null
                val bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@withContext null
                AttachedFileData(
                    name = cloudFile.name,
                    mimeType = cloudFile.mimeType.ifBlank { "image/jpeg" },
                    sizeBytes = raw.size.toLong(),
                    kind = AttachmentKind.IMAGE,
                    bitmap = bitmap
                )
            }

            CloudFileKind.DOCUMENT -> {
                val b64 = cloudFile.base64Data ?: return@withContext null
                val raw = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                    ?: return@withContext null
                AttachedFileData(
                    name = cloudFile.name,
                    mimeType = cloudFile.mimeType.ifBlank { "application/pdf" },
                    sizeBytes = raw.size.toLong(),
                    kind = AttachmentKind.BINARY_INLINE,
                    bytes = raw
                )
            }
        }
    }

    private fun compressBitmapForCloud(source: Bitmap): ByteArray {
        val qualities = listOf(86, 72, 58)
        val maxDims = listOf(1024, 720, 512)
        var lastBytes = ByteArray(0)
        var createdScaled: Bitmap? = null

        try {
            for (maxDim in maxDims) {
                val scale = minOf(1f, maxDim.toFloat() / maxOf(source.width, source.height).toFloat())
                val working = if (scale < 1f) {
                    val w = (source.width * scale).toInt().coerceAtLeast(1)
                    val h = (source.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(source, w, h, true).also {
                        createdScaled?.recycle()
                        createdScaled = it
                    }
                } else {
                    source
                }

                for (q in qualities) {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, q, out)
                    lastBytes = out.toByteArray()
                    if (lastBytes.size <= MAX_CLOUD_BINARY_BYTES) {
                        return lastBytes
                    }
                }
            }
            return lastBytes
        } finally {
            createdScaled?.let { scaled ->
                if (scaled !== source && !scaled.isRecycled) {
                    scaled.recycle()
                }
            }
        }
    }
}
