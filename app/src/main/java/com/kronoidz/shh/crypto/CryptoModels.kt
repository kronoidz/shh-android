package com.kronoidz.shh.crypto

import kotlinx.serialization.Serializable

data class CryptoProfile(
        val kdfAlgorithm: String = KDF_ALGORITHM_ARGON2ID,
        val kdfSalt: String = "",
        val kdfMemory: Int = DEFAULT_ARGON2_MEMORY_KIB,
        val kdfIterations: Int = DEFAULT_ARGON2_ITERATIONS,
        val kdfParallelism: Int = DEFAULT_ARGON2_PARALLELISM,
        val encryptedVaultKey: String = "",
        val vaultKeyIv: String = "",
        val updatedAtMillis: Long? = null,
) {
    companion object {
        const val KDF_ALGORITHM_ARGON2ID = "argon2id"
        const val DEFAULT_ARGON2_MEMORY_KIB = 65536
        const val DEFAULT_ARGON2_ITERATIONS = 3
        const val DEFAULT_ARGON2_PARALLELISM = 1
    }
}

data class EncryptedBlob(
        val ivBase64: String,
        val ciphertextBase64: String,
)

@Serializable
data class PasswordPayload(
        val title: String,
        val username: String? = null,
        val password: String,
        val url: String? = null,
)

@Serializable
data class NotePayload(
        val title: String,
        val content: String,
)
