package com.kronoidz.shh.crypto

import java.nio.CharBuffer
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

object VaultCrypto {
    private const val SALT_LENGTH_BYTES = 16
    private const val KEY_LENGTH_BYTES = 32
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun generateRandomBytes(length: Int): ByteArray {
        return ByteArray(length).also { secureRandom.nextBytes(it) }
    }

    fun deriveMasterKey(
            masterPassword: CharArray,
            salt: ByteArray,
            memoryKiB: Int = CryptoProfile.DEFAULT_ARGON2_MEMORY_KIB,
            iterations: Int = CryptoProfile.DEFAULT_ARGON2_ITERATIONS,
            parallelism: Int = CryptoProfile.DEFAULT_ARGON2_PARALLELISM,
    ): ByteArray {
        val passwordBytes = charArrayToUtf8Bytes(masterPassword)
        return try {
            val params =
                    Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                            .withSalt(salt)
                            .withMemoryAsKB(memoryKiB)
                            .withIterations(iterations)
                            .withParallelism(parallelism)
                            .build()

            val generator = Argon2BytesGenerator()
            generator.init(params)
            val derivedKey = ByteArray(KEY_LENGTH_BYTES)
            generator.generateBytes(passwordBytes, derivedKey)
            derivedKey
        } finally {
            wipe(passwordBytes)
        }
    }

    /**
     * Generates a 16-byte salt, derives MasterDerivedKey via Argon2id, generates a random 32-byte
     * VaultKey, and encrypts VaultKey with MasterDerivedKey using AES-256-GCM. Returns the
     * CryptoProfile for Firestore and the raw 32-byte VaultKey for in-RAM session use.
     */
    fun createVaultProfile(masterPassword: CharArray): Pair<CryptoProfile, ByteArray> {
        val salt = generateRandomBytes(SALT_LENGTH_BYTES)
        val masterDerivedKey =
                deriveMasterKey(
                        masterPassword = masterPassword,
                        salt = salt,
                        memoryKiB = CryptoProfile.DEFAULT_ARGON2_MEMORY_KIB,
                        iterations = CryptoProfile.DEFAULT_ARGON2_ITERATIONS,
                        parallelism = CryptoProfile.DEFAULT_ARGON2_PARALLELISM,
                )
        val vaultKey = generateRandomBytes(KEY_LENGTH_BYTES)
        return try {
            val encrypted = encryptAesGcm(masterDerivedKey, vaultKey)
            val profile =
                    CryptoProfile(
                            kdfAlgorithm = CryptoProfile.KDF_ALGORITHM_ARGON2ID,
                            kdfSalt = encodeBase64(salt),
                            kdfMemory = CryptoProfile.DEFAULT_ARGON2_MEMORY_KIB,
                            kdfIterations = CryptoProfile.DEFAULT_ARGON2_ITERATIONS,
                            kdfParallelism = CryptoProfile.DEFAULT_ARGON2_PARALLELISM,
                            encryptedVaultKey = encrypted.ciphertextBase64,
                            vaultKeyIv = encrypted.ivBase64,
                    )
            profile to vaultKey
        } finally {
            wipe(masterDerivedKey)
        }
    }

    /**
     * Derives MasterDerivedKey from the supplied Master Password and CryptoProfile parameters, and
     * decrypts the 32-byte VaultKey. Throws AEADBadTagException if password is wrong.
     */
    fun unlockVaultKey(masterPassword: CharArray, profile: CryptoProfile): ByteArray {
        require(profile.kdfAlgorithm == CryptoProfile.KDF_ALGORITHM_ARGON2ID) {
            "Unsupported KDF algorithm: ${profile.kdfAlgorithm}"
        }
        val salt = decodeBase64(profile.kdfSalt)
        val masterDerivedKey =
                deriveMasterKey(
                        masterPassword = masterPassword,
                        salt = salt,
                        memoryKiB = profile.kdfMemory,
                        iterations = profile.kdfIterations,
                        parallelism = profile.kdfParallelism,
                )
        return try {
            decryptAesGcm(
                    key = masterDerivedKey,
                    ivBase64 = profile.vaultKeyIv,
                    ciphertextBase64 = profile.encryptedVaultKey,
            )
        } finally {
            wipe(masterDerivedKey)
        }
    }

    fun encryptAesGcm(key: ByteArray, plaintext: ByteArray): EncryptedBlob {
        require(key.size == KEY_LENGTH_BYTES) { "AES-256 key must be 32 bytes" }
        val iv = generateRandomBytes(GCM_IV_LENGTH_BYTES)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val secretKey = SecretKeySpec(key, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedBlob(
                ivBase64 = encodeBase64(iv),
                ciphertextBase64 = encodeBase64(ciphertext),
        )
    }

    fun decryptAesGcm(key: ByteArray, ivBase64: String, ciphertextBase64: String): ByteArray {
        require(key.size == KEY_LENGTH_BYTES) { "AES-256 key must be 32 bytes" }
        val iv = decodeBase64(ivBase64)
        require(iv.size == GCM_IV_LENGTH_BYTES) { "GCM IV must be 12 bytes" }
        val ciphertext = decodeBase64(ciphertextBase64)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val secretKey = SecretKeySpec(key, "AES")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun encryptPasswordPayload(vaultKey: ByteArray, payload: PasswordPayload): EncryptedBlob {
        val jsonBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        return try {
            encryptAesGcm(vaultKey, jsonBytes)
        } finally {
            wipe(jsonBytes)
        }
    }

    fun decryptPasswordPayload(
            vaultKey: ByteArray,
            ivBase64: String,
            ciphertextBase64: String,
    ): PasswordPayload {
        val plaintextBytes = decryptAesGcm(vaultKey, ivBase64, ciphertextBase64)
        return try {
            json.decodeFromString<PasswordPayload>(plaintextBytes.toString(Charsets.UTF_8))
        } finally {
            wipe(plaintextBytes)
        }
    }

    fun encryptNotePayload(vaultKey: ByteArray, payload: NotePayload): EncryptedBlob {
        val jsonBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        return try {
            encryptAesGcm(vaultKey, jsonBytes)
        } finally {
            wipe(jsonBytes)
        }
    }

    fun decryptNotePayload(
            vaultKey: ByteArray,
            ivBase64: String,
            ciphertextBase64: String,
    ): NotePayload {
        val plaintextBytes = decryptAesGcm(vaultKey, ivBase64, ciphertextBase64)
        return try {
            json.decodeFromString<NotePayload>(plaintextBytes.toString(Charsets.UTF_8))
        } finally {
            wipe(plaintextBytes)
        }
    }

    fun generateStrongPassword(length: Int = 20): String {
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghijkmnopqrstuvwxyz"
        val digits = "23456789"
        val symbols = "!@#$%^&*-_=+?"
        val all = upper + lower + digits + symbols

        val chars = CharArray(length)
        chars[0] = upper[secureRandom.nextInt(upper.length)]
        chars[1] = lower[secureRandom.nextInt(lower.length)]
        chars[2] = digits[secureRandom.nextInt(digits.length)]
        chars[3] = symbols[secureRandom.nextInt(symbols.length)]
        for (i in 4 until length) {
            chars[i] = all[secureRandom.nextInt(all.length)]
        }
        // Fisher-Yates shuffle
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars).also { wipe(chars) }
    }

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decodeBase64(encoded: String): ByteArray = Base64.getDecoder().decode(encoded)

    fun wipe(bytes: ByteArray?) {
        bytes?.fill(0)
    }

    fun wipe(chars: CharArray?) {
        chars?.fill('\u0000')
    }

    private fun charArrayToUtf8Bytes(chars: CharArray): ByteArray {
        val charBuffer = CharBuffer.wrap(chars)
        val byteBuffer = Charsets.UTF_8.encode(charBuffer)
        val bytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(bytes)
        if (byteBuffer.hasArray()) {
            byteBuffer.array().fill(0)
        }
        return bytes
    }
}
