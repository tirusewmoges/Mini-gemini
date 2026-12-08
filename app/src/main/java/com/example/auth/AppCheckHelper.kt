package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val APPCHECK_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_PREFS_NAME = "mini_gemini_appcheck_harness"
private const val KEY_HAS_HARNESS_TOKEN = "has_harness_token"
private const val KEY_CUSTOM_DEBUG_TOKEN = "custom_debug_token"
private const val KEY_APP_CHECK_MODE = "app_check_mode"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val DUMMY_ERROR_TOKEN_PREFIX = "eyJlcnJvciI6"
private const val RATE_LIMIT_COOLDOWN_MS = 120_000L

enum class AppCheckMode(
    val label: String,
    val description: String
) {
    AUTO_RECAPTCHA(
        label = "Auto reCAPTCHA",
        description = "Caches valid tokens and reuses them instead of re-checking every launch."
    ),
    MANUAL_RECAPTCHA(
        label = "Manual reCAPTCHA",
        description = "Stops automatic background checks; only verifies when you tap Verify Now."
    ),
    DEBUG_UUID(
        label = "Debug UUID",
        description = "Bypasses reCAPTCHA completely using a registered Debug Key UUID."
    );

    companion object {
        fun fromRaw(raw: String?): AppCheckMode =
            entries.firstOrNull { it.name == raw } ?: AUTO_RECAPTCHA
    }
}

data class AppCheckVerification(
    val isValid: Boolean,
    val provider: String,
    val detail: String,
    val fromCache: Boolean = false
)

object AppCheckDiagnostics {
    @Volatile
    var activeProvider: String = "Initializing"
        internal set

    @Volatile
    var activeMode: AppCheckMode = AppCheckMode.AUTO_RECAPTCHA
        internal set

    @Volatile
    var lastErrorDetail: String? = null
        internal set

    @Volatile
    var rateLimitedUntilMs: Long = 0L
        internal set

    fun isRateLimited(): Boolean = System.currentTimeMillis() < rateLimitedUntilMs

    fun remainingCooldownSeconds(): Int {
        val diff = rateLimitedUntilMs - System.currentTimeMillis()
        return if (diff <= 0L) 0 else ((diff + 999L) / 1000L).toInt()
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val harnessPrefs = context.getSharedPreferences(
            HARNESS_PREFS_NAME,
            Context.MODE_PRIVATE
        )

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures the harness debug token is persisted
                // before DebugAppCheckProviderFactory initializes.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                harnessPrefs.edit()
                    .putBoolean(KEY_HAS_HARNESS_TOKEN, true)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeMode = AppCheckMode.DEBUG_UUID
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "App Check debug secret configured from launch intent.")
                return
            }

            val savedMode = resolveSavedMode(harnessPrefs)
            AppCheckDiagnostics.activeMode = savedMode

            if (savedMode == AppCheckMode.DEBUG_UUID) {
                val uuid = getOrCreateDebugUuid(context)
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, uuid)
                    .commit()
                val appCheck = FirebaseAppCheck.getInstance()
                appCheck.setTokenAutoRefreshEnabled(true)
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeProvider = "Debug Token (UUID)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed from saved/generated UUID.")
                return
            }

            val hasHarnessToken = harnessPrefs.getBoolean(KEY_HAS_HARNESS_TOKEN, false)
            val savedDebugSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
            if (hasHarnessToken && !savedDebugSecret.isNullOrEmpty()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeMode = AppCheckMode.DEBUG_UUID
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness Cached)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed from harness cache.")
                return
            }

            // Clear unregistered leftover debug token once before switching to reCAPTCHA.
            if (!savedDebugSecret.isNullOrEmpty() && savedMode != AppCheckMode.DEBUG_UUID) {
                debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
                context.getSharedPreferences(
                    "$APPCHECK_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                ).edit().clear().commit()
                Log.d(TAG, "Cleared stale debug App Check cache before reCAPTCHA init.")
            }

            if (installRecaptchaProvider(context, autoRefresh = savedMode == AppCheckMode.AUTO_RECAPTCHA)) {
                return
            }

            val fallbackUuid = getOrCreateDebugUuid(context)
            debugPrefs.edit().putString(DEBUG_SECRET_KEY, fallbackUuid).commit()
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppCheckDiagnostics.activeMode = AppCheckMode.DEBUG_UUID
            AppCheckDiagnostics.activeProvider = "Debug Token (Fallback UUID)"
            Log.w(TAG, "Fallback DebugAppCheckProviderFactory installed.")
        } else {
            val savedMode = resolveSavedMode(harnessPrefs)
            AppCheckDiagnostics.activeMode = if (savedMode == AppCheckMode.MANUAL_RECAPTCHA) {
                AppCheckMode.MANUAL_RECAPTCHA
            } else {
                AppCheckMode.AUTO_RECAPTCHA
            }
            installRecaptchaProvider(
                context,
                autoRefresh = AppCheckDiagnostics.activeMode == AppCheckMode.AUTO_RECAPTCHA
            )
        }
    } catch (e: Exception) {
        AppCheckDiagnostics.activeProvider = "Error"
        AppCheckDiagnostics.lastErrorDetail = e.localizedMessage ?: "Init failed"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun resolveSavedMode(harnessPrefs: android.content.SharedPreferences): AppCheckMode {
    val raw = harnessPrefs.getString(KEY_APP_CHECK_MODE, null)
    if (raw != null) return AppCheckMode.fromRaw(raw)
    val customToken = harnessPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null)
    return if (!customToken.isNullOrBlank()) AppCheckMode.DEBUG_UUID else AppCheckMode.AUTO_RECAPTCHA
}

fun getAppCheckMode(context: Context): AppCheckMode {
    val harnessPrefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    return resolveSavedMode(harnessPrefs)
}

fun getFirebaseProjectId(context: Context): String {
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        FirebaseApp.getInstance().options.projectId?.takeIf { it.isNotBlank() }
            ?: "your Firebase project"
    } catch (_: Exception) {
        "your Firebase project"
    }
}

fun getOrCreateDebugUuid(context: Context): String {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val harnessPrefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    val debugPrefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    val custom = harnessPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null)?.trim()
    if (!custom.isNullOrEmpty()) return custom

    val sdkSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)?.trim()
    if (!sdkSecret.isNullOrEmpty()) {
        harnessPrefs.edit().putString(KEY_CUSTOM_DEBUG_TOKEN, sdkSecret).commit()
        return sdkSecret
    }

    val generated = UUID.randomUUID().toString()
    harnessPrefs.edit().putString(KEY_CUSTOM_DEBUG_TOKEN, generated).commit()
    return generated
}

fun regenerateDebugUuid(context: Context): String {
    val fresh = UUID.randomUUID().toString()
    val harnessPrefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    harnessPrefs.edit().putString(KEY_CUSTOM_DEBUG_TOKEN, fresh).commit()
    if (getAppCheckMode(context) == AppCheckMode.DEBUG_UUID) {
        saveCustomDebugToken(context, fresh)
    }
    return fresh
}

fun setAppCheckMode(context: Context, mode: AppCheckMode) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    val app = FirebaseApp.getInstance()
    val harnessPrefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    val debugPrefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${app.persistenceKey}",
        Context.MODE_PRIVATE
    )
    val previousMode = resolveSavedMode(harnessPrefs)
    harnessPrefs.edit().putString(KEY_APP_CHECK_MODE, mode.name).commit()
    AppCheckDiagnostics.activeMode = mode

    when (mode) {
        AppCheckMode.DEBUG_UUID -> {
            val uuid = getOrCreateDebugUuid(context)
            if (previousMode != AppCheckMode.DEBUG_UUID) {
                context.getSharedPreferences(
                    "$APPCHECK_STORE_PREFIX${app.persistenceKey}",
                    Context.MODE_PRIVATE
                ).edit().clear().commit()
            }
            debugPrefs.edit().putString(DEBUG_SECRET_KEY, uuid).commit()
            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.setTokenAutoRefreshEnabled(true)
            appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
            AppCheckDiagnostics.activeProvider = "Debug Token (UUID)"
            AppCheckDiagnostics.lastErrorDetail = null
            AppCheckDiagnostics.rateLimitedUntilMs = 0L
        }

        AppCheckMode.MANUAL_RECAPTCHA, AppCheckMode.AUTO_RECAPTCHA -> {
            if (previousMode == AppCheckMode.DEBUG_UUID) {
                debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
                context.getSharedPreferences(
                    "$APPCHECK_STORE_PREFIX${app.persistenceKey}",
                    Context.MODE_PRIVATE
                ).edit().clear().commit()
            }
            val autoRefresh = (mode == AppCheckMode.AUTO_RECAPTCHA)
            if (previousMode != mode || AppCheckDiagnostics.activeProvider.startsWith("Debug")) {
                installRecaptchaProvider(context, autoRefresh = autoRefresh)
            } else {
                FirebaseAppCheck.getInstance().setTokenAutoRefreshEnabled(autoRefresh)
                AppCheckDiagnostics.activeProvider =
                    if (autoRefresh) "reCAPTCHA (Auto)" else "reCAPTCHA (Manual)"
            }
        }
    }
}

private fun installRecaptchaProvider(context: Context, autoRefresh: Boolean): Boolean {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        return false
    }
    val siteKey = context.getString(resId)
    if (siteKey.isBlank()) {
        Log.e(TAG, "recaptcha_site_key resource string is blank.")
        return false
    }
    val appCheck = FirebaseAppCheck.getInstance()
    appCheck.setTokenAutoRefreshEnabled(autoRefresh)
    appCheck.installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
    )
    AppCheckDiagnostics.activeProvider =
        if (autoRefresh) "reCAPTCHA (Auto)" else "reCAPTCHA (Manual)"
    AppCheckDiagnostics.lastErrorDetail = null
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (autoRefresh=$autoRefresh).")
    return true
}

fun hasCustomDebugToken(context: Context): Boolean {
    val prefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    return !prefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null).isNullOrBlank()
}

fun saveCustomDebugToken(context: Context, token: String) {
    val clean = token.trim()
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    val harnessPrefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    val app = FirebaseApp.getInstance()
    val debugPrefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${app.persistenceKey}",
        Context.MODE_PRIVATE
    )

    context.getSharedPreferences(
        "$APPCHECK_STORE_PREFIX${app.persistenceKey}",
        Context.MODE_PRIVATE
    ).edit().clear().commit()

    if (clean.isEmpty()) {
        harnessPrefs.edit()
            .remove(KEY_CUSTOM_DEBUG_TOKEN)
            .putString(KEY_APP_CHECK_MODE, AppCheckMode.AUTO_RECAPTCHA.name)
            .commit()
        debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
        AppCheckDiagnostics.activeMode = AppCheckMode.AUTO_RECAPTCHA
        installRecaptchaProvider(context, autoRefresh = true)
    } else {
        harnessPrefs.edit()
            .putString(KEY_CUSTOM_DEBUG_TOKEN, clean)
            .putString(KEY_APP_CHECK_MODE, AppCheckMode.DEBUG_UUID.name)
            .commit()
        debugPrefs.edit().putString(DEBUG_SECRET_KEY, clean).commit()
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)
        appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        AppCheckDiagnostics.activeMode = AppCheckMode.DEBUG_UUID
        AppCheckDiagnostics.activeProvider = "Debug Token (UUID)"
        AppCheckDiagnostics.lastErrorDetail = null
        AppCheckDiagnostics.rateLimitedUntilMs = 0L
    }
}

fun resetRecaptchaClient(context: Context) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    val app = FirebaseApp.getInstance()
    context.getSharedPreferences(
        "$APPCHECK_STORE_PREFIX${app.persistenceKey}",
        Context.MODE_PRIVATE
    ).edit().clear().commit()
    val mode = getAppCheckMode(context)
    if (mode != AppCheckMode.DEBUG_UUID) {
        AppCheckDiagnostics.rateLimitedUntilMs = 0L
        installRecaptchaProvider(context, autoRefresh = mode == AppCheckMode.AUTO_RECAPTCHA)
    }
}

suspend fun refreshAndVerifyAppCheck(
    context: Context,
    forceRefresh: Boolean = false
): AppCheckVerification {
    if (AppCheckDiagnostics.activeMode != AppCheckMode.DEBUG_UUID &&
        AppCheckDiagnostics.isRateLimited()
    ) {
        val secs = AppCheckDiagnostics.remainingCooldownSeconds()
        return AppCheckVerification(
            isValid = false,
            provider = AppCheckDiagnostics.activeProvider,
            detail = "reCAPTCHA cooldown (${secs}s left) after too many attempts. Switch to Debug UUID or wait before retrying."
        )
    }

    // Always try cached token first so we do not hammer reCAPTCHA unnecessarily.
    val cachedAttempt = inspectTokenOnce(forceRefresh = false)
    if (cachedAttempt.isValid) {
        return cachedAttempt
    }

    // In Manual reCAPTCHA mode, never force a network attestation unless the caller explicitly requested it.
    if (!forceRefresh && AppCheckDiagnostics.activeMode == AppCheckMode.MANUAL_RECAPTCHA) {
        return cachedAttempt
    }

    return if (forceRefresh) {
        inspectTokenOnce(forceRefresh = true)
    } else {
        cachedAttempt
    }
}

private suspend fun inspectTokenOnce(forceRefresh: Boolean): AppCheckVerification {
    return try {
        val tokenResult = FirebaseAppCheck.getInstance().getToken(forceRefresh).await()
        val token = tokenResult.token
        val err = tokenResult.error
        if (err != null || token.isBlank() || token.startsWith(DUMMY_ERROR_TOKEN_PREFIX)) {
            val rawDetail = err?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Attestation rejected by ${AppCheckDiagnostics.activeProvider}."
            recordRateLimitIfNeeded(rawDetail)
            AppCheckDiagnostics.lastErrorDetail = rawDetail
            AppCheckVerification(
                isValid = false,
                provider = AppCheckDiagnostics.activeProvider,
                detail = "Failed (${AppCheckDiagnostics.activeProvider}): $rawDetail"
            )
        } else {
            AppCheckDiagnostics.lastErrorDetail = null
            AppCheckDiagnostics.rateLimitedUntilMs = 0L
            AppCheckVerification(
                isValid = true,
                provider = AppCheckDiagnostics.activeProvider,
                detail = if (forceRefresh) {
                    "Verified (${AppCheckDiagnostics.activeProvider})"
                } else {
                    "Ready (${AppCheckDiagnostics.activeProvider}, cached)"
                },
                fromCache = !forceRefresh
            )
        }
    } catch (e: Exception) {
        val rawDetail = e.localizedMessage ?: "Unknown App Check error"
        recordRateLimitIfNeeded(rawDetail)
        AppCheckDiagnostics.lastErrorDetail = rawDetail
        Log.e(TAG, "App Check token verification failed", e)
        AppCheckVerification(
            isValid = false,
            provider = AppCheckDiagnostics.activeProvider,
            detail = "Failed (${AppCheckDiagnostics.activeProvider}): $rawDetail"
        )
    }
}

private fun recordRateLimitIfNeeded(detail: String) {
    val lower = detail.lowercase()
    if ("too many" in lower || "429" in lower || "throttl" in lower || "quota" in lower) {
        AppCheckDiagnostics.rateLimitedUntilMs = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
    }
}

suspend fun verifyAppCheckTokenStatus(
    context: Context,
    forceRefresh: Boolean = false
): String {
    return refreshAndVerifyAppCheck(context, forceRefresh = forceRefresh).detail
}
