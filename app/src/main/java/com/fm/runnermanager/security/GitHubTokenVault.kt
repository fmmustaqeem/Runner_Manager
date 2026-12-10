package com.fm.runnermanager.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Per-account OAuth token vault backed by an Android Keystore AES-256-GCM key.
 * Only authenticated ciphertext and the random IV are stored in private preferences.
 * Plain tokens are returned only to the caller and must never be logged.
 */
class GitHubTokenVault(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("encrypted_github_sessions", Context.MODE_PRIVATE)

    @Synchronized
    fun put(accountSlot: Int, accessToken: String) {
        require(accountSlot > 0) { "Account slot must be positive" }
        require(accessToken.isNotBlank()) { "Access token must not be blank" }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(accountAad(accountSlot))
        val ciphertext = cipher.doFinal(accessToken.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + ciphertext
        val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
        check(preferences.edit().putString(slotKey(accountSlot), encoded).commit()) {
            "Unable to persist encrypted GitHub session"
        }
    }

    @Synchronized
    fun get(accountSlot: Int): String? {
        require(accountSlot > 0) { "Account slot must be positive" }
        val encoded = preferences.getString(slotKey(accountSlot), null) ?: return null
        return try {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            require(payload.size > IV_LENGTH + TAG_LENGTH_BYTES) { "Encrypted token payload is invalid" }
            val iv = payload.copyOfRange(0, IV_LENGTH)
            val ciphertext = payload.copyOfRange(IV_LENGTH, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            cipher.updateAAD(accountAad(accountSlot))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            // A damaged or restored-without-keystore entry is unusable; fail closed.
            preferences.edit().remove(slotKey(accountSlot)).commit()
            null
        }
    }

    @Synchronized
    fun remove(accountSlot: Int) {
        require(accountSlot > 0) { "Account slot must be positive" }
        preferences.edit().remove(slotKey(accountSlot)).commit()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun slotKey(accountSlot: Int) = "account_slot_$accountSlot"

    private fun accountAad(accountSlot: Int) = "fm-runner-account-slot:$accountSlot".toByteArray(Charsets.UTF_8)

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "fm_runner_github_oauth_aes_gcm_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_LENGTH_BITS = 128
        const val TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8
    }
}
