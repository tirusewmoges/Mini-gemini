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

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val APPCHECK_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_PREFS_NAME = "mini_gemini_appcheck_harness"
private const val KEY_HAS_HARNESS_TOKEN = "has_harness_token"
private const val KEY_CUSTOM_DEBUG_TOKEN = "custom_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val DUMMY_ERROR_TOKEN_PREFIX = "eyJlcnJvciI6"

data class AppCheckVerification(
    val isValid: Boolean,
    val provider: String,
    val detail: String
)

object AppCheckDiagnostics {
    @Volatile
    var activeProvider: String = "Initializing"
        internal set

    @Volatile
    var lastErrorDetail: String? = null
        internal set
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
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "App Check debug secret configured from launch intent.")
                return
            }

            val customDebugToken = harnessPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null)
            if (!customDebugToken.isNullOrBlank()) {
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, customDebugToken.trim())
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeProvider = "Debug Token (Custom)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed from custom token.")
                return
            }

            val hasHarnessToken = harnessPrefs.getBoolean(KEY_HAS_HARNESS_TOKEN, false)
            val savedDebugSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
            if (hasHarnessToken && !savedDebugSecret.isNullOrEmpty()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness Cached)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed from harness cache.")
                return
            }

            // Sideloaded APK on a physical device: purge any unregistered debug secret
            // and reset in-memory/disk token state before installing reCAPTCHA Enterprise.
            if (!savedDebugSecret.isNullOrEmpty()) {
                debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
                context.getSharedPreferences(
                    "$APPCHECK_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                ).edit().clear().commit()
                Log.d(TAG, "Cleared stale unregistered debug App Check cache.")
            }

            if (installRecaptchaProvider(context)) {
                return
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppCheckDiagnostics.activeProvider = "Debug Token (Local Fallback)"
            Log.w(TAG, "Fallback DebugAppCheckProviderFactory installed without token.")
        } else {
            installRecaptchaProvider(context)
        }
    } catch (e: Exception) {
        AppCheckDiagnostics.activeProvider = "Error"
        AppCheckDiagnostics.lastErrorDetail = e.localizedMessage ?: "Init failed"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun installRecaptchaProvider(context: Context): Boolean {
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
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
    )
    AppCheckDiagnostics.activeProvider = "reCAPTCHA Enterprise"
    AppCheckDiagnostics.lastErrorDetail = null
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}

fun hasCustomDebugToken(context: Context): Boolean {
    val prefs = context.getSharedPreferences(HARNESS_PREFS_NAME, Context.MODE_PRIVATE)
    return !prefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null).isNullOrBlank()
}

fun saveCustomDebugToken(context: Context, token: String) {
    val clean = token.trim()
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
        harnessPrefs.edit().remove(KEY_CUSTOM_DEBUG_TOKEN).commit()
        debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
        installRecaptchaProvider(context)
    } else {
        harnessPrefs.edit().putString(KEY_CUSTOM_DEBUG_TOKEN, clean).commit()
        debugPrefs.edit().putString(DEBUG_SECRET_KEY, clean).commit()
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        AppCheckDiagnostics.activeProvider = "Debug Token (Custom)"
        AppCheckDiagnostics.lastErrorDetail = null
    }
}

suspend fun refreshAndVerifyAppCheck(context: Context): AppCheckVerification {
    val firstAttempt = inspectCurrentTokenOnce()
    if (firstAttempt.isValid) {
        return firstAttempt
    }

    // RecaptchaAppCheckProvider caches Recaptcha.fetchTaskClient() permanently for the
    // process lifetime if cold-start init fails once. Resetting & reinstalling the factory
    // clears any failed task client and retries attestation cleanly.
    if (AppCheckDiagnostics.activeProvider == "reCAPTCHA Enterprise") {
        try {
            if (installRecaptchaProvider(context)) {
                val secondAttempt = inspectCurrentTokenOnce()
                if (secondAttempt.isValid) {
                    return secondAttempt
                }
                return secondAttempt
            }
        } catch (e: Exception) {
            Log.e(TAG, "App Check reset/retry failed", e)
        }
    }

    return firstAttempt
}

private suspend fun inspectCurrentTokenOnce(): AppCheckVerification {
    return try {
        val tokenResult = FirebaseAppCheck.getInstance().getToken(true).await()
        val token = tokenResult.token
        val err = tokenResult.error
        if (err != null || token.isBlank() || token.startsWith(DUMMY_ERROR_TOKEN_PREFIX)) {
            val detail = err?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Attestation rejected by ${AppCheckDiagnostics.activeProvider}."
            AppCheckDiagnostics.lastErrorDetail = detail
            AppCheckVerification(
                isValid = false,
                provider = AppCheckDiagnostics.activeProvider,
                detail = "Failed (${AppCheckDiagnostics.activeProvider}): $detail"
            )
        } else {
            AppCheckDiagnostics.lastErrorDetail = null
            AppCheckVerification(
                isValid = true,
                provider = AppCheckDiagnostics.activeProvider,
                detail = "Verified (${AppCheckDiagnostics.activeProvider})"
            )
        }
    } catch (e: Exception) {
        val detail = e.localizedMessage ?: "Unknown App Check error"
        AppCheckDiagnostics.lastErrorDetail = detail
        Log.e(TAG, "App Check token verification failed", e)
        AppCheckVerification(
            isValid = false,
            provider = AppCheckDiagnostics.activeProvider,
            detail = "Failed (${AppCheckDiagnostics.activeProvider}): $detail"
        )
    }
}

suspend fun verifyAppCheckTokenStatus(context: Context): String {
    return refreshAndVerifyAppCheck(context).detail
}
