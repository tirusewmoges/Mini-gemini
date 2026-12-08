package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.ApkDownloadEvent
import com.example.data.AppUpdater
import com.example.data.RemoteApkInfo
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalUiScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdateSheet(
    onDismiss: () -> Unit
) {
    val uiScale = LocalUiScale.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = (16f * uiScale.spacingFactor).dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy((12f * uiScale.spacingFactor).dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = AppIcons.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "In-App Updater",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Check, download, and install the latest Mini Gemini build inside the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }

            AppUpdaterPanel()
        }
    }
}

@Composable
fun AppUpdaterPanel(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val spacing = LocalUiScale.current.spacingFactor

    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    var remoteInfo by remember { mutableStateOf<RemoteApkInfo?>(null) }
    var localArchiveInfo by remember { mutableStateOf(AppUpdater.readLocalApkInfo(context)) }
    var canInstallUnknownSources by remember {
        mutableStateOf(AppUpdater.canRequestPackageInstalls(context))
    }

    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var statusText by remember {
        mutableStateOf(
            localArchiveInfo?.let { (_, verName, verCode) ->
                "Update package ready (v$verName • build $verCode). Tap Install Update."
            } ?: "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}). Tap Check Update."
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstallUnknownSources = AppUpdater.canRequestPackageInstalls(context)
                localArchiveInfo = AppUpdater.readLocalApkInfo(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy((10f * spacing).dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding((12f * spacing).dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                remoteInfo?.let { info ->
                    val sizeLabel = AppUpdater.formatBytes(info.remoteSizeBytes)
                    val modifiedLabel = info.lastModified?.let { " • $it" }.orEmpty()
                    Text(
                        text = "Latest Update Package: $sizeLabel$modifiedLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        AnimatedVisibility(visible = errorText != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (isDownloading) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (totalBytes > 0L) {
                                "Downloading ${(progressFraction * 100).toInt()}% • ${AppUpdater.formatBytes(downloadedBytes)} / ${AppUpdater.formatBytes(totalBytes)}"
                            } else {
                                "Downloading ${AppUpdater.formatBytes(downloadedBytes)}…"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = {
                                downloadJob?.cancel()
                                downloadJob = null
                                isDownloading = false
                                statusText = "Download cancelled."
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                    if (totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        if (!canInstallUnknownSources && localArchiveInfo != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Android requires \"Allow from this source\" to install downloaded APK updates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(AppUpdater.createUnknownSourcesSettingsIntent(context))
                            }.onFailure { err ->
                                errorText = err.localizedMessage ?: "Unable to open install permission settings."
                            }
                        },
                        modifier = Modifier.testTag("allow_unknown_sources_button")
                    ) {
                        Text("Allow Install Permission")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (!isChecking && !isDownloading) {
                        errorText = null
                        isChecking = true
                        statusText = "Checking update server…"
                        scope.launch {
                            AppUpdater.checkRemoteApkInfo(context)
                                .onSuccess { info ->
                                    remoteInfo = info
                                    localArchiveInfo = AppUpdater.readLocalApkInfo(context)
                                    val sizeStr = AppUpdater.formatBytes(info.remoteSizeBytes)
                                    statusText = if (info.isDownloadedMatchesRemote) {
                                        "Latest update ($sizeStr) is downloaded and ready to install."
                                    } else {
                                        "Update available ($sizeStr). Tap Download APK to fetch it."
                                    }
                                }
                                .onFailure { err ->
                                    errorText = err.localizedMessage ?: "Failed to check for updates."
                                    statusText = "Update check failed."
                                }
                            isChecking = false
                        }
                    }
                },
                enabled = !isChecking && !isDownloading,
                modifier = Modifier
                    .weight(1f)
                    .testTag("check_update_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isChecking) "Checking…" else "Check Update", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Button(
                onClick = {
                    if (!isDownloading) {
                        errorText = null
                        isDownloading = true
                        downloadedBytes = 0L
                        totalBytes = 0L
                        progressFraction = 0f
                        downloadJob = scope.launch {
                            try {
                                AppUpdater.downloadApk(context).collect { event ->
                                    when (event) {
                                        is ApkDownloadEvent.Progress -> {
                                            downloadedBytes = event.bytesDownloaded
                                            totalBytes = event.totalBytes
                                            progressFraction = if (event.totalBytes > 0L) {
                                                event.bytesDownloaded.toFloat() / event.totalBytes.toFloat()
                                            } else {
                                                0f
                                            }
                                        }

                                        is ApkDownloadEvent.Completed -> {
                                            localArchiveInfo = Triple(
                                                event.packageName,
                                                event.versionName,
                                                event.versionCode
                                            )
                                            canInstallUnknownSources = AppUpdater.canRequestPackageInstalls(context)
                                            statusText = "Downloaded ${AppUpdater.formatBytes(event.file.length())} (v${event.versionName}). Ready to install!"
                                        }
                                    }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                errorText = e.localizedMessage ?: "Failed to download APK update."
                                statusText = "Download failed."
                            } finally {
                                isDownloading = false
                            }
                        }
                    }
                },
                enabled = !isDownloading && !isChecking,
                modifier = Modifier
                    .weight(1f)
                    .testTag("download_update_button")
            ) {
                Icon(
                    imageVector = AppIcons.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (localArchiveInfo != null) "Re-download" else "Download APK",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (localArchiveInfo != null) {
            Button(
                onClick = {
                    errorText = null
                    canInstallUnknownSources = AppUpdater.canRequestPackageInstalls(context)
                    if (!canInstallUnknownSources) {
                        runCatching {
                            context.startActivity(AppUpdater.createUnknownSourcesSettingsIntent(context))
                        }.onFailure { err ->
                            errorText = err.localizedMessage ?: "Please allow installing unknown apps in Android Settings."
                        }
                    } else {
                        val apkFile = AppUpdater.getDownloadedApkFile(context)
                        AppUpdater.launchApkInstaller(context, apkFile)
                            .onFailure { err ->
                                errorText = err.localizedMessage ?: "Could not open Android Package Installer."
                            }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("install_update_button")
            ) {
                Icon(
                    imageVector = AppIcons.SystemUpdate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val ver = localArchiveInfo?.second ?: "latest"
                Text("Install Update (v$ver)")
            }
        }

        if (localArchiveInfo != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        AppUpdater.clearDownloadedApk(context)
                        localArchiveInfo = null
                        statusText = "Cleared cached update APK."
                    }
                ) {
                    Text("Clear Cached APK")
                }
            }
        }
    }
}
