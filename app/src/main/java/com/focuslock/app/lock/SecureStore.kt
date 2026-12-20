package com.focuslock.app.lock

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Encrypted (Keystore-backed AES-256) preferences. */
object SecureStore {
    private const val FILE = "focus_lock_secure"

    fun open(ctx: Context): SharedPreferences {
        val app = ctx.applicationContext
        return try {
            create(app)
        } catch (e: Exception) {
            // Keystore invalidated / corrupted file. Failing closed is impossible here, so start clean.
            Log.e("SecureStore", "Resetting corrupted secure prefs", e)
            app.deleteSharedPreferences(FILE)
            create(app)
        }
    }

    private fun create(app: Context): SharedPreferences {
        val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(
            app, FILE, key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }
}
