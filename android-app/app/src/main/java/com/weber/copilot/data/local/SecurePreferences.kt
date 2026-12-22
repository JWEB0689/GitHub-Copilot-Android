package com.weber.copilot.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecurePreferences(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
        fun build(): SharedPreferences {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            return EncryptedSharedPreferences.create(
                appContext,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }

        return runCatching { build() }.getOrElse {
            // Recover cleanly if Android Keystore key was invalidated after backup/restore
            appContext.deleteSharedPreferences(PREFS_NAME)
            runCatching { build() }.getOrElse {
                appContext.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    var bridgeUrl: String
        get() = prefs.getString(KEY_BRIDGE_URL, DEFAULT_BRIDGE_URL) ?: DEFAULT_BRIDGE_URL
        set(value) = prefs.edit().putString(KEY_BRIDGE_URL, value.trim().trimEnd('/')).apply()

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var defaultModel: String
        get() = prefs.getString(KEY_DEFAULT_MODEL, "gpt-4.1") ?: "gpt-4.1"
        set(value) = prefs.edit().putString(KEY_DEFAULT_MODEL, value.trim()).apply()

    var repoContext: String
        get() = prefs.getString(KEY_REPO_CONTEXT, "") ?: ""
        set(value) = prefs.edit().putString(KEY_REPO_CONTEXT, value.trim()).apply()

    companion object {
        const val DEFAULT_BRIDGE_URL = "http://10.0.2.2:8787"
        private const val PREFS_NAME = "copilot_secure_prefs"
        private const val KEY_BRIDGE_URL = "bridge_url"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_DEFAULT_MODEL = "default_model"
        private const val KEY_REPO_CONTEXT = "repo_context"
    }
}
