package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

const val DEFAULT_APK_UPDATE_URL =
    "https://raw.githubusercontent.com/tirusewmoges/Mini-gemini/main/apk/mini-gemini-debug.apk"

private const val UPDATER_PREFS = "mini_gemini_updater_prefs"
private const val KEY_UPDATE_URL = "apk_update_url"
private const val KEY_REMOTE_ETAG = "last_remote_etag"
private const val KEY_DOWNLOADED_ETAG = "downloaded_etag"
private const val KEY_LAST_CHECK_MS = "last_check_ms"
private const val APK_DIR_NAME = "apk_updates"
private const val APK_FILE_NAME = "mini-gemini-debug.apk"
private const val BUFFER_SIZE = 16 * 1024

data class RemoteApkInfo(
    val url: String,
    val remoteSizeBytes: Long,
    val remoteEtag: String?,
    val lastModified: String?,
    val hasDownloadedApk: Boolean,
    val downloadedSizeBytes: Long,
    val downloadedVersionName: String?,
    val downloadedVersionCode: Long?,
    val downloadedPackageName: String?,
    val isDownloadedMatchesRemote: Boolean
)

sealed interface ApkDownloadEvent {
    data class Progress(
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : ApkDownloadEvent

    data class Completed(
        val file: File,
        val packageName: String,
        val versionName: String,
        val versionCode: Long
    ) : ApkDownloadEvent
}

object AppUpdater {

    fun getSavedUpdateUrl(context: Context): String {
        val prefs = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_UPDATE_URL, null)?.trim()
        return if (!saved.isNullOrEmpty() && saved.startsWith("https://")) saved else DEFAULT_APK_UPDATE_URL
    }

    fun saveUpdateUrl(context: Context, url: String): String {
        val clean = url.trim().ifEmpty { DEFAULT_APK_UPDATE_URL }
        context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UPDATE_URL, clean)
            .apply()
        return clean
    }

    fun getLastCheckedTimestamp(context: Context): Long {
        return context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CHECK_MS, 0L)
    }

    fun getUpdateDirectory(context: Context): File {
        return File(context.cacheDir, APK_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getDownloadedApkFile(context: Context): File {
        return File(getUpdateDirectory(context), APK_FILE_NAME)
    }

    fun clearDownloadedApk(context: Context) {
        val dir = getUpdateDirectory(context)
        dir.listFiles()?.forEach { it.delete() }
        context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_DOWNLOADED_ETAG)
            .apply()
    }

    suspend fun checkRemoteApkInfo(
        context: Context,
        apkUrl: String = getSavedUpdateUrl(context)
    ): Result<RemoteApkInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = apkUrl.trim().ifEmpty { DEFAULT_APK_UPDATE_URL }
            require(cleanUrl.startsWith("https://")) {
                "Update URL must start with https://"
            }

            var contentLength = -1L
            var etag: String? = null
            var lastModified: String? = null

            val headConn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "MiniGemini-Android-Updater")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                val code = headConn.responseCode
                if (code in 200..299) {
                    contentLength = headConn.contentLengthLongCompat()
                    etag = headConn.getHeaderField("ETag")?.trim('"')
                    lastModified = headConn.getHeaderField("Last-Modified")
                } else {
                    headConn.disconnect()
                    // Fallback GET with Range header if server doesn't allow HEAD cleanly
                    val probeConn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        connectTimeout = 15_000
                        readTimeout = 15_000
                        setRequestProperty("Range", "bytes=0-0")
                        setRequestProperty("User-Agent", "MiniGemini-Android-Updater")
                    }
                    try {
                        val probeCode = probeConn.responseCode
                        if (probeCode !in 200..299 && probeCode != 206) {
                            throw IllegalStateException("GitHub returned HTTP $probeCode while checking update.")
                        }
                        val contentRange = probeConn.getHeaderField("Content-Range")
                        contentLength = contentRange
                            ?.substringAfterLast('/')
                            ?.toLongOrNull()
                            ?: probeConn.contentLengthLongCompat()
                        etag = probeConn.getHeaderField("ETag")?.trim('"')
                        lastModified = probeConn.getHeaderField("Last-Modified")
                    } finally {
                        probeConn.disconnect()
                    }
                }
            } finally {
                headConn.disconnect()
            }

            val prefs = context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
            prefs.edit()
                .putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis())
                .apply {
                    if (!etag.isNullOrBlank()) putString(KEY_REMOTE_ETAG, etag)
                }
                .apply()

            val localFile = getDownloadedApkFile(context)
            val archiveInfo = if (localFile.exists() && localFile.length() > 100_000L) {
                readArchiveInfo(context, localFile)
            } else {
                null
            }
            val downloadedEtag = prefs.getString(KEY_DOWNLOADED_ETAG, null)
            val matchesRemote = archiveInfo != null && (
                (!etag.isNullOrBlank() && etag == downloadedEtag) ||
                    (contentLength > 0L && localFile.length() == contentLength)
                )

            RemoteApkInfo(
                url = cleanUrl,
                remoteSizeBytes = contentLength,
                remoteEtag = etag,
                lastModified = lastModified,
                hasDownloadedApk = archiveInfo != null,
                downloadedSizeBytes = if (localFile.exists()) localFile.length() else 0L,
                downloadedVersionName = archiveInfo?.versionName,
                downloadedVersionCode = archiveInfo?.let { versionCodeCompat(it) },
                downloadedPackageName = archiveInfo?.packageName,
                isDownloadedMatchesRemote = matchesRemote
            )
        }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String = getSavedUpdateUrl(context)
    ): Flow<ApkDownloadEvent> = flow {
        val cleanUrl = apkUrl.trim().ifEmpty { DEFAULT_APK_UPDATE_URL }
        require(cleanUrl.startsWith("https://")) {
            "Update URL must start with https://"
        }

        val dir = getUpdateDirectory(context)
        val partFile = File(dir, "$APK_FILE_NAME.part")
        val targetFile = File(dir, APK_FILE_NAME)
        if (partFile.exists()) partFile.delete()

        val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "MiniGemini-Android-Updater")
            setRequestProperty("Cache-Control", "no-cache")
        }

        try {
            val responseCode = conn.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("Download failed with HTTP $responseCode.")
            }

            val totalBytes = conn.contentLengthLongCompat()
            val etag = conn.getHeaderField("ETag")?.trim('"')
            val buffer = ByteArray(BUFFER_SIZE)
            var downloaded = 0L
            var lastEmitBytes = 0L

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastEmitBytes >= 128 * 1024 ||
                            (totalBytes > 0L && downloaded >= totalBytes)
                        ) {
                            lastEmitBytes = downloaded
                            emit(ApkDownloadEvent.Progress(downloaded, totalBytes))
                        }
                    }
                    output.flush()
                }
            }

            emit(ApkDownloadEvent.Progress(downloaded, if (totalBytes > 0L) totalBytes else downloaded))

            if (downloaded < 250_000L) {
                partFile.delete()
                throw IllegalStateException("Downloaded file is too small ($downloaded bytes) to be a valid Android APK.")
            }

            val archiveInfo = readArchiveInfo(context, partFile)
                ?: run {
                    partFile.delete()
                    throw IllegalStateException("Downloaded file is not a valid Android APK package.")
                }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            context.getSharedPreferences(UPDATER_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DOWNLOADED_ETAG, etag.orEmpty())
                .apply()

            emit(
                ApkDownloadEvent.Completed(
                    file = targetFile,
                    packageName = archiveInfo.packageName,
                    versionName = archiveInfo.versionName ?: BuildConfig.VERSION_NAME,
                    versionCode = versionCodeCompat(archiveInfo)
                )
            )
        } finally {
            conn.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    fun readLocalApkInfo(context: Context): Triple<String, String, Long>? {
        val file = getDownloadedApkFile(context)
        if (!file.exists() || file.length() < 100_000L) return null
        val info = readArchiveInfo(context, file) ?: return null
        return Triple(
            info.packageName,
            info.versionName ?: "1.0",
            versionCodeCompat(info)
        )
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists() && apkFile.length() > 100_000L) {
            "Update APK file is missing or incomplete."
        }
        val apkUri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    @Suppress("DEPRECATION")
    private fun readArchiveInfo(context: Context, apkFile: File): PackageInfo? {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun versionCodeCompat(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    private fun HttpURLConnection.contentLengthLongCompat(): Long {
        val raw = getHeaderField("Content-Length")?.toLongOrNull()
        if (raw != null && raw > 0L) return raw
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            contentLengthLong
        } else {
            contentLength.toLong()
        }
    }
}
