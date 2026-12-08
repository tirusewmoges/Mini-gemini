package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.AppCheckDiagnostics
import com.example.auth.getAppCheckConsoleUrl
import com.example.auth.getFirebaseProjectId
import com.example.auth.getOrCreateDebugUuid
import com.example.auth.refreshAndVerifyAppCheck
import com.example.auth.regenerateDebugUuid
import com.example.auth.saveCustomDebugToken
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalUiScale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCheckControlSheet(
    onDismiss: () -> Unit,
    onRetryReady: (() -> Unit)? = null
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
                    imageVector = AppIcons.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Check & Debug Key UUID",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "reCAPTCHA is permanently removed. Verified via Debug UUID / Play Integrity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }

            AppCheckControlPanel(onVerifiedReady = onRetryReady)
        }
    }
}

@Composable
fun AppCheckControlPanel(
    modifier: Modifier = Modifier,
    onVerifiedReady: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val spacing = LocalUiScale.current.spacingFactor

    var currentUuid by remember { mutableStateOf(getOrCreateDebugUuid(context)) }
    var customUuidDraft by remember { mutableStateOf("") }
    var statusText by remember {
        mutableStateOf("Active provider: ${AppCheckDiagnostics.activeProvider} (Zero reCAPTCHA)")
    }
    var isVerifying by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }
    val projectId = remember { getFirebaseProjectId(context) }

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
                    text = statusText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                AppCheckDiagnostics.lastErrorDetail?.takeIf { it.isNotBlank() }?.let { detail ->
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (!isVerifying) {
                        isVerifying = true
                        statusText = "Checking cached App Check token…"
                        scope.launch {
                            val result = refreshAndVerifyAppCheck(context, forceRefresh = false)
                            statusText = result.detail
                            isVerifying = false
                            if (result.isValid) onVerifiedReady?.invoke()
                        }
                    }
                },
                enabled = !isVerifying,
                modifier = Modifier.testTag("verify_appcheck_cached_button")
            ) {
                Text(if (isVerifying) "Checking…" else "Verify Cached")
            }

            OutlinedButton(
                onClick = {
                    if (!isVerifying) {
                        isVerifying = true
                        statusText = "Requesting fresh token…"
                        scope.launch {
                            val result = refreshAndVerifyAppCheck(context, forceRefresh = true)
                            statusText = result.detail
                            isVerifying = false
                            if (result.isValid) onVerifiedReady?.invoke()
                        }
                    }
                },
                enabled = !isVerifying,
                modifier = Modifier.testTag("verify_appcheck_force_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Verify Fresh")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Your Debug Key UUID",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding((12f * spacing).dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = currentUuid,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(currentUuid))
                            copiedFeedback = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_debug_uuid_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copiedFeedback) "UUID Copied!" else "Copy UUID")
                    }
                    OutlinedButton(
                        onClick = {
                            currentUuid = regenerateDebugUuid(context)
                            copiedFeedback = false
                            statusText = "Generated new Debug Key UUID."
                        },
                        modifier = Modifier.testTag("regenerate_debug_uuid_button")
                    ) {
                        Text("New UUID")
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding((12f * spacing).dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Register once for permanent instant access:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "1. Tap \"Copy UUID\" above.\n" +
                        "2. Open Firebase App Check Console for \"$projectId\" → Apps → Mini Gemini → (⋮) Manage debug tokens → Add debug token.\n" +
                        "3. Paste the UUID, save it, then tap \"Verify Fresh\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(getAppCheckConsoleUrl(context)))
                            )
                        }.onFailure {
                            statusText = "No browser app found to open Firebase Console."
                        }
                    },
                    modifier = Modifier.testTag("open_firebase_appcheck_console_button")
                ) {
                    Text("Open Firebase App Check Console")
                }
            }
        }

        OutlinedTextField(
            value = customUuidDraft,
            onValueChange = { customUuidDraft = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_debug_uuid_input"),
            placeholder = { Text("Or paste an already-registered Debug UUID here…") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            FilterChip(
                selected = customUuidDraft.isNotBlank(),
                onClick = {
                    val tokenToApply = customUuidDraft.trim().ifEmpty { currentUuid }
                    saveCustomDebugToken(context, tokenToApply)
                    currentUuid = tokenToApply
                    customUuidDraft = ""
                    statusText = "Saved Debug UUID. Tap Verify Fresh to confirm."
                },
                label = {
                    Text(
                        if (customUuidDraft.isNotBlank()) "Save Custom UUID" else "Re-apply Active UUID"
                    )
                },
                modifier = Modifier.testTag("apply_debug_uuid_button")
            )
        }
    }
}
