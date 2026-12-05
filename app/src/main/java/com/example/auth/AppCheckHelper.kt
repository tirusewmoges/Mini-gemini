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
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

object AppCheckDiagnostics {
    @Volatile
    var activeProvider: String = "Initializing"
        internal set
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val persistenceKey = FirebaseApp.getInstance().persistenceKey

        if (BuildConfig.DEBUG) {
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val harnessPrefs = context.getSharedPreferences(
                HARNESS_PREFS_NAME,
                Context.MODE_PRIVATE
            )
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
                Log.d(TAG, "App Check debug secret configured from launch intent.")
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness)"
                return
            }

            val hasHarnessToken = harnessPrefs.getBoolean(KEY_HAS_HARNESS_TOKEN, false)
            val savedDebugSecret = debugPrefs.getString(DEBUG_SECRET_KEY, null)
            if (hasHarnessToken && !savedDebugSecret.isNullOrEmpty()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness Cached)"
                Log.d(TAG, "DebugAppCheckProviderFactory installed from harness cache.")
                return
            }

            // Sideloaded APK on a physical device: purge any self-generated unregistered
            // debug secret or cached token from earlier runs, then use reCAPTCHA Enterprise.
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
        AppCheckDiagnostics.activeProvider = "Error: ${e.localizedMessage ?: "Init failed"}"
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
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}

suspend fun verifyAppCheckTokenStatus(): String {
    return try {
        val result = FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
        if (result.token.isNotBlank()) {
            "Verified (${AppCheckDiagnostics.activeProvider})"
        } else {
            "Empty token (${AppCheckDiagnostics.activeProvider})"
        }
    } catch (e: Exception) {
        Log.e(TAG, "App Check token verification failed", e)
        "Failed (${AppCheckDiagnostics.activeProvider}): ${e.localizedMessage ?: "Unknown error"}"
    }
}
