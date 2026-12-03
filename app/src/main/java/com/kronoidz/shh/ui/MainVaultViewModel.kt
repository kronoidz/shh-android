package com.kronoidz.shh.ui

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kronoidz.shh.ShhApplication
import com.kronoidz.shh.crypto.VaultCrypto
import com.kronoidz.shh.data.DecryptedVaultItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VaultTab(val label: String) {
    PASSWORDS("Passwords"),
    NOTES("Notes"),
}

sealed interface MainScreenState {
    data object Loading : MainScreenState
    data object LoggedOut : MainScreenState
    data object SetupMasterPassword : MainScreenState
    data object UnlockVault : MainScreenState
    data object VaultUnlocked : MainScreenState
}

class MainVaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ShhApplication
    private val sessionManager = app.sessionManager
    private val authManager = app.googleAuthManager
    private val biometricManager = app.biometricKeystoreManager

    val currentUser = sessionManager.currentUser
    val isFromCache = sessionManager.isFromCache
    val hasPendingWrites = sessionManager.hasPendingWrites

    val screenState: StateFlow<MainScreenState> =
            combine(
                            sessionManager.currentUser,
                            sessionManager.isProfileLoaded,
                            sessionManager.cryptoProfile,
                            sessionManager.isUnlocked,
                    ) { user, profileLoaded, profile, unlocked ->
                        when {
                            user == null -> MainScreenState.LoggedOut
                            !profileLoaded -> MainScreenState.Loading
                            profile == null -> MainScreenState.SetupMasterPassword
                            !unlocked -> MainScreenState.UnlockVault
                            else -> MainScreenState.VaultUnlocked
                        }
                    }
                    .stateIn(
                            viewModelScope,
                            SharingStarted.WhileSubscribed(5_000),
                            MainScreenState.Loading
                    )

    private val _activeTab = MutableStateFlow(VaultTab.PASSWORDS)
    val activeTab: StateFlow<VaultTab> = _activeTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredItems: StateFlow<List<DecryptedVaultItem>> =
            combine(
                            sessionManager.decryptedItems,
                            _activeTab,
                            _searchQuery,
                    ) { items, tab, query ->
                        val trimmed = query.trim()
                        items.filter { item ->
                            val matchesTab =
                                    when (tab) {
                                        VaultTab.PASSWORDS ->
                                                item is DecryptedVaultItem.PasswordItem
                                        VaultTab.NOTES -> item is DecryptedVaultItem.NoteItem
                                    }
                            val matchesQuery =
                                    trimmed.isEmpty() ||
                                            item.title.contains(trimmed, ignoreCase = true)
                            matchesTab && matchesQuery
                        }
                    }
                    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun clearMessages() {
        _errorMessage.value = null
        _statusMessage.value = null
    }

    fun selectTab(tab: VaultTab) {
        _activeTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun canUseBiometrics(): Boolean = biometricManager.canAuthenticate()

    fun hasBiometricKeyEnrolled(): Boolean {
        val uid = currentUser.value?.uid ?: return false
        return biometricManager.canAuthenticate() && biometricManager.hasWrappedVaultKey(uid)
    }

    fun signInWithGoogle(activity: FragmentActivity) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            authManager.signInWithGoogle(activity).onFailure {
                _errorMessage.value = it.message ?: "Google Sign-In failed."
            }
            _isBusy.value = false
        }
    }

    fun createMasterPassword(
            activity: FragmentActivity,
            password: String,
            confirmPassword: String,
            enableBiometricQuickUnlock: Boolean,
    ) {
        if (_isBusy.value) return
        if (password.length < 8) {
            _errorMessage.value = "Master Password must be at least 8 characters."
            return
        }
        if (password != confirmPassword) {
            _errorMessage.value = "Passwords do not match."
            return
        }

        val uid = currentUser.value?.uid ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val passwordChars = password.toCharArray()
            var vaultKey: ByteArray? = null
            try {
                vaultKey = sessionManager.createMasterProfile(passwordChars)
                if (enableBiometricQuickUnlock && biometricManager.canAuthenticate()) {
                    enrollBiometricsInternal(activity, uid, vaultKey)
                } else {
                    VaultCrypto.wipe(vaultKey)
                }
            } catch (t: Throwable) {
                VaultCrypto.wipe(vaultKey)
                _errorMessage.value = t.message ?: "Failed to initialize vault."
            } finally {
                VaultCrypto.wipe(passwordChars)
                _isBusy.value = false
            }
        }
    }

    fun unlockWithMasterPassword(
            activity: FragmentActivity,
            password: String,
            enrollBiometricsOnSuccess: Boolean,
    ) {
        if (_isBusy.value || password.isEmpty()) return
        val uid = currentUser.value?.uid ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val passwordChars = password.toCharArray()
            var vaultKey: ByteArray? = null
            try {
                vaultKey = sessionManager.unlockWithMasterPassword(passwordChars)
                if (enrollBiometricsOnSuccess && biometricManager.canAuthenticate()) {
                    enrollBiometricsInternal(activity, uid, vaultKey)
                } else {
                    VaultCrypto.wipe(vaultKey)
                }
            } catch (_: Throwable) {
                VaultCrypto.wipe(vaultKey)
                _errorMessage.value = "Incorrect Master Password."
            } finally {
                VaultCrypto.wipe(passwordChars)
                _isBusy.value = false
            }
        }
    }

    fun triggerBiometricUnlock(activity: FragmentActivity) {
        val uid = currentUser.value?.uid ?: return
        if (!biometricManager.canAuthenticate()) {
            _errorMessage.value = "Biometric or device credential authentication is unavailable."
            return
        }
        val cryptoObject = biometricManager.createDecryptCryptoObject(uid)
        if (cryptoObject == null) {
            _errorMessage.value = "Biometric key needs Master Password re-enrollment."
            return
        }

        clearMessages()
        val promptInfo =
                biometricManager.buildPromptInfo(
                        title = "Unlock shh",
                        subtitle = "Authenticate to unwrap your VaultKey",
                )
        biometricManager.authenticate(
                activity = activity,
                promptInfo = promptInfo,
                cryptoObject = cryptoObject,
                onSuccess = { cipher ->
                    viewModelScope.launch {
                        val unwrapped =
                                runCatching { biometricManager.unwrapVaultKey(uid, cipher) }
                                        .getOrNull()

                        if (unwrapped != null) {
                            try {
                                sessionManager.unlockWithVaultKey(unwrapped)
                            } finally {
                                VaultCrypto.wipe(unwrapped)
                            }
                        } else {
                            biometricManager.clearBiometricVaultKey(uid)
                            _errorMessage.value =
                                    "Could not unwrap VaultKey. Unlock with Master Password."
                        }
                    }
                },
                onError = { _, errString ->
                    if (errString.isNotBlank()) {
                        _statusMessage.value = errString.toString()
                    }
                },
        )
    }

    private fun enrollBiometricsInternal(
            activity: FragmentActivity,
            uid: String,
            vaultKey: ByteArray,
    ) {
        val cryptoObject =
                runCatching { biometricManager.createEncryptCryptoObject(uid) }.getOrElse {
                    VaultCrypto.wipe(vaultKey)
                    _statusMessage.value =
                            "Vault unlocked. Biometric enrollment skipped: ${it.message}"
                    return
                }

        val promptInfo =
                biometricManager.buildPromptInfo(
                        title = "Enable Quick Unlock",
                        subtitle = "Bind your VaultKey to device biometrics",
                        negativeButtonText = "Skip",
                )

        biometricManager.authenticate(
                activity = activity,
                promptInfo = promptInfo,
                cryptoObject = cryptoObject,
                onSuccess = { cipher ->
                    try {
                        biometricManager.saveWrappedVaultKey(uid, cipher, vaultKey)
                        _statusMessage.value = "Biometric quick unlock enabled."
                    } catch (t: Throwable) {
                        _errorMessage.value = "Failed to bind VaultKey: ${t.message}"
                    } finally {
                        VaultCrypto.wipe(vaultKey)
                    }
                },
                onError = { _, _ -> VaultCrypto.wipe(vaultKey) },
        )
    }

    fun savePasswordItem(
            itemId: String? = null,
            title: String,
            username: String?,
            password: String,
            url: String?,
    ) {
        if (title.isBlank() || password.isEmpty()) {
            _errorMessage.value = "Title and password are required."
            return
        }
        viewModelScope.launch {
            runCatching { sessionManager.savePasswordItem(itemId, title, username, password, url) }
                    .onFailure { _errorMessage.value = it.message ?: "Failed to save password." }
        }
    }

    fun saveNoteItem(
            itemId: String? = null,
            title: String,
            content: String,
    ) {
        if (title.isBlank() || content.isBlank()) {
            _errorMessage.value = "Title and note content are required."
            return
        }
        viewModelScope.launch {
            runCatching { sessionManager.saveNoteItem(itemId, title, content) }.onFailure {
                _errorMessage.value = it.message ?: "Failed to save note."
            }
        }
    }

    fun deleteItem(itemId: String) {
        runCatching { sessionManager.deleteItem(itemId) }.onFailure {
            _errorMessage.value = it.message ?: "Failed to delete item."
        }
    }

    fun lockVault() {
        _searchQuery.value = ""
        sessionManager.forceLock()
    }

    fun signOut() {
        viewModelScope.launch {
            val uid = currentUser.value?.uid
            if (uid != null) {
                biometricManager.clearBiometricVaultKey(uid)
            }
            _searchQuery.value = ""
            sessionManager.lock()
            authManager.signOut()
        }
    }
}
