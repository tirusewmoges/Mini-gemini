package com.example.auth

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val TAG = "AppCheckInit"

// App Check contract keys used by the Firebase SDK and automated test harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val APPCHECK_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_PREFS_NAME = "mini_gemini_appcheck_harness"
private const val KEY_HAS_HARNESS_TOKEN = "has_harness_token"
private const val KEY_CUSTOM_DEBUG_TOKEN = "custom_debug_token"
private const val DUMMY_ERROR_TOKEN_PREFIX = "eyJlcnJvciI6"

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
    var lastErrorDetail: String? = null
        internal set

    @Volatile
    var isDebugMode: Boolean = BuildConfig.DEBUG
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
            AppCheckDiagnostics.isDebugMode = true
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures the harness debug secret is stored
                // before DebugAppCheckProviderFactory reads SharedPreferences.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                harnessPrefs.edit()
                    .putBoolean(KEY_HAS_HARNESS_TOKEN, true)
                    .commit()
                val appCheck = FirebaseAppCheck.getInstance()
                appCheck.setTokenAutoRefreshEnabled(true)
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                AppCheckDiagnostics.activeProvider = "Debug Token (Harness)"
                AppCheckDiagnostics.lastErrorDetail = null
                Log.d(TAG, "App Check debug secret configured from launch intent.")
                return
            }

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
            Log.d(TAG, "DebugAppCheckProviderFactory installed cleanly (no reCAPTCHA).")
        } else {
            AppCheckDiagnostics.isDebugMode = false
            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.setTokenAutoRefreshEnabled(true)
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            AppCheckDiagnostics.activeProvider = "Google Play Integrity"
            AppCheckDiagnostics.lastErrorDetail = null
            Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
        }
    } catch (e: Exception) {
        AppCheckDiagnostics.activeProvider = "Error"
        AppCheckDiagnostics.lastErrorDetail = e.localizedMessage ?: "App Check init failed"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun getFirebaseProjectId(context: Context): String {
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        FirebaseApp.getInstance().options.projectId?.takeIf { it.isNotBlank() }
            ?: "gen-lang-client-0056859638"
    } catch (_: Exception) {
        "gen-lang-client-0056859638"
    }
}

fun getAppCheckConsoleUrl(context: Context): String {
    val projectId = getFirebaseProjectId(context)
    return "https://console.firebase.google.com/project/$projectId/appcheck/apps"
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
    saveCustomDebugToken(context, fresh)
    return fresh
}

fun saveCustomDebugToken(context: Context, token: String) {
    val clean = token.trim().ifEmpty { UUID.randomUUID().toString() }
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

    harnessPrefs.edit()
        .putString(KEY_CUSTOM_DEBUG_TOKEN, clean)
        .commit()
    debugPrefs.edit()
        .putString(DEBUG_SECRET_KEY, clean)
        .commit()

    val appCheck = FirebaseAppCheck.getInstance()
    appCheck.setTokenAutoRefreshEnabled(true)
    if (BuildConfig.DEBUG) {
        appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        AppCheckDiagnostics.activeProvider = "Debug Token (UUID)"
    } else {
        appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        AppCheckDiagnostics.activeProvider = "Google Play Integrity"
    }
    AppCheckDiagnostics.lastErrorDetail = null
}

suspend fun refreshAndVerifyAppCheck(
    @Suppress("UNUSED_PARAMETER") context: Context,
    forceRefresh: Boolean = false
): AppCheckVerification {
    val cachedAttempt = inspectTokenOnce(forceRefresh = false)
    if (cachedAttempt.isValid && !forceRefresh) {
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
                ?: "Debug UUID not yet registered in Firebase App Check Console."
            AppCheckDiagnostics.lastErrorDetail = rawDetail
            AppCheckVerification(
                isValid = false,
                provider = AppCheckDiagnostics.activeProvider,
                detail = if (BuildConfig.DEBUG) {
                    "App Check needs your Debug UUID registered once in Firebase Console ($rawDetail)"
                } else {
                    "Play Integrity check failed: $rawDetail"
                }
            )
        } else {
            AppCheckDiagnostics.lastErrorDetail = null
            AppCheckVerification(
                isValid = true,
                provider = AppCheckDiagnostics.activeProvider,
                detail = if (forceRefresh) {
                    "Verified (${AppCheckDiagnostics.activeProvider})"
                } else {
                    "Ready (${AppCheckDiagnostics.activeProvider})"
                },
                fromCache = !forceRefresh
            )
        }
    } catch (e: Exception) {
        val rawDetail = e.localizedMessage ?: "App Check token request failed"
        AppCheckDiagnostics.lastErrorDetail = rawDetail
        Log.e(TAG, "App Check token verification failed", e)
        AppCheckVerification(
            isValid = false,
            provider = AppCheckDiagnostics.activeProvider,
            detail = "Not verified yet (${AppCheckDiagnostics.activeProvider}): $rawDetail"
        )
    }
}
