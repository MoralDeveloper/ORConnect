package com.example.aichat.data.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts secrets with AES-256-GCM before they are written to preferences. The key comes from [secretKey]. The app
 * uses an Android Keystore key, which cannot be exported, so a copy of the preferences file alone does not reveal
 * the secret. A value restored to another device cannot be decrypted, because the Keystore key does not move with it.
 *
 * An encrypted value is Base64 of the random 12-byte IV followed by the ciphertext and its authentication tag.
 */
class SecretCipher(private val secretKey: () -> SecretKey) {

    fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(Transformation)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(cipher.iv + cipherText)
    }

    /**
     * Returns the text stored in [encoded]. Throws [GeneralSecurityException] when the value was altered or was
     * encrypted with a different key, and [IllegalArgumentException] when it is not Base64.
     */
    fun decrypt(encoded: String): String {
        val bytes = Base64.getDecoder().decode(encoded)
        if (bytes.size <= IvBytes) throw GeneralSecurityException("Encrypted value is too short")
        val cipher = Cipher.getInstance(Transformation)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TagBits, bytes.copyOfRange(0, IvBytes)))
        return String(cipher.doFinal(bytes, IvBytes, bytes.size - IvBytes), Charsets.UTF_8)
    }

    companion object {
        private const val Transformation = "AES/GCM/NoPadding"
        private const val AndroidKeyStore = "AndroidKeyStore"
        private const val KeystoreAlias = "aichat_settings_key"
        private const val IvBytes = 12
        private const val TagBits = 128

        /** A cipher whose AES key is kept in the Android Keystore. The key is created the first time it is needed. */
        fun androidKeystore(): SecretCipher = SecretCipher { androidKeystoreKey() }

        private fun androidKeystoreKey(): SecretKey {
            val keyStore = KeyStore.getInstance(AndroidKeyStore).apply { load(null) }
            (keyStore.getKey(KeystoreAlias, null) as? SecretKey)?.let { return it }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, AndroidKeyStore)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KeystoreAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            return generator.generateKey()
        }
    }
}
