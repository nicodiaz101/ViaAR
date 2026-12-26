package com.moovar.android.core.network.sofse

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenStorage @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun getPrefs(): SharedPreferences {
        cachedPrefs?.let { return it }
        return synchronized(this) {
            cachedPrefs ?: createEncryptedPrefsWithRecovery().also { cachedPrefs = it }
        }
    }

    private fun createEncryptedPrefsWithRecovery(): SharedPreferences {
        return try {
            createEncryptedPrefs()
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "EncryptedSharedPreferences corrupted, resetting: ${e.message}")
            resetAndRecreatePrefs()
        } catch (e: IOException) {
            Log.w(TAG, "EncryptedSharedPreferences I/O error, resetting: ${e.message}")
            resetAndRecreatePrefs()
        }
    }

    private fun resetAndRecreatePrefs(): SharedPreferences {
        context.deleteSharedPreferences(PREFS_NAME)
        return createEncryptedPrefs()
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveToken(token: String) {
        getPrefs().edit().putString(KEY_TOKEN, token).apply()
    }

    fun getToken(): String? {
        return getPrefs().getString(KEY_TOKEN, null)
    }

    fun clearToken() {
        getPrefs().edit().remove(KEY_TOKEN).apply()
    }

    companion object {
        private const val TAG = "TokenStorage"
        private const val PREFS_NAME = "sofse_auth_prefs"
        private const val KEY_TOKEN = "token"
    }
}
