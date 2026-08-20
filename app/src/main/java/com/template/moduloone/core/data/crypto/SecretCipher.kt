package com.template.moduloone.core.data.crypto

/**
 * Cifra/descifra un texto usando una clave que nunca sale del Keystore.
 *
 * Separada de [KeystoreSecretCipher] para poder sustituirla por un fake en
 * tests JVM: el AndroidKeyStore real no esta disponible fuera de un
 * dispositivo/emulador.
 */
interface SecretCipher {
    fun encrypt(plainText: String): ByteArray
    fun decrypt(payload: ByteArray): String
}
