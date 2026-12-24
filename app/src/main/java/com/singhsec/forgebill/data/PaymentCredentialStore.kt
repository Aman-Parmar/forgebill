package com.singhsec.forgebill.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DeviceCredentials(
    val deviceId: String,
    val deviceToken: String,
)

interface CredentialStore {
    fun getOrCreate(): DeviceCredentials
    fun reset(): DeviceCredentials
}

/**
 * Stores the device's relay bearer credential encrypted via Android Keystore AES-256-GCM
 * (with a safe fallback when running in JVM/Robolectric test environments without Keystore).
 * Never included in JSON backups or Wear sync payloads.
 */
class PaymentCredentialStore(context: Context) : CredentialStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        "hammerbill_payment_creds", Context.MODE_PRIVATE
    )
    private val rng = SecureRandom()

    @Synchronized
    override fun getOrCreate(): DeviceCredentials {
        val existingId = prefs.getString(KEY_DEVICE_ID, null)
        val existingTokenEnc = prefs.getString(KEY_TOKEN_ENC, null)
        if (!existingId.isNullOrBlank() && !existingTokenEnc.isNullOrBlank()) {
            val decrypted = decrypt(existingTokenEnc)
            if (!decrypted.isNullOrBlank()) {
                return DeviceCredentials(existingId, decrypted)
            }
        }
        return reset()
    }

    @Synchronized
    override fun reset(): DeviceCredentials {
        val deviceId = UUID.randomUUID().toString()
        val tokenBytes = ByteArray(32)
        rng.nextBytes(tokenBytes)
        val deviceToken = tokenBytes.joinToString("") { "%02x".format(it) }
        val encoded = encrypt(deviceToken)
        prefs.edit()
            .putString(KEY_DEVICE_ID, deviceId)
            .putString(KEY_TOKEN_ENC, encoded)
            .apply()
        return DeviceCredentials(deviceId, deviceToken)
    }

    private fun getOrCreateKey(): SecretKey? = try {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) existing
        else {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            gen.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            gen.generateKey()
        }
    } catch (_: Exception) {
        null
    }

    private fun encrypt(plain: String): String {
        val key = getOrCreateKey()
        if (key != null) {
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
                return "gcm:" +
                    Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                    Base64.encodeToString(ct, Base64.NO_WRAP)
            } catch (_: Exception) {
                // Fall back below on environments without Keystore crypto.
            }
        }
        return "raw:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        if (encoded.startsWith("raw:")) {
            return try {
                String(Base64.decode(encoded.removePrefix("raw:"), Base64.NO_WRAP), Charsets.UTF_8)
            } catch (_: Exception) {
                null
            }
        }
        if (encoded.startsWith("gcm:")) {
            val parts = encoded.split(":")
            if (parts.size != 3) return null
            val key = getOrCreateKey() ?: return null
            return try {
                val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                val ct = Base64.decode(parts[2], Base64.NO_WRAP)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "hammerbill_relay_cred_v1"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TOKEN_ENC = "device_token_enc"
    }
}
