package com.template.moduloone.core.data.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreSecretCipherTest {

    private val cipher = KeystoreSecretCipher()

    @Test
    fun encryptThenDecryptReturnsOriginalText() {
        val original = "mi secreto de prueba"

        val payload = cipher.encrypt(original)
        val decrypted = cipher.decrypt(payload)

        assertEquals(original, decrypted)
    }

    @Test
    fun encryptingTwiceProducesDifferentPayloads() {
        val original = "mismo texto"

        val first = cipher.encrypt(original)
        val second = cipher.encrypt(original)

        assertFalse(first.contentEquals(second))
    }
}
