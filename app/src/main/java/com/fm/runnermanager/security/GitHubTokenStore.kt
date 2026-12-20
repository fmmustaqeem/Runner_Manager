package com.fm.runnermanager.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Per-account GitHub App tokens encrypted with an Android Keystore AES-GCM key. */
class GitHubTokenStore(context: Context) {
    data class Tokens(
        val accessToken: String,
        val refreshToken: String?,
        val expiresAtMillis: Long?
    )

    private val prefs = context.getSharedPreferences("github_encrypted_sessions", Context.MODE_PRIVATE)

    @Synchronized
    fun put(accountId: Int, tokens: Tokens) {
        require(accountId > 0)
        val json = JSONObject()
            .put("access_token", tokens.accessToken)
            .put("refresh_token", tokens.refreshToken ?: JSONObject.NULL)
            .put("expires_at", tokens.expiresAtMillis ?: JSONObject.NULL)
            .toString()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val packed = cipher.iv + cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString(keyName(accountId), Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) {
            "Could not persist encrypted GitHub session"
        }
    }

    @Synchronized
    fun get(accountId: Int): Tokens? {
        require(accountId > 0)
        val encoded = prefs.getString(keyName(accountId), null) ?: return null
        return runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            require(packed.size > 12)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
            val json = JSONObject(cipher.doFinal(packed.copyOfRange(12, packed.size)).toString(Charsets.UTF_8))
            Tokens(
                accessToken = json.getString("access_token"),
                refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" },
                expiresAtMillis = if (json.isNull("expires_at")) null else json.optLong("expires_at").takeIf { it > 0L }
            )
        }.getOrNull()
    }

    @Synchronized
    fun clear(accountId: Int) {
        require(accountId > 0)
        check(prefs.edit().remove(keyName(accountId)).commit()) { "Could not clear GitHub session" }
    }

    data class PendingDeviceAuth(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val expiresAtMillis: Long,
        val intervalSeconds: Long
    )

    /** Persist an in-progress device authorization only as Android Keystore AES-GCM ciphertext. */
    @Synchronized
    fun putPending(accountId: Int, pending: PendingDeviceAuth) {
        require(accountId > 0)
        require(pending.deviceCode.isNotBlank() && pending.userCode.isNotBlank())
        require(pending.expiresAtMillis > System.currentTimeMillis())
        val json = JSONObject()
            .put("device_code", pending.deviceCode)
            .put("user_code", pending.userCode)
            .put("verification_uri", pending.verificationUri)
            .put("expires_at", pending.expiresAtMillis)
            .put("interval_seconds", pending.intervalSeconds.coerceAtLeast(1L))
            .toString()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val packed = cipher.iv + cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString(pendingKeyName(accountId), Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) {
            "Could not persist encrypted pending GitHub authorization"
        }
    }

    @Synchronized
    fun getPending(accountId: Int): PendingDeviceAuth? {
        require(accountId > 0)
        val encoded = prefs.getString(pendingKeyName(accountId), null) ?: return null
        val pending = runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            require(packed.size > 12)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
            val json = JSONObject(cipher.doFinal(packed.copyOfRange(12, packed.size)).toString(Charsets.UTF_8))
            PendingDeviceAuth(
                deviceCode = json.getString("device_code"),
                userCode = json.getString("user_code"),
                verificationUri = json.getString("verification_uri"),
                expiresAtMillis = json.getLong("expires_at"),
                intervalSeconds = json.optLong("interval_seconds", 5L).coerceAtLeast(1L)
            )
        }.getOrNull()
        if (pending == null || pending.expiresAtMillis <= System.currentTimeMillis()) {
            clearPending(accountId)
            return null
        }
        return pending
    }

    @Synchronized
    fun clearPending(accountId: Int) {
        require(accountId > 0)
        check(prefs.edit().remove(pendingKeyName(accountId)).commit()) {
            "Could not clear pending GitHub authorization"
        }
    }

    private fun pendingKeyName(accountId: Int) = "pending_account_$accountId"

    private fun keyName(accountId: Int) = "account_$accountId"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val ALIAS = "fm-runner-github-session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
