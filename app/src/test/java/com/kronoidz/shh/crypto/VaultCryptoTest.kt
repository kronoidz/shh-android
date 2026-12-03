package com.kronoidz.shh.crypto

import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultCryptoTest {

    @Test
    fun `deriveMasterKey is deterministic for same password and salt`() {
        val salt = ByteArray(16) { it.toByte() }
        val key1 =
                VaultCrypto.deriveMasterKey(
                        masterPassword = "correct horse battery staple".toCharArray(),
                        salt = salt,
                        memoryKiB = 65536,
                        iterations = 3,
                        parallelism = 1,
                )
        val key2 =
                VaultCrypto.deriveMasterKey(
                        masterPassword = "correct horse battery staple".toCharArray(),
                        salt = salt,
                        memoryKiB = 65536,
                        iterations = 3,
                        parallelism = 1,
                )

        assertEquals(32, key1.size)
        assertArrayEquals(key1, key2)
    }

    @Test
    fun `createVaultProfile and unlockVaultKey succeed with correct password and fail with wrong password`() {
        val masterPassword = "super-secret-master-password".toCharArray()
        val (profile, createdVaultKey) = VaultCrypto.createVaultProfile(masterPassword)

        assertEquals("argon2id", profile.kdfAlgorithm)
        assertEquals(65536, profile.kdfMemory)
        assertEquals(3, profile.kdfIterations)
        assertEquals(1, profile.kdfParallelism)
        assertEquals(16, VaultCrypto.decodeBase64(profile.kdfSalt).size)
        assertEquals(12, VaultCrypto.decodeBase64(profile.vaultKeyIv).size)
        assertEquals(32, createdVaultKey.size)

        val unlockedVaultKey =
                VaultCrypto.unlockVaultKey(
                        "super-secret-master-password".toCharArray(),
                        profile,
                )
        assertArrayEquals(createdVaultKey, unlockedVaultKey)

        assertThrows(AEADBadTagException::class.java) {
            VaultCrypto.unlockVaultKey("wrong-password".toCharArray(), profile)
        }
    }

    @Test
    fun `encrypt and decrypt password payload roundtrips with unique random IV`() {
        val vaultKey = VaultCrypto.generateRandomBytes(32)
        val payload =
                PasswordPayload(
                        title = "GitHub",
                        username = "alice@example.com",
                        password = "P@ssw0rd!VeryLong",
                        url = "https://github.com",
                )

        val blob1 = VaultCrypto.encryptPasswordPayload(vaultKey, payload)
        val blob2 = VaultCrypto.encryptPasswordPayload(vaultKey, payload)

        assertNotEquals(blob1.ivBase64, blob2.ivBase64)
        assertNotEquals(blob1.ciphertextBase64, blob2.ciphertextBase64)
        assertEquals(12, VaultCrypto.decodeBase64(blob1.ivBase64).size)

        val decrypted =
                VaultCrypto.decryptPasswordPayload(
                        vaultKey = vaultKey,
                        ivBase64 = blob1.ivBase64,
                        ciphertextBase64 = blob1.ciphertextBase64,
                )
        assertEquals(payload, decrypted)
    }

    @Test
    fun `encrypt and decrypt password payload handles null optional fields`() {
        val vaultKey = VaultCrypto.generateRandomBytes(32)
        val payload =
                PasswordPayload(
                        title = "WiFi",
                        username = null,
                        password = "router-password-123",
                        url = null,
                )

        val blob = VaultCrypto.encryptPasswordPayload(vaultKey, payload)
        val decrypted =
                VaultCrypto.decryptPasswordPayload(vaultKey, blob.ivBase64, blob.ciphertextBase64)

        assertEquals("WiFi", decrypted.title)
        assertNull(decrypted.username)
        assertEquals("router-password-123", decrypted.password)
        assertNull(decrypted.url)
    }

    @Test
    fun `encrypt and decrypt note payload roundtrips and detects tampering`() {
        val vaultKey = VaultCrypto.generateRandomBytes(32)
        val note =
                NotePayload(
                        title = "Recovery Codes",
                        content = "code-1\ncode-2\ncode-3",
                )

        val blob = VaultCrypto.encryptNotePayload(vaultKey, note)
        val decrypted =
                VaultCrypto.decryptNotePayload(vaultKey, blob.ivBase64, blob.ciphertextBase64)
        assertEquals(note, decrypted)

        val tamperedBytes =
                VaultCrypto.decodeBase64(blob.ciphertextBase64).apply {
                    this[0] = (this[0].toInt() xor 0xFF).toByte()
                }
        assertThrows(AEADBadTagException::class.java) {
            VaultCrypto.decryptNotePayload(
                    vaultKey,
                    blob.ivBase64,
                    VaultCrypto.encodeBase64(tamperedBytes),
            )
        }
    }

    @Test
    fun `wipe zeroes byte and char arrays`() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val chars = charArrayOf('a', 'b', 'c')

        VaultCrypto.wipe(bytes)
        VaultCrypto.wipe(chars)

        assertArrayEquals(byteArrayOf(0, 0, 0, 0), bytes)
        assertArrayEquals(charArrayOf('\u0000', '\u0000', '\u0000'), chars)
    }
}
