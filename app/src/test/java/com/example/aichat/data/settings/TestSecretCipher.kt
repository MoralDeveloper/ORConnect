package com.example.aichat.data.settings

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * A cipher with a random AES key held in memory. The Android Keystore is not available on the JVM, so tests use this
 * in place of [SecretCipher.androidKeystore]. Every call returns the same key, so values round-trip between
 * repositories in one test.
 */
fun testSecretCipher(): SecretCipher = SecretCipher { SharedTestKey }

/** A second key, for checking that a value encrypted with one key cannot be read with another. */
fun otherTestSecretCipher(): SecretCipher = SecretCipher { OtherTestKey }

private val SharedTestKey: SecretKey by lazy { newAesKey() }
private val OtherTestKey: SecretKey by lazy { newAesKey() }

private fun newAesKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
