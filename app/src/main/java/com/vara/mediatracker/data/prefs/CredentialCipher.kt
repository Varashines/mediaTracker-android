package com.vara.mediatracker.data.prefs

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface CredentialCipher {
    fun encrypt(plaintext: String): String

    /** Returns null for malformed, tampered, or undecryptable ciphertext. */
    fun decrypt(ciphertext: String): String?
}

/**
 * Stores only ciphertext in SharedPreferences; the AES key never leaves Android Keystore.
 *
 * Each value gets a fresh 96-bit IV. The envelope is `version || IV || ciphertext + GCM tag`,
 * Base64-encoded without wrapping so it is safe as a single preferences string.
 */
internal class AndroidCredentialCipher : CredentialCipher {
    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The key requires randomized encryption, so Keystore generates a fresh IV for every value.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        require(iv.size == IV_SIZE_BYTES) { "Unexpected GCM IV size" }
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val envelope = byteArrayOf(FORMAT_VERSION.toByte()) + iv + encrypted
        return Base64.encodeToString(envelope, Base64.NO_WRAP)
    }

    override fun decrypt(ciphertext: String): String? = try {
        val envelope = Base64.decode(ciphertext, Base64.NO_WRAP)
        if (envelope.size < MIN_ENVELOPE_BYTES || envelope[0] != FORMAT_VERSION.toByte()) {
            null
        } else {
            val iv = envelope.copyOfRange(VERSION_SIZE_BYTES, VERSION_SIZE_BYTES + IV_SIZE_BYTES)
            val encrypted = envelope.copyOfRange(VERSION_SIZE_BYTES + IV_SIZE_BYTES, envelope.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
        }.generateKey()
    }

    internal companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "media_tracker_credentials_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val GCM_TAG_SIZE_BITS = 128
        const val IV_SIZE_BYTES = 12
        const val VERSION_SIZE_BYTES = 1
        const val FORMAT_VERSION = 1
        const val MIN_ENVELOPE_BYTES = VERSION_SIZE_BYTES + IV_SIZE_BYTES + GCM_TAG_SIZE_BITS / 8
    }
}
