# Almacenamiento Seguro con Android Keystore Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a self-contained example feature (`feature.securestorage`) that lets a user type a text secret, encrypt it with a key generated in the Android Keystore, persist the ciphertext, and later decrypt/reveal it — demonstrating direct use of the Keystore APIs (not a wrapper library).

**Architecture:** Standard project layering: `core.domain.repository.SecureStorageRepository` (contract) → `core.data.repository.EncryptedSecureStorageRepository` (impl, combines a `SecretCipher` with a dedicated Preferences DataStore) → `core.data.crypto.KeystoreSecretCipher` (raw `AndroidKeyStore` + `javax.crypto.Cipher` AES/GCM) → `feature.securestorage` (ViewModel + Compose screen + navigation), wired into `HomeScreen` and `ModuloOneNavHost`.

**Tech Stack:** Kotlin 2.3.21, Jetpack Compose, Hilt, Preferences DataStore (already a dependency — no new library), `android.security.keystore` / `javax.crypto` (Android SDK, no new dependency), JUnit4 + kotlinx-coroutines-test + Turbine-free hand-written fakes for unit tests, `androidx.test` JUnit4 runner for one instrumented test.

**Spec:** `docs/superpowers/specs/2026-08-19-secure-storage-keystore-design.md`

## Global Constraints

- Kotlin cannot go above 2.3.x (KSP ceiling) — no toolchain changes in this plan.
- No new Gradle dependencies: Preferences DataStore, Hilt, Compose, and the Android Keystore APIs are already available.
- `core.domain` may only reach into `core.common` for `Result` — never into `core.data`.
- Repositories that do real I/O or CPU-bound work inject `DispatcherProvider` and wrap the suspend body in `withContext(dispatcherProvider.io)` (see `NetworkProductRepository`); DataStore-only repositories that do no extra work may skip it, but crypto is CPU/hardware-bound so `EncryptedSecureStorageRepository` follows the `DispatcherProvider` pattern.
- No hardcoded UI strings — every user-visible string is a resource in `res/values/strings.xml`. Error conditions surfaced to the UI are typed enums, translated to `@StringRes` in a dedicated `*ErrorMessages.kt` file (see `ProductFormErrorMessages.kt`) — never raw strings stored in `UiState` or thrown from the ViewModel.
- Only the outermost screen `@Composable` calls `hiltViewModel()`; every other composable receives state and lambdas as parameters.
- `@Preview` functions are `private`, named `<Name>Preview`, and wrap content in `ModuloOneTheme { }`.
- `@Stable`/`@Immutable` annotations go on ViewModel `UiState` types only.
- Unit test fakes are hand-written classes under `core.testing` (or colocated with the test), never a mocking framework, matching `FakeDataStore` / `FakeSubmitProductRepository` / `FakeProductDraftRepository`.
- The Keystore key is generated with `setUserAuthenticationRequired(false)` — no biometric/PIN gate, no `androidx.biometric` dependency (explicit spec decision).
- `androidx.security:security-crypto` is explicitly rejected — cryptography must go through `javax.crypto.Cipher` + `java.security.KeyStore` directly.
- Run `gradlew.bat :app:detekt` before considering any task that touches `main` source finished.

---

### Task 1: Keystore-backed `SecretCipher`

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/data/crypto/SecretCipher.kt`
- Create: `app/src/main/java/com/template/moduloone/core/data/crypto/KeystoreSecretCipher.kt`
- Test: `app/src/androidTest/java/com/template/moduloone/core/data/crypto/KeystoreSecretCipherTest.kt`

**Interfaces:**
- Consumes: nothing (foundation task).
- Produces:
  - `interface SecretCipher { fun encrypt(plainText: String): ByteArray; fun decrypt(payload: ByteArray): String }` (package `com.template.moduloone.core.data.crypto`)
  - `class KeystoreSecretCipher @Inject constructor() : SecretCipher` (same package) — `payload` returned by `encrypt` is `IV (12 bytes) + ciphertext+tag`; `decrypt` expects that same layout.

This task needs a connected Android device or a running emulator for steps 3 and 5 (`AndroidKeyStore` does not exist on a plain JVM). If none is available when executing this task, still write both files exactly as specified and run the instrumented test as soon as a device/emulator is reachable before marking the task done.

- [ ] **Step 1: Create the `SecretCipher` interface**

```kotlin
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
```

- [ ] **Step 2: Write the failing instrumented test**

```kotlin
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
```

- [ ] **Step 3: Run the test to verify it fails**

Run: `gradlew.bat :app:connectedDebugAndroidTest --tests "com.template.moduloone.core.data.crypto.KeystoreSecretCipherTest"`
Expected: build/compile failure — `KeystoreSecretCipher` is unresolved.

- [ ] **Step 4: Implement `KeystoreSecretCipher`**

```kotlin
package com.template.moduloone.core.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/**
 * Cifra con una SecretKey AES-256 que vive dentro del AndroidKeyStore: la
 * clave nunca se serializa ni sale de el, solo se usan referencias
 * (KeyStore/Cipher) para operar con ella.
 */
class KeystoreSecretCipher @Inject constructor() : SecretCipher {

    override fun encrypt(plainText: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, secretKey())
        }
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return cipher.iv + ciphertext
    }

    override fun decrypt(payload: ByteArray): String {
        val iv = payload.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val ciphertext = payload.copyOfRange(GCM_IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        }
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_SIZE_BITS)
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "com.template.moduloone.securestorage.secret"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH_BYTES = 12
        const val GCM_TAG_LENGTH_BITS = 128
        const val AES_KEY_SIZE_BITS = 256
    }
}
```

- [ ] **Step 5: Run the test to verify it passes**

Run: `gradlew.bat :app:connectedDebugAndroidTest --tests "com.template.moduloone.core.data.crypto.KeystoreSecretCipherTest"`
Expected: PASS, 2 tests.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/data/crypto/SecretCipher.kt app/src/main/java/com/template/moduloone/core/data/crypto/KeystoreSecretCipher.kt app/src/androidTest/java/com/template/moduloone/core/data/crypto/KeystoreSecretCipherTest.kt
git commit -m "Add Keystore-backed SecretCipher for AES/GCM encrypt/decrypt"
```

---

### Task 2: `SecureStorageRepository` and its Preferences-DataStore-backed implementation

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/domain/repository/SecureStorageRepository.kt`
- Modify: `app/src/main/java/com/template/moduloone/core/data/di/DataStoreModule.kt`
- Create: `app/src/main/java/com/template/moduloone/core/data/repository/EncryptedSecureStorageRepository.kt`
- Create: `app/src/test/java/com/template/moduloone/core/testing/FakeSecretCipher.kt`
- Test: `app/src/test/java/com/template/moduloone/core/data/repository/EncryptedSecureStorageRepositoryTest.kt`

**Interfaces:**
- Consumes: `SecretCipher` (`com.template.moduloone.core.data.crypto.SecretCipher`, Task 1).
- Produces:
  - `interface SecureStorageRepository { val hasSecret: Flow<Boolean>; suspend fun saveSecret(plainText: String): Result<Unit>; suspend fun revealSecret(): Result<String>; suspend fun clearSecret() }` (package `com.template.moduloone.core.domain.repository`)
  - `annotation class SecureStorageDataStore` (Hilt `@Qualifier`, package `com.template.moduloone.core.data.di`, declared in `DataStoreModule.kt`)
  - `class EncryptedSecureStorageRepository @Inject constructor(@SecureStorageDataStore dataStore: DataStore<Preferences>, secretCipher: SecretCipher, dispatcherProvider: DispatcherProvider) : SecureStorageRepository`
  - `class FakeSecretCipher(private val failWith: Throwable? = null) : SecretCipher` (package `com.template.moduloone.core.testing`) — reversible XOR "cipher", not cryptographic, only for test orchestration.

- [ ] **Step 1: Create the domain interface**

```kotlin
package com.template.moduloone.core.domain.repository

import com.template.moduloone.core.common.result.Result
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de un almacen cifrado de un unico secreto de texto.
 *
 * Vive en `core.domain` y no sabe nada de Keystore, DataStore ni Base64: la
 * implementacion real esta en `core.data` y se enlaza por Hilt.
 */
interface SecureStorageRepository {

    val hasSecret: Flow<Boolean>

    suspend fun saveSecret(plainText: String): Result<Unit>

    suspend fun revealSecret(): Result<String>

    suspend fun clearSecret()
}
```

- [ ] **Step 2: Add the qualified Preferences DataStore to `DataStoreModule.kt`**

Modify `app/src/main/java/com/template/moduloone/core/data/di/DataStoreModule.kt`. Current end of file:

```kotlin
    /** DataStore propio para el borrador: nada que ver con las preferencias. */
    @Provides
    @Singleton
    fun providesProductDraftDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        serializer: ProductDraftSerializer,
    ): DataStore<ProductDraftProto> = DataStoreFactory.create(
        serializer = serializer,
        scope = scope,
    ) {
        context.dataStoreFile("product_draft.pb")
    }
}
```

Replace it with:

```kotlin
    /** DataStore propio para el borrador: nada que ver con las preferencias. */
    @Provides
    @Singleton
    fun providesProductDraftDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        serializer: ProductDraftSerializer,
    ): DataStore<ProductDraftProto> = DataStoreFactory.create(
        serializer = serializer,
        scope = scope,
    ) {
        context.dataStoreFile("product_draft.pb")
    }

    /**
     * Preferences DataStore dedicado al blob cifrado del ejemplo de
     * almacenamiento seguro. Calificado porque `DataStore<Preferences>` es un
     * tipo compartible: sin el qualifier, una segunda feature que necesite su
     * propio Preferences DataStore colisionaria con este binding.
     */
    @Provides
    @Singleton
    @SecureStorageDataStore
    fun providesSecureStorageDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) {
        context.preferencesDataStoreFile("secure_storage.preferences_pb")
    }
}

/** Qualifier del Preferences DataStore que respalda [SecureStorageRepository]. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class SecureStorageDataStore
```

And add these imports (the file's import block currently starts with `android.content.Context`; insert the three new ones alphabetically among the `androidx.datastore.*` imports, and add `javax.inject.Qualifier` after `javax.inject.Singleton`):

```kotlin
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
```

```kotlin
import javax.inject.Qualifier
```

- [ ] **Step 3: Create the test fake for `SecretCipher`**

```kotlin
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
```

- [ ] **Step 4: Write the failing repository test**

```kotlin
package com.template.moduloone.core.data.repository

import androidx.datastore.preferences.core.emptyPreferences
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.testing.FakeDataStore
import com.template.moduloone.core.testing.FakeSecretCipher
import com.template.moduloone.core.testing.TestDispatcherProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EncryptedSecureStorageRepositoryTest {

    private val dataStore = FakeDataStore(emptyPreferences())
    private val dispatcherProvider = TestDispatcherProvider(UnconfinedTestDispatcher())

    private fun repository(cipher: FakeSecretCipher = FakeSecretCipher()) =
        EncryptedSecureStorageRepository(dataStore, cipher, dispatcherProvider)

    @Test
    fun `sin secreto guardado hasSecret emite false`() = runTest {
        val target = repository()

        assertFalse(target.hasSecret.first())
    }

    @Test
    fun `saveSecret guarda el payload cifrado y hasSecret pasa a true`() = runTest {
        val target = repository()

        val result = target.saveSecret("hola mundo")

        assertTrue(result is Result.Success)
        assertTrue(target.hasSecret.first())
    }

    @Test
    fun `revealSecret descifra exactamente lo que se guardo`() = runTest {
        val target = repository()
        target.saveSecret("secreto de prueba")

        val result = target.revealSecret()

        assertTrue(result is Result.Success)
        assertEquals("secreto de prueba", (result as Result.Success).data)
    }

    @Test
    fun `revealSecret sin nada guardado devuelve Error`() = runTest {
        val target = repository()

        val result = target.revealSecret()

        assertTrue(result is Result.Error)
    }

    @Test
    fun `saveSecret propaga el error del cipher como Result Error`() = runTest {
        val target = repository(cipher = FakeSecretCipher(failWith = IllegalStateException("boom")))

        val result = target.saveSecret("x")

        assertTrue(result is Result.Error)
    }

    @Test
    fun `clearSecret borra el secreto y hasSecret vuelve a false`() = runTest {
        val target = repository()
        target.saveSecret("temporal")

        target.clearSecret()

        assertFalse(target.hasSecret.first())
    }
}
```

- [ ] **Step 5: Run the test to verify it fails**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.repository.EncryptedSecureStorageRepositoryTest"`
Expected: compile failure — `EncryptedSecureStorageRepository` is unresolved.

- [ ] **Step 6: Implement `EncryptedSecureStorageRepository`**

```kotlin
package com.template.moduloone.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.common.result.resultOf
import com.template.moduloone.core.data.crypto.SecretCipher
import com.template.moduloone.core.data.di.SecureStorageDataStore
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.io.encoding.Base64

/**
 * Implementacion de [SecureStorageRepository]: cifra con [SecretCipher] y
 * persiste el blob resultante (Base64) en un Preferences DataStore dedicado.
 */
class EncryptedSecureStorageRepository @Inject constructor(
    @SecureStorageDataStore private val secureStorage: DataStore<Preferences>,
    private val secretCipher: SecretCipher,
    private val dispatcherProvider: DispatcherProvider,
) : SecureStorageRepository {

    override val hasSecret: Flow<Boolean> = secureStorage.data.map { preferences ->
        preferences.contains(SECRET_KEY)
    }

    override suspend fun saveSecret(plainText: String): Result<Unit> =
        withContext(dispatcherProvider.io) {
            resultOf {
                val payload = secretCipher.encrypt(plainText)
                secureStorage.edit { preferences ->
                    preferences[SECRET_KEY] = Base64.encode(payload)
                }
                Unit
            }
        }

    override suspend fun revealSecret(): Result<String> =
        withContext(dispatcherProvider.io) {
            resultOf {
                val encoded = secureStorage.data.first()[SECRET_KEY]
                    ?: error("No hay ningun secreto guardado")
                secretCipher.decrypt(Base64.decode(encoded))
            }
        }

    override suspend fun clearSecret() {
        withContext(dispatcherProvider.io) {
            secureStorage.edit { preferences -> preferences.remove(SECRET_KEY) }
        }
    }

    private companion object {
        val SECRET_KEY = stringPreferencesKey("encrypted_secret")
    }
}
```

- [ ] **Step 7: Run the test to verify it passes**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.repository.EncryptedSecureStorageRepositoryTest"`
Expected: PASS, 6 tests.

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/domain/repository/SecureStorageRepository.kt app/src/main/java/com/template/moduloone/core/data/di/DataStoreModule.kt app/src/main/java/com/template/moduloone/core/data/repository/EncryptedSecureStorageRepository.kt app/src/test/java/com/template/moduloone/core/testing/FakeSecretCipher.kt app/src/test/java/com/template/moduloone/core/data/repository/EncryptedSecureStorageRepositoryTest.kt
git commit -m "Add SecureStorageRepository backed by Preferences DataStore + SecretCipher"
```

---

### Task 3: Wire the Hilt bindings

**Files:**
- Modify: `app/src/main/java/com/template/moduloone/core/data/di/DataModule.kt`

**Interfaces:**
- Consumes: `SecretCipher` / `KeystoreSecretCipher` (Task 1), `SecureStorageRepository` / `EncryptedSecureStorageRepository` (Task 2).
- Produces: a compiling Hilt graph where both interfaces resolve. No new types.

This task has no unit-testable code of its own; correctness is verified by the Hilt/KSP annotation processor at compile time, so the "test" is a successful build.

- [ ] **Step 1: Add the two bindings**

Modify `app/src/main/java/com/template/moduloone/core/data/di/DataModule.kt`. Current imports and class body:

```kotlin
import com.template.moduloone.core.data.repository.FakeProductRepository
import com.template.moduloone.core.data.repository.ProtoProductDraftRepository
import com.template.moduloone.core.data.repository.ProtoUserDataRepository
import com.template.moduloone.core.domain.repository.ProductDraftRepository
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.domain.repository.UserDataRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
```

Replace with:

```kotlin
import com.template.moduloone.core.data.crypto.KeystoreSecretCipher
import com.template.moduloone.core.data.crypto.SecretCipher
import com.template.moduloone.core.data.repository.EncryptedSecureStorageRepository
import com.template.moduloone.core.data.repository.FakeProductRepository
import com.template.moduloone.core.data.repository.ProtoProductDraftRepository
import com.template.moduloone.core.data.repository.ProtoUserDataRepository
import com.template.moduloone.core.domain.repository.ProductDraftRepository
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import com.template.moduloone.core.domain.repository.UserDataRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
```

Then, inside `abstract class DataModule`, after `bindsProductRepository`, add:

```kotlin

    @Binds
    @Singleton
    abstract fun bindsSecretCipher(impl: KeystoreSecretCipher): SecretCipher

    @Binds
    @Singleton
    abstract fun bindsSecureStorageRepository(
        impl: EncryptedSecureStorageRepository,
    ): SecureStorageRepository
```

- [ ] **Step 2: Run the build to verify the Hilt graph compiles**

Run: `gradlew.bat :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`. A failure here means one of the two `@Binds` functions has the wrong parameter/return type.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/data/di/DataModule.kt
git commit -m "Bind SecretCipher and SecureStorageRepository in the Hilt graph"
```

---

### Task 4: `SecureStorageViewModel`

**Files:**
- Create: `app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageUiState.kt`
- Create: `app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageErrorMessages.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageViewModel.kt`
- Create: `app/src/test/java/com/template/moduloone/core/testing/FakeSecureStorageRepository.kt`
- Test: `app/src/test/java/com/template/moduloone/feature/securestorage/SecureStorageViewModelTest.kt`

**Interfaces:**
- Consumes: `SecureStorageRepository` (`com.template.moduloone.core.domain.repository.SecureStorageRepository`, Task 2).
- Produces:
  - `data class SecureStorageUiState(val secretInput: String = "", val hasStoredSecret: Boolean = false, val revealedSecret: String? = null, val isBusy: Boolean = false, val errorReason: SecureStorageErrorReason? = null)` (package `com.template.moduloone.feature.securestorage`)
  - `enum class SecureStorageErrorReason { SAVE_FAILED, REVEAL_FAILED }` (same package)
  - `val SecureStorageErrorReason.messageRes: Int` (`@StringRes`, same package)
  - `class SecureStorageViewModel @Inject constructor(repository: SecureStorageRepository) : ViewModel()` with `val uiState: StateFlow<SecureStorageUiState>`, `fun onSecretInputChange(value: String)`, `fun onSaveClick()`, `fun onRevealClick()`, `fun onClearClick()`
  - `class FakeSecureStorageRepository(initialHasSecret: Boolean = false) : SecureStorageRepository` (package `com.template.moduloone.core.testing`) with mutable `var saveResult: Result<Unit>`, `var revealResult: Result<String>`, read-only `val savedPlainText: String?`, `val clearCallCount: Int`.

- [ ] **Step 1: Create the UI state and error reason types**

```kotlin
package com.template.moduloone.feature.securestorage

import androidx.compose.runtime.Immutable

@Immutable
data class SecureStorageUiState(
    val secretInput: String = "",
    val hasStoredSecret: Boolean = false,
    val revealedSecret: String? = null,
    val isBusy: Boolean = false,
    val errorReason: SecureStorageErrorReason? = null,
)

enum class SecureStorageErrorReason {
    SAVE_FAILED,
    REVEAL_FAILED,
}
```

- [ ] **Step 2: Add the error string resources**

Modify `app/src/main/res/values/strings.xml`. Insert a new section right before the closing `</resources>` tag (currently the last line is `<string name="product_form_submit_error_unexpected">...</string>` followed by `</resources>`):

```xml

    <!-- Almacenamiento seguro: errores -->
    <string name="secure_storage_error_save">No se pudo cifrar el secreto</string>
    <string name="secure_storage_error_reveal">No se pudo descifrar el secreto</string>
</resources>
```

- [ ] **Step 3: Create the error-reason-to-string-resource mapping**

```kotlin
package com.template.moduloone.feature.securestorage

import androidx.annotation.StringRes
import com.template.moduloone.R

/**
 * Traduce el motivo de error tipado a un recurso de texto, igual que
 * ProductFormErrorMessages.kt: el UiState no sabe de Android ni de idiomas.
 */
@get:StringRes
val SecureStorageErrorReason.messageRes: Int
    get() = when (this) {
        SecureStorageErrorReason.SAVE_FAILED -> R.string.secure_storage_error_save
        SecureStorageErrorReason.REVEAL_FAILED -> R.string.secure_storage_error_reveal
    }
```

- [ ] **Step 4: Create the test fake for `SecureStorageRepository`**

```kotlin
package com.template.moduloone.core.testing

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Repositorio de almacenamiento seguro programable: se le fijan de antemano
 * los resultados de guardar/revelar y registra lo recibido, sin tocar disco
 * ni el Keystore.
 */
class FakeSecureStorageRepository(
    initialHasSecret: Boolean = false,
) : SecureStorageRepository {

    private val hasSecretState = MutableStateFlow(initialHasSecret)
    override val hasSecret: Flow<Boolean> = hasSecretState.asStateFlow()

    var saveResult: Result<Unit> = Result.Success(Unit)
    var revealResult: Result<String> = Result.Success("valor-revelado")

    var savedPlainText: String? = null
        private set

    var clearCallCount: Int = 0
        private set

    override suspend fun saveSecret(plainText: String): Result<Unit> {
        savedPlainText = plainText
        if (saveResult is Result.Success) hasSecretState.value = true
        return saveResult
    }

    override suspend fun revealSecret(): Result<String> = revealResult

    override suspend fun clearSecret() {
        clearCallCount++
        hasSecretState.value = false
    }
}
```

- [ ] **Step 5: Write the failing ViewModel tests**

```kotlin
package com.template.moduloone.feature.securestorage

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.testing.FakeSecureStorageRepository
import com.template.moduloone.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SecureStorageViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private fun viewModel(
        repository: FakeSecureStorageRepository = FakeSecureStorageRepository(),
    ) = SecureStorageViewModel(repository)

    @Test
    fun `arranca sin busy ni error`() = runTest {
        val target = viewModel()
        advanceUntilIdle()

        assertFalse(target.uiState.value.isBusy)
        assertNull(target.uiState.value.errorReason)
    }

    @Test
    fun `refleja hasSecret del repositorio al arrancar`() = runTest {
        val repository = FakeSecureStorageRepository(initialHasSecret = true)
        val target = viewModel(repository)
        advanceUntilIdle()

        assertTrue(target.uiState.value.hasStoredSecret)
    }

    @Test
    fun `onSaveClick con texto en blanco no hace nada`() = runTest {
        val repository = FakeSecureStorageRepository()
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onSaveClick()
        advanceUntilIdle()

        assertNull(repository.savedPlainText)
        assertFalse(target.uiState.value.isBusy)
    }

    @Test
    fun `onSaveClick guarda el secreto y limpia el input`() = runTest {
        val repository = FakeSecureStorageRepository()
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onSecretInputChange("mi secreto")
        target.onSaveClick()
        advanceUntilIdle()

        assertEquals("mi secreto", repository.savedPlainText)
        assertEquals("", target.uiState.value.secretInput)
        assertTrue(target.uiState.value.hasStoredSecret)
        assertFalse(target.uiState.value.isBusy)
    }

    @Test
    fun `onSaveClick con error de repositorio marca SAVE_FAILED`() = runTest {
        val repository = FakeSecureStorageRepository().apply {
            saveResult = Result.Error(IllegalStateException("boom"))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onSecretInputChange("mi secreto")
        target.onSaveClick()
        advanceUntilIdle()

        assertEquals(SecureStorageErrorReason.SAVE_FAILED, target.uiState.value.errorReason)
        assertFalse(target.uiState.value.isBusy)
    }

    @Test
    fun `onRevealClick con exito guarda el valor revelado`() = runTest {
        val repository = FakeSecureStorageRepository().apply {
            revealResult = Result.Success("valor-secreto")
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onRevealClick()
        advanceUntilIdle()

        assertEquals("valor-secreto", target.uiState.value.revealedSecret)
    }

    @Test
    fun `onRevealClick con error marca REVEAL_FAILED`() = runTest {
        val repository = FakeSecureStorageRepository().apply {
            revealResult = Result.Error(IllegalStateException("boom"))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onRevealClick()
        advanceUntilIdle()

        assertEquals(SecureStorageErrorReason.REVEAL_FAILED, target.uiState.value.errorReason)
    }

    @Test
    fun `onClearClick borra el secreto y limpia el estado`() = runTest {
        val repository = FakeSecureStorageRepository(initialHasSecret = true)
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onClearClick()
        advanceUntilIdle()

        assertEquals(1, repository.clearCallCount)
        assertNull(target.uiState.value.revealedSecret)
        assertEquals("", target.uiState.value.secretInput)
        assertFalse(target.uiState.value.hasStoredSecret)
    }
}
```

- [ ] **Step 6: Run the tests to verify they fail**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.feature.securestorage.SecureStorageViewModelTest"`
Expected: compile failure — `SecureStorageViewModel` is unresolved.

- [ ] **Step 7: Implement `SecureStorageViewModel`**

```kotlin
package com.template.moduloone.feature.securestorage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SecureStorageViewModel @Inject constructor(
    private val repository: SecureStorageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SecureStorageUiState())
    val uiState: StateFlow<SecureStorageUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.hasSecret.collect { hasSecret ->
                _uiState.update {
                    it.copy(
                        hasStoredSecret = hasSecret,
                        revealedSecret = if (hasSecret) it.revealedSecret else null,
                    )
                }
            }
        }
    }

    fun onSecretInputChange(value: String) {
        _uiState.update { it.copy(secretInput = value, errorReason = null) }
    }

    fun onSaveClick() {
        val input = _uiState.value.secretInput
        if (input.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorReason = null) }
            when (val result = repository.saveSecret(input)) {
                is Result.Success -> _uiState.update {
                    it.copy(isBusy = false, secretInput = "", revealedSecret = null)
                }

                is Result.Error -> _uiState.update {
                    it.copy(isBusy = false, errorReason = SecureStorageErrorReason.SAVE_FAILED)
                }

                Result.Loading -> Unit
            }
        }
    }

    fun onRevealClick() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorReason = null) }
            when (val result = repository.revealSecret()) {
                is Result.Success -> _uiState.update {
                    it.copy(isBusy = false, revealedSecret = result.data)
                }

                is Result.Error -> _uiState.update {
                    it.copy(isBusy = false, errorReason = SecureStorageErrorReason.REVEAL_FAILED)
                }

                Result.Loading -> Unit
            }
        }
    }

    fun onClearClick() {
        viewModelScope.launch {
            repository.clearSecret()
            _uiState.update { it.copy(revealedSecret = null, secretInput = "") }
        }
    }
}
```

- [ ] **Step 8: Run the tests to verify they pass**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.feature.securestorage.SecureStorageViewModelTest"`
Expected: PASS, 8 tests.

- [ ] **Step 9: Commit**

```bash
git add app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageUiState.kt app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageErrorMessages.kt app/src/main/res/values/strings.xml app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageViewModel.kt app/src/test/java/com/template/moduloone/core/testing/FakeSecureStorageRepository.kt app/src/test/java/com/template/moduloone/feature/securestorage/SecureStorageViewModelTest.kt
git commit -m "Add SecureStorageViewModel with typed error reasons"
```

---

### Task 5: `SecureStorageScreen` (Compose UI)

**Files:**
- Create: `app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `SecureStorageUiState`, `SecureStorageErrorReason.messageRes`, `SecureStorageViewModel` (Task 4).
- Produces:
  - `@Composable internal fun SecureStorageScreen(modifier: Modifier = Modifier, viewModel: SecureStorageViewModel = hiltViewModel())`
  - `@Composable internal fun SecureStorageContent(uiState: SecureStorageUiState, onSecretInputChange: (String) -> Unit, onSaveClick: () -> Unit, onRevealClick: () -> Unit, onClearClick: () -> Unit, modifier: Modifier = Modifier)`

No automated UI test is in scope (see spec, "Testing"); the deliverable for this task is verified by a clean build and a clean `detekt` run (which enforces the Compose preview/visibility rules from `CLAUDE.md`).

- [ ] **Step 1: Add the remaining string resources**

Modify `app/src/main/res/values/strings.xml`. Insert a new section right before the `<!-- Almacenamiento seguro: errores -->` block added in Task 4 (so the file reads title/labels first, then errors):

```xml

    <!-- Almacenamiento seguro -->
    <string name="secure_storage_title">Almacenamiento seguro</string>
    <string name="secure_storage_input_label">Secreto</string>
    <string name="secure_storage_save">Guardar</string>
    <string name="secure_storage_reveal">Revelar</string>
    <string name="secure_storage_clear">Borrar</string>
    <string name="secure_storage_revealed_label">Valor descifrado: %1$s</string>
    <!-- Almacenamiento seguro: errores -->
```

- [ ] **Step 2: Implement `SecureStorageScreen.kt`**

```kotlin
package com.template.moduloone.feature.securestorage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

@Composable
internal fun SecureStorageScreen(
    modifier: Modifier = Modifier,
    viewModel: SecureStorageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SecureStorageContent(
        uiState = uiState,
        onSecretInputChange = viewModel::onSecretInputChange,
        onSaveClick = viewModel::onSaveClick,
        onRevealClick = viewModel::onRevealClick,
        onClearClick = viewModel::onClearClick,
        modifier = modifier,
    )
}

@Composable
internal fun SecureStorageContent(
    uiState: SecureStorageUiState,
    onSecretInputChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onRevealClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.secure_storage_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        OutlinedTextField(
            value = uiState.secretInput,
            onValueChange = onSecretInputChange,
            label = { Text(stringResource(R.string.secure_storage_input_label)) },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onSaveClick,
            enabled = !uiState.isBusy && uiState.secretInput.isNotBlank(),
        ) {
            Text(stringResource(R.string.secure_storage_save))
        }
        Button(
            onClick = onRevealClick,
            enabled = !uiState.isBusy && uiState.hasStoredSecret,
        ) {
            Text(stringResource(R.string.secure_storage_reveal))
        }
        Button(
            onClick = onClearClick,
            enabled = !uiState.isBusy && uiState.hasStoredSecret,
        ) {
            Text(stringResource(R.string.secure_storage_clear))
        }
        uiState.revealedSecret?.let { revealed ->
            Text(text = stringResource(R.string.secure_storage_revealed_label, revealed))
        }
        uiState.errorReason?.let { reason ->
            Text(
                text = stringResource(reason.messageRes),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SecureStorageContentPreview() {
    ModuloOneTheme {
        SecureStorageContent(
            uiState = SecureStorageUiState(hasStoredSecret = true, revealedSecret = "demo"),
            onSecretInputChange = {},
            onSaveClick = {},
            onRevealClick = {},
            onClearClick = {},
        )
    }
}
```

- [ ] **Step 3: Run detekt**

Run: `gradlew.bat :app:detekt`
Expected: `BUILD SUCCESSFUL`, no new findings for `SecureStorageScreen.kt`.

- [ ] **Step 4: Run the build**

Run: `gradlew.bat :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageScreen.kt app/src/main/res/values/strings.xml
git commit -m "Add SecureStorageScreen Compose UI"
```

---

### Task 6: Navigation wiring (route, Home entry point, NavHost)

**Files:**
- Create: `app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageNavigation.kt`
- Modify: `app/src/main/java/com/template/moduloone/feature/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/template/moduloone/feature/home/HomeNavigation.kt`
- Modify: `app/src/main/java/com/template/moduloone/navigation/ModuloOneNavHost.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `SecureStorageScreen` (`com.template.moduloone.feature.securestorage.SecureStorageScreen`, Task 5).
- Produces:
  - `@Serializable data object SecureStorageRoute` (package `com.template.moduloone.feature.securestorage`)
  - `fun NavGraphBuilder.secureStorageScreen()`
  - `fun NavController.navigateToSecureStorage()`
  - Modified `HomeScreen(onCreateProduct: () -> Unit, onOpenSecureStorage: () -> Unit, modifier: Modifier = Modifier)`
  - Modified `fun NavGraphBuilder.homeScreen(onCreateProduct: () -> Unit, onOpenSecureStorage: () -> Unit)`

This task's deliverable is UI-visible end to end, so besides the build it should be verified by actually running the app once a device/emulator is available.

- [ ] **Step 1: Create `SecureStorageNavigation.kt`**

```kotlin
package com.template.moduloone.feature.securestorage

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SecureStorageRoute

fun NavGraphBuilder.secureStorageScreen() {
    composable<SecureStorageRoute> {
        SecureStorageScreen()
    }
}

fun NavController.navigateToSecureStorage() = navigate(SecureStorageRoute)
```

- [ ] **Step 2: Add the Home button string**

Modify `app/src/main/res/values/strings.xml`. Current `<!-- Home -->` section:

```xml
    <!-- Home -->
    <string name="home_title">ModuloOne</string>
    <string name="home_create_product">Nuevo producto</string>
```

Replace with:

```xml
    <!-- Home -->
    <string name="home_title">ModuloOne</string>
    <string name="home_create_product">Nuevo producto</string>
    <string name="home_open_secure_storage">Almacenamiento seguro</string>
```

- [ ] **Step 3: Modify `HomeScreen.kt`**

Current file:

```kotlin
package com.template.moduloone.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

/**
 * Pantalla de entrada. Existe sobre todo para dar un sitio al que salir desde el
 * formulario: sin ella no habria forma de comprobar que el borrador se recupera
 * al volver a entrar.
 */
@Composable
internal fun HomeScreen(
    onCreateProduct: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Button(onClick = onCreateProduct) {
            Text(text = stringResource(R.string.home_create_product))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    ModuloOneTheme {
        HomeScreen(onCreateProduct = {})
    }
}
```

Replace with:

```kotlin
package com.template.moduloone.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

/**
 * Pantalla de entrada. Existe sobre todo para dar un sitio al que salir desde el
 * formulario: sin ella no habria forma de comprobar que el borrador se recupera
 * al volver a entrar.
 */
@Composable
internal fun HomeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Button(onClick = onCreateProduct) {
            Text(text = stringResource(R.string.home_create_product))
        }
        Button(onClick = onOpenSecureStorage) {
            Text(text = stringResource(R.string.home_open_secure_storage))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    ModuloOneTheme {
        HomeScreen(onCreateProduct = {}, onOpenSecureStorage = {})
    }
}
```

- [ ] **Step 4: Modify `HomeNavigation.kt`**

Current file:

```kotlin
package com.template.moduloone.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(onCreateProduct: () -> Unit) {
    composable<HomeRoute> {
        HomeScreen(onCreateProduct = onCreateProduct)
    }
}
```

Replace with:

```kotlin
package com.template.moduloone.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(onCreateProduct = onCreateProduct, onOpenSecureStorage = onOpenSecureStorage)
    }
}
```

- [ ] **Step 5: Modify `ModuloOneNavHost.kt`**

Current file:

```kotlin
package com.template.moduloone.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.template.moduloone.feature.home.HomeRoute
import com.template.moduloone.feature.home.homeScreen
import com.template.moduloone.feature.productform.navigateToProductForm
import com.template.moduloone.feature.productform.productFormGraph

/**
 * Unico NavHost de la app. Cada feature aporta su extension de NavGraphBuilder
 * y se registra aqui.
 */
@Composable
fun ModuloOneNavHost(
    navController: NavHostController,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        homeScreen(
            onCreateProduct = navController::navigateToProductForm,
        )
        productFormGraph(
            navController = navController,
            // Salir del formulario descarta el grafo entero (y con el su
            // ViewModel), pero NO el borrador: eso es justo lo que permite
            // recuperarlo al volver a entrar.
            onFormFinished = {
                navController.popBackStack(route = HomeRoute, inclusive = false)
            },
            onShowMessage = onShowMessage,
        )
    }
}
```

Replace with:

```kotlin
package com.template.moduloone.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.template.moduloone.feature.home.HomeRoute
import com.template.moduloone.feature.home.homeScreen
import com.template.moduloone.feature.productform.navigateToProductForm
import com.template.moduloone.feature.productform.productFormGraph
import com.template.moduloone.feature.securestorage.navigateToSecureStorage
import com.template.moduloone.feature.securestorage.secureStorageScreen

/**
 * Unico NavHost de la app. Cada feature aporta su extension de NavGraphBuilder
 * y se registra aqui.
 */
@Composable
fun ModuloOneNavHost(
    navController: NavHostController,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        homeScreen(
            onCreateProduct = navController::navigateToProductForm,
            onOpenSecureStorage = navController::navigateToSecureStorage,
        )
        productFormGraph(
            navController = navController,
            // Salir del formulario descarta el grafo entero (y con el su
            // ViewModel), pero NO el borrador: eso es justo lo que permite
            // recuperarlo al volver a entrar.
            onFormFinished = {
                navController.popBackStack(route = HomeRoute, inclusive = false)
            },
            onShowMessage = onShowMessage,
        )
        secureStorageScreen()
    }
}
```

- [ ] **Step 6: Run the build**

Run: `gradlew.bat :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Manually verify the golden path (if a device/emulator is available)**

Run: `gradlew.bat :app:installDebug`, then launch the app and:
1. Tap "Almacenamiento seguro" on the home screen — the new screen opens, "Revelar" and "Borrar" are disabled.
2. Type a secret, tap "Guardar" — the input clears, "Revelar" and "Borrar" become enabled.
3. Tap "Revelar" — the same text appears under "Valor descifrado: ...".
4. Tap "Borrar" — "Revelar" and "Borrar" become disabled again.
5. Force-stop and relaunch the app, navigate back to "Almacenamiento seguro" — confirm the previously-saved secret is still readable via "Revelar" (persistence across process death), unless step 4 already cleared it in this run.

If no device/emulator is reachable when this task is executed, skip this step but leave it unchecked and flag it in the task's completion report — don't mark it done from build success alone.

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/template/moduloone/feature/securestorage/SecureStorageNavigation.kt app/src/main/java/com/template/moduloone/feature/home/HomeScreen.kt app/src/main/java/com/template/moduloone/feature/home/HomeNavigation.kt app/src/main/java/com/template/moduloone/navigation/ModuloOneNavHost.kt app/src/main/res/values/strings.xml
git commit -m "Wire secure storage screen into Home and the NavHost"
```

---

### Task 7: Full verification pass

**Files:** none (verification only).

**Interfaces:**
- Consumes: everything from Tasks 1-6.
- Produces: a verified, green build — the completion gate for this plan.

- [ ] **Step 1: Run the full unit test suite**

Run: `gradlew.bat :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL`, all tests pass (including the pre-existing suite plus the new `EncryptedSecureStorageRepositoryTest` and `SecureStorageViewModelTest`).

- [ ] **Step 2: Run detekt**

Run: `gradlew.bat :app:detekt`
Expected: `BUILD SUCCESSFUL`, no findings.

- [ ] **Step 3: Run the debug build**

Run: `gradlew.bat :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Run the instrumented test, if a device/emulator is connected**

Run: `gradlew.bat :app:connectedDebugAndroidTest --tests "com.template.moduloone.core.data.crypto.KeystoreSecretCipherTest"`
Expected: `BUILD SUCCESSFUL`, 2 tests pass. If no device/emulator is available, note explicitly in the completion report that this step was not run rather than reporting it as passing.

- [ ] **Step 5: Report**

Summarize which of Steps 1-4 passed, and call out explicitly if Step 4 (or Task 6's Step 7 manual check) could not run for lack of a device/emulator, so a human can run them before considering the feature fully verified.
