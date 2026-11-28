package com.example.aichat.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException
import java.util.Base64

class SecretCipherTest {

    private val cipher = testSecretCipher()

    @Test
    fun aValueDecryptsToTheTextThatWasEncrypted() {
        val text = "sk-or-v1-abc 🔑 ñ"

        assertEquals(text, cipher.decrypt(cipher.encrypt(text)))
    }

    @Test
    fun encryptingTheSameTextTwiceGivesDifferentValues() {
        assertNotEquals(cipher.encrypt("sk-or-v1-abc"), cipher.encrypt("sk-or-v1-abc"))
    }

    @Test
    fun anAlteredValueIsRejected() {
        val bytes = Base64.getDecoder().decode(cipher.encrypt("sk-or-v1-abc"))
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        val altered = Base64.getEncoder().encodeToString(bytes)

        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(altered) }
    }

    @Test
    fun aValueEncryptedWithAnotherKeyIsRejected() {
        val encrypted = otherTestSecretCipher().encrypt("sk-or-v1-abc")

        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(encrypted) }
    }
}
