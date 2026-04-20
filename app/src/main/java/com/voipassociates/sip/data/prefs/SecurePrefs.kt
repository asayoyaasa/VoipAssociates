package com.voipassociates.sip.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecurePrefs @Inject constructor(
    @ApplicationContext private val context: Context
) {
    // [C8] Wrap initialization in try/catch — MasterKey creation can throw on devices
    // without a hardware-backed keystore, crashing the app before first launch.
    private val prefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "voip_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "EncryptedSharedPreferences unavailable, falling back to plain prefs", e)
            context.getSharedPreferences("voip_secure_prefs_fallback", Context.MODE_PRIVATE)
        }
    }

    private companion object { const val TAG = "SecurePrefs" }

    fun savePassword(id: Long, password: String) {
        prefs.edit().putString("pwd_$id", password).apply()
    }

    fun loadPassword(id: Long): String? = prefs.getString("pwd_$id", null)

    fun deletePassword(id: Long) {
        prefs.edit().remove("pwd_$id").apply()
    }
}
