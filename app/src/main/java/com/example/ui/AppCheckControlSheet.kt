package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.AppCheckDiagnostics
import com.example.auth.AppCheckMode
import com.example.auth.getAppCheckMode
import com.example.auth.getFirebaseProjectId
import com.example.auth.getOrCreateDebugUuid
import com.example.auth.refreshAndVerifyAppCheck
import com.example.auth.regenerateDebugUuid
import com.example.auth.resetRecaptchaClient
import com.example.auth.saveCustomDebugToken
import com.example.auth.setAppCheckMode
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
                        text = "App Check & Debug UUID",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Switch between Auto reCAPTCHA, Manual reCAPTCHA, or Debug UUID.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }

            AppCheckControlPanel(
                onVerifiedReady = onRetryReady
            )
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
    val uiScale = LocalUiScale.current
    val spacing = uiScale.spacingFactor

    var selectedMode by remember { mutableStateOf(getAppCheckMode(context)) }
    var currentUuid by remember { mutableStateOf(getOrCreateDebugUuid(context)) }
    var customUuidDraft by remember { mutableStateOf("") }
    var statusText by remember {
        mutableStateOf(
            if (AppCheckDiagnostics.isRateLimited()) {
                "reCAPTCHA cooldown (${AppCheckDiagnostics.remainingCooldownSeconds()}s left). Switch to Debug UUID to bypass."
            } else {
                "Active: ${AppCheckDiagnostics.activeProvider}"
            }
        )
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

        Text(
            text = "Verification Mode",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppCheckMode.entries.forEach { mode ->
                val isSelected = selectedMode == mode
                val modeTag = when (mode) {
                    AppCheckMode.AUTO_RECAPTCHA -> "appcheck_mode_auto"
                    AppCheckMode.MANUAL_RECAPTCHA -> "appcheck_mode_manual"
                    AppCheckMode.DEBUG_UUID -> "appcheck_mode_debug"
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            selectedMode = mode
                            setAppCheckMode(context, mode)
                            statusText = "Switched to ${mode.label} (${AppCheckDiagnostics.activeProvider})"
                            copiedFeedback = false
                        }
                        .testTag(modeTag),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding((12f * spacing).dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.Check else AppIcons.VerifiedUser,
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
                Text("Force Verify")
            }

            if (selectedMode != AppCheckMode.DEBUG_UUID) {
                TextButton(
                    onClick = {
                        resetRecaptchaClient(context)
                        statusText = "reCAPTCHA client & cooldown reset."
                    },
                    modifier = Modifier.testTag("reset_recaptcha_button")
                ) {
                    Text("Reset reCAPTCHA")
                }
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
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "How to register your Debug Key UUID (stops Too Many Attempts forever):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "1. Tap \"Copy UUID\" above.\n" +
                        "2. Open Firebase Console → Project \"$projectId\" → App Check → Apps → Mini Gemini → (⋮) Manage debug tokens → Add debug token.\n" +
                        "3. Paste the UUID, save it, then switch Mode above to \"Debug UUID\" and tap \"Verify Cached\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedTextField(
            value = customUuidDraft,
            onValueChange = { customUuidDraft = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_debug_uuid_input"),
            placeholder = { Text("Or paste an existing Debug UUID here…") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            FilterChip(
                selected = selectedMode == AppCheckMode.DEBUG_UUID,
                onClick = {
                    val tokenToApply = customUuidDraft.trim().ifEmpty { currentUuid }
                    saveCustomDebugToken(context, tokenToApply)
                    currentUuid = tokenToApply
                    customUuidDraft = ""
                    selectedMode = AppCheckMode.DEBUG_UUID
                    statusText = "Debug UUID active. Tap Verify Cached after adding it in Firebase Console."
                },
                label = {
                    Text(
                        if (customUuidDraft.isNotBlank()) "Save & Enable Debug UUID"
                        else "Enable Debug UUID Mode"
                    )
                },
                modifier = Modifier.testTag("apply_debug_uuid_button")
            )
        }
    }
}
