package io.github.pzwt4cc.sonora_android.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import uniffi.sonora_ffi.setStorageEncryptionKey
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps a random 32-byte SQLite secret-storage key with an AndroidKeyStore AES-256-GCM key
 * and passes the unwrapped key to Rust (`setStorageEncryptionKey`) at process startup.
 */
internal object StorageKeyManager {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "sonora_sqlite_master_key_v1"
    private const val PREFS_NAME = "sonora_keystore_prefs"
    private const val PREF_WRAPPED_KEY = "wrapped_db_key_v1"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val RAW_KEY_LEN = 32

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            runCatching {
                val rawKey = loadOrCreateKey(context.applicationContext)
                if (setStorageEncryptionKey(rawKey)) {
                    initialized = true
                }
                rawKey.fill(0)
            }.onFailure { err ->
                AppLogger.log("StorageKeyManager", "Failed to initialize SQLite encryption key: ${err.message}")
            }
        }
    }

    private fun loadOrCreateKey(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = prefs.getString(PREF_WRAPPED_KEY, null)
        if (!encoded.isNullOrBlank()) {
            try {
                val blob = Base64.decode(encoded, Base64.NO_WRAP)
                if (blob.size > GCM_IV_LEN + 16) {
                    val ksKey = getOrCreateKeystoreKey()
                    val iv = blob.copyOfRange(0, GCM_IV_LEN)
                    val cipherText = blob.copyOfRange(GCM_IV_LEN, blob.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, ksKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    val raw = cipher.doFinal(cipherText)
                    if (raw.size == RAW_KEY_LEN) return raw
                }
            } catch (e: GeneralSecurityException) {
                AppLogger.log("StorageKeyManager", "Keystore entry invalidated; regenerating key: ${e.message}")
                resetKeystoreAlias()
                prefs.edit().remove(PREF_WRAPPED_KEY).apply()
            } catch (e: IllegalArgumentException) {
                AppLogger.log("StorageKeyManager", "Corrupt wrapped key blob; regenerating: ${e.message}")
                prefs.edit().remove(PREF_WRAPPED_KEY).apply()
            }
        }

        val raw = ByteArray(RAW_KEY_LEN)
        SecureRandom().nextBytes(raw)
        val ksKey = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, ksKey)
        val iv = cipher.iv
        val cipherText = cipher.doFinal(raw)
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
        prefs.edit()
            .putString(PREF_WRAPPED_KEY, Base64.encodeToString(combined, Base64.NO_WRAP))
            .apply()
        return raw
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun resetKeystoreAlias() {
        runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS)
            }
        }
    }
}
