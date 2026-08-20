# Almacenamiento Seguro con Android Keystore — Diseño

Fecha: 2026-08-19
Estado: aprobado, pendiente de plan de implementación

## Objetivo

Añadir una feature de ejemplo (`feature.securestorage`) que demuestre el uso
directo del Android Keystore para cifrar/descifrar un secreto de texto,
siguiendo las convenciones de capas del proyecto (`core.domain` →
`core.data` → `feature.*`) descritas en `CLAUDE.md`.

No es un caso de uso de producto real: es un ejemplo didáctico completo
(UI + ViewModel + repositorio + criptografía) que sirve como referencia para
futuras features que necesiten guardar datos sensibles en el dispositivo.

## Decisiones ya tomadas

- **Alcance**: feature completa con UI (pantalla + ViewModel + navegación),
  no solo una capa de datos aislada.
- **Cifrado**: Android Keystore + `javax.crypto.Cipher` manual (AES/GCM), no
  `androidx.security:security-crypto` — porque el objetivo explícito es
  mostrar la API de Keystore, no ocultarla detrás de una librería.
- **Autenticación de usuario**: la clave NO exige biometría/PIN
  (`setUserAuthenticationRequired(false)`). Mantiene el ejemplo simple y sin
  añadir `androidx.biometric` ni manejo de `CryptoObject`/cancelación.

## Arquitectura y flujo de datos

```
SecureStorageScreen (Compose)
        │  eventos (guardar / revelar / borrar)
        ▼
SecureStorageViewModel (@HiltViewModel)
        │  suspend fun saveSecret/revealSecret/clearSecret
        ▼
SecureStorageRepository (interfaz, core.domain)
        │
        ▼
EncryptedSecureStorageRepository (core.data)
        │                              │
        ▼                              ▼
SecretCipher (core.data.crypto)   DataStore<Preferences> (secure_storage.preferences_pb)
        │
        ▼
KeystoreSecretCipher → AndroidKeyStore + Cipher AES/GCM
```

### `core.domain.repository.SecureStorageRepository`

```kotlin
interface SecureStorageRepository {
    val hasSecret: Flow<Boolean>
    suspend fun saveSecret(plainText: String): Result<Unit>
    suspend fun revealSecret(): Result<String>
    suspend fun clearSecret()
}
```

`Result<T>` (de `core.common.result`) se usa en `saveSecret`/`revealSecret`
porque cifrar/descifrar puede fallar de forma legítima (clave invalidada,
payload corrupto). Mismo patrón que `ProductRepository.createProduct`.
`clearSecret()` no usa `Result`: solo borra una entrada de DataStore, igual
que los setters de `UserDataRepository`.

### `core.data.crypto.SecretCipher`

```kotlin
interface SecretCipher {
    fun encrypt(plainText: String): ByteArray
    fun decrypt(payload: ByteArray): String
}
```

Interfaz separada de la implementación para poder testear
`EncryptedSecureStorageRepository` en JVM con un fake, ya que el Keystore
real no está disponible en tests unitarios (ni siquiera con Robolectric de
forma fiable).

### `core.data.crypto.KeystoreSecretCipher`

Implementación real:

- `KeyStore.getInstance("AndroidKeyStore")`.
- Si el alias no existe, genera una `SecretKey` AES-256 con
  `KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)`:
  `setBlockModes(KeyProperties.BLOCK_MODE_GCM)`,
  `setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)`,
  `setKeySize(256)`, `setUserAuthenticationRequired(false)`.
- `encrypt`: `Cipher.getInstance("AES/GCM/NoPadding")` en modo
  `ENCRYPT_MODE` con la clave del Keystore; el IV generado por el propio
  `Cipher` (12 bytes, estándar GCM) se antepone al ciphertext+tag resultante
  y se devuelve como un único `ByteArray`.
- `decrypt`: separa los primeros 12 bytes como IV, inicializa el `Cipher` en
  `DECRYPT_MODE` con un `GCMParameterSpec` reconstruido, y descifra el
  resto.
- La clave privada nunca sale del Keystore ni se serializa: solo se maneja
  una referencia (`KeyStore.Entry` / alias) para inicializar el `Cipher`.

### `core.data.repository.EncryptedSecureStorageRepository`

- Inyecta `SecretCipher`, el `DataStore<Preferences>` calificado (ver
  abajo) y `DispatcherProvider`.
- `hasSecret`: `Flow<Boolean>` derivado de `preferences.data.map { it.contains(SECRET_KEY) }`.
- `saveSecret(plainText)`: `resultOf { }` que cifra con `secretCipher.encrypt`,
  codifica el `ByteArray` resultante en Base64 y lo guarda en la única
  `stringPreferencesKey` del DataStore. Envuelto en
  `withContext(dispatcherProvider.io)`.
- `revealSecret()`: `resultOf { }` que lee la entrada actual (`first()`),
  falla si no existe, decodifica Base64 y llama a `secretCipher.decrypt`.
- `clearSecret()`: `preferences.edit { it.remove(SECRET_KEY) }`, sin `Result`.

### Persistencia (`core.data.di.DataStoreModule`)

- Nuevo `DataStore<Preferences>` dedicado, archivo
  `secure_storage.preferences_pb`, provisto vía
  `PreferenceDataStoreFactory.create`.
- Se define un `@Qualifier` propio, `@SecureStorageDataStore`, para
  distinguirlo si en el futuro otra feature necesita su propio Preferences
  DataStore (patrón ya usado en el proyecto con `@ApplicationScope`).

### DI (`core.data.di.DataModule`)

Dos `@Binds` nuevos:

```kotlin
@Binds @Singleton
abstract fun bindsSecretCipher(impl: KeystoreSecretCipher): SecretCipher

@Binds @Singleton
abstract fun bindsSecureStorageRepository(
    impl: EncryptedSecureStorageRepository,
): SecureStorageRepository
```

## UI

### `feature.securestorage.SecureStorageUiState`

```kotlin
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

`errorReason` es un enum, no un `String`: sigue la convencion ya usada en
`ProductFormUiState`/`ProductFormErrorMessages.kt` (ver `SubmissionErrorReason`),
donde el UiState no conoce Android ni idiomas y la traduccion a `@StringRes`
vive en un fichero `SecureStorageErrorMessages.kt` aparte, en la capa Compose.

### `feature.securestorage.SecureStorageViewModel`

- `@HiltViewModel`, inyecta `SecureStorageRepository`.
- `uiState: StateFlow<SecureStorageUiState>`.
- `init`: colecciona `repository.hasSecret` y actualiza `hasStoredSecret`
  (si pasa a `false`, también limpia `revealedSecret`).
- `onSecretInputChange(value)`: actualiza `secretInput`, limpia
  `errorMessage`.
- `onSaveClick()`: ignora si `secretInput` está en blanco; pone `isBusy`,
  llama a `saveSecret`; en éxito limpia `secretInput`/`revealedSecret`; en
  error setea `errorReason = SAVE_FAILED`.
- `onRevealClick()`: pone `isBusy`, llama a `revealSecret`; en éxito guarda
  `revealedSecret`; en error setea `errorReason = REVEAL_FAILED`.
- `onClearClick()`: llama a `clearSecret`, limpia `revealedSecret` y
  `secretInput`.

### `feature.securestorage.SecureStorageScreen`

- Campo de texto para el secreto, oculto con `PasswordVisualTransformation`
  (patrón "campo de contraseña").
- Botón **Guardar** (deshabilitado si `secretInput` en blanco o `isBusy`).
- Botón **Revelar** (habilitado solo si `hasStoredSecret`, deshabilitado si
  `isBusy`); muestra `revealedSecret` en texto plano cuando no es null.
- Botón **Borrar** (habilitado solo si `hasStoredSecret`).
- Texto de error visible cuando `errorReason != null`, resuelto vía
  `errorReason.messageRes`.
- `@Preview` privada (`SecureStorageScreenPreview`), envuelta en
  `ModuloOneTheme { }`.

### `feature.securestorage.SecureStorageNavigation`

```kotlin
@Serializable
data object SecureStorageRoute

fun NavGraphBuilder.secureStorageScreen() {
    composable<SecureStorageRoute> { SecureStorageScreen() }
}

fun NavController.navigateToSecureStorage() = navigate(SecureStorageRoute)
```

Sin parámetros de entrada ni callback de salida: se navega hacia atrás con
el botón de sistema/back stack, igual que cualquier destino hoja del grafo.

### Integración en `HomeScreen` / `ModuloOneNavHost`

- `HomeScreen` recibe un nuevo parámetro `onOpenSecureStorage: () -> Unit` y
  pinta un segundo `Button` ("Almacenamiento seguro") bajo el de "Nuevo
  producto".
- Nuevos strings: `home_open_secure_storage`,
  `secure_storage_title`, `secure_storage_input_label`,
  `secure_storage_save`, `secure_storage_reveal`, `secure_storage_clear`,
  `secure_storage_revealed_label`, `secure_storage_error_save`,
  `secure_storage_error_reveal`.
- `ModuloOneNavHost` registra `secureStorageScreen()` y conecta
  `onOpenSecureStorage = navController::navigateToSecureStorage` en la
  llamada a `homeScreen(...)`.

## Manejo de errores

- Cualquier excepción de `Cipher`/`KeyStore` (p. ej.
  `GeneralSecurityException`, `KeyPermanentlyInvalidatedException`) o de
  E/S del DataStore queda capturada por `resultOf { }` dentro del
  repositorio y llega al ViewModel como `Result.Error`.
- El ViewModel no distingue tipos de excepción (a diferencia de
  `ServiceException` en red): un solo `SecureStorageErrorReason` por acción
  (`SAVE_FAILED` / `REVEAL_FAILED`), mapeado a `secure_storage_error_save` /
  `secure_storage_error_reveal` — no hay clasificación de errores de red
  aquí.
- `revealSecret()` sobre un DataStore vacío es un `Result.Error` explícito
  (excepción con mensaje claro), no un valor nulo silencioso — mantiene el
  contrato de `Result<String>` simple.

## Testing

- `test/.../core/testing/FakeSecretCipher.kt`: cifrado "falso" reversible
  (p. ej. invierte el `ByteArray` de la representación UTF-8, o aplica un
  XOR fijo) — no criptográfico, solo para probar la orquestación del
  repositorio sin depender del Keystore real.
- `test/.../core/testing/FakeSecureStorageRepository.kt`: fake en memoria
  para `SecureStorageViewModelTest`, con forma de forzar
  éxito/error en cada método (mismo patrón que `FakeSubmitProductRepository`).
- `test/.../core/data/repository/EncryptedSecureStorageRepositoryTest.kt`:
  usa `FakeDataStore` (ya existe) + `FakeSecretCipher` para verificar
  `hasSecret`, codificación Base64, y propagación de errores del cipher
  como `Result.Error`.
- `test/.../feature/securestorage/SecureStorageViewModelTest.kt`: guardar
  con éxito, guardar con error, revelar con éxito, revelar con error,
  borrar.
- `androidTest/.../core/data/crypto/KeystoreSecretCipherTest.kt`: test
  instrumentado (`connectedDebugAndroidTest`) que genera la clave real en
  el Keystore del dispositivo/emulador y verifica el round-trip
  `encrypt` → `decrypt` para un texto de ejemplo, y que dos `encrypt()`
  sucesivos del mismo texto producen IVs (y por tanto ciphertexts)
  distintos.

## Fuera de alcance

- Autenticación biométrica/PIN para desbloquear la clave.
- Rotación de claves o manejo de `KeyPermanentlyInvalidatedException` más
  allá de propagarla como error genérico.
- `androidx.security:security-crypto` (descartado explícitamente, ver
  Decisiones ya tomadas).
- Cualquier dato real de negocio: el "secreto" es un texto arbitrario sin
  significado de dominio.
