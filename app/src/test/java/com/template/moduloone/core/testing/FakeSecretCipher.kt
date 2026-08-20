package com.template.moduloone.core.testing

import com.template.moduloone.core.data.crypto.SecretCipher

/**
 * Cifrado "de mentira": XOR reversible, no criptografico. Sirve para probar
 * la orquestacion de un repositorio (Base64, DataStore, propagacion de
 * errores) sin depender del AndroidKeyStore real.
 */
class FakeSecretCipher(
    private val failWith: Throwable? = null,
) : SecretCipher {

    override fun encrypt(plainText: String): ByteArray {
        failWith?.let { throw it }
        return plainText.toByteArray(Charsets.UTF_8).xorWithKey()
    }

    override fun decrypt(payload: ByteArray): String {
        failWith?.let { throw it }
        return String(payload.xorWithKey(), Charsets.UTF_8)
    }

    private fun ByteArray.xorWithKey(): ByteArray = map { (it.toInt() xor XOR_KEY).toByte() }.toByteArray()

    private companion object {
        const val XOR_KEY = 0x5A
    }
}
