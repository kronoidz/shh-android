package com.kronoidz.shh.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kronoidz.shh.R
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class BiometricKeystoreManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val allowedAuthenticators: Int
        get() =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                } else {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                }

    fun canAuthenticate(): Boolean {
        val status = BiometricManager.from(appContext).canAuthenticate(allowedAuthenticators)
        return status == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun hasWrappedVaultKey(userId: String): Boolean {
        val hasBlob =
                prefs.contains(wrappedKeyPref(userId)) && prefs.contains(wrappedIvPref(userId))
        if (!hasBlob) return false
        return getExistingSecretKey(userId) != null
    }

    fun createEncryptCryptoObject(userId: String): BiometricPrompt.CryptoObject {
        val secretKey = generateOrReplaceSecretKey(userId)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        return BiometricPrompt.CryptoObject(cipher)
    }

    fun saveWrappedVaultKey(userId: String, authenticatedCipher: Cipher, vaultKey: ByteArray) {
        val wrappedBytes = authenticatedCipher.doFinal(vaultKey)
        val ivBytes = authenticatedCipher.iv
        prefs.edit()
                .putString(wrappedKeyPref(userId), VaultCrypto.encodeBase64(wrappedBytes))
                .putString(wrappedIvPref(userId), VaultCrypto.encodeBase64(ivBytes))
                .apply()
    }

    /**
     * Returns a CryptoObject initialized for decryption, or null if no key is enrolled or if the
     * Keystore key was invalidated (e.g., new biometric enrolled / lockscreen reset).
     */
    fun createDecryptCryptoObject(userId: String): BiometricPrompt.CryptoObject? {
        val ivBase64 = prefs.getString(wrappedIvPref(userId), null) ?: return null
        val secretKey = getExistingSecretKey(userId) ?: return null
        return try {
            val iv = VaultCrypto.decodeBase64(ivBase64)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            BiometricPrompt.CryptoObject(cipher)
        } catch (_: KeyPermanentlyInvalidatedException) {
            clearBiometricVaultKey(userId)
            null
        } catch (_: Exception) {
            null
        }
    }

    fun unwrapVaultKey(userId: String, authenticatedCipher: Cipher): ByteArray? {
        val wrappedBase64 = prefs.getString(wrappedKeyPref(userId), null) ?: return null
        val wrappedBytes = VaultCrypto.decodeBase64(wrappedBase64)
        return authenticatedCipher.doFinal(wrappedBytes)
    }

    fun clearBiometricVaultKey(userId: String) {
        prefs.edit().remove(wrappedKeyPref(userId)).remove(wrappedIvPref(userId)).apply()
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val alias = keyAlias(userId)
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
        }
    }

    fun buildPromptInfo(
            title: String,
            subtitle: String,
            negativeButtonText: String = appContext.getString(R.string.biometric_use_master_password),
    ): BiometricPrompt.PromptInfo {
        val builder =
                BiometricPrompt.PromptInfo.Builder()
                        .setTitle(title)
                        .setSubtitle(subtitle)
                        .setAllowedAuthenticators(allowedAuthenticators)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            builder.setNegativeButtonText(negativeButtonText)
        }
        return builder.build()
    }

    fun authenticate(
            activity: FragmentActivity,
            promptInfo: BiometricPrompt.PromptInfo,
            cryptoObject: BiometricPrompt.CryptoObject,
            onSuccess: (Cipher) -> Unit,
            onError: (Int, CharSequence) -> Unit,
            onFailed: () -> Unit = {},
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt =
                BiometricPrompt(
                        activity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(
                                    result: BiometricPrompt.AuthenticationResult
                            ) {
                                val cipher = result.cryptoObject?.cipher
                                if (cipher != null) {
                                    onSuccess(cipher)
                                } else {
                                    onError(
                                            -1,
                                            appContext.getString(R.string.biometric_cipher_unavailable),
                                    )
                                }
                            }

                            override fun onAuthenticationError(
                                    errorCode: Int,
                                    errString: CharSequence
                            ) {
                                onError(errorCode, errString)
                            }

                            override fun onAuthenticationFailed() {
                                onFailed()
                            }
                        },
                )
        prompt.authenticate(promptInfo, cryptoObject)
    }

    private fun getExistingSecretKey(userId: String): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val alias = keyAlias(userId)
        if (!keyStore.containsAlias(alias)) return null
        return (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun generateOrReplaceSecretKey(userId: String): SecretKey {
        val keyGenerator =
                KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_AES,
                        ANDROID_KEYSTORE,
                )
        val specBuilder =
                KeyGenParameterSpec.Builder(
                                keyAlias(userId),
                                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                        )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .setUserAuthenticationRequired(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            specBuilder.setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION") specBuilder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            specBuilder.setInvalidatedByBiometricEnrollment(true)
        }

        keyGenerator.init(specBuilder.build())
        return keyGenerator.generateKey()
    }

    private fun keyAlias(userId: String) = "shh_vault_biometric_key_$userId"
    private fun wrappedKeyPref(userId: String) = "wrapped_vault_key_$userId"
    private fun wrappedIvPref(userId: String) = "wrapped_vault_key_iv_$userId"

    companion object {
        private const val PREFS_NAME = "shh_keystore_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
