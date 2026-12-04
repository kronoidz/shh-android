package com.kronoidz.shh.ui

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kronoidz.shh.R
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

enum class OverlayUnlockState {
    AUTHENTICATING,
    UNLOCKED,
    NEEDS_BIOMETRIC_RETRY,
    MASTER_PASSWORD_FALLBACK,
    NEEDS_SETUP_IN_MAIN_APP,
}

class OverlayVaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ShhApplication
    private val sessionManager = app.sessionManager
    private val biometricManager = app.biometricKeystoreManager

    private val _unlockState = MutableStateFlow(OverlayUnlockState.AUTHENTICATING)
    val unlockState: StateFlow<OverlayUnlockState> = _unlockState.asStateFlow()

    private val _activeTab = MutableStateFlow(VaultTab.PASSWORDS)
    val activeTab: StateFlow<VaultTab> = _activeTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _expandedNoteId = MutableStateFlow<String?>(null)
    val expandedNoteId: StateFlow<String?> = _expandedNoteId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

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

    fun selectTab(tab: VaultTab) {
        _activeTab.value = tab
        _expandedNoteId.value = null
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleNoteExpanded(noteId: String) {
        _expandedNoteId.value = if (_expandedNoteId.value == noteId) null else noteId
    }

    fun savePasswordItem(
            itemId: String? = null,
            title: String,
            username: String?,
            password: String,
            url: String?,
    ) {
        if (title.isBlank() || password.isEmpty()) {
            _errorMessage.value = app.getString(R.string.error_title_password_required)
            return
        }
        viewModelScope.launch {
            _errorMessage.value = null
            runCatching { sessionManager.savePasswordItem(itemId, title, username, password, url) }
                    .onFailure {
                        _errorMessage.value =
                                it.message ?: app.getString(R.string.error_save_password)
                    }
        }
    }

    fun saveNoteItem(
            itemId: String? = null,
            title: String,
            content: String,
    ) {
        if (title.isBlank() || content.isBlank()) {
            _errorMessage.value = app.getString(R.string.error_title_note_required)
            return
        }
        viewModelScope.launch {
            _errorMessage.value = null
            runCatching { sessionManager.saveNoteItem(itemId, title, content) }.onFailure {
                _errorMessage.value = it.message ?: app.getString(R.string.error_save_note)
            }
        }
    }

    fun deleteItem(itemId: String) {
        _errorMessage.value = null
        runCatching {
            sessionManager.deleteItem(itemId)
            if (_expandedNoteId.value == itemId) {
                _expandedNoteId.value = null
            }
        }.onFailure {
            _errorMessage.value = it.message ?: app.getString(R.string.error_delete_item)
        }
    }

    fun startBiometricUnlock(activity: FragmentActivity) {
        val user = sessionManager.currentUser.value
        if (user == null) {
            _unlockState.value = OverlayUnlockState.NEEDS_SETUP_IN_MAIN_APP
            return
        }

        val uid = user.uid
        if (!biometricManager.canAuthenticate() || !biometricManager.hasWrappedVaultKey(uid)) {
            _unlockState.value =
                    if (sessionManager.cryptoProfile.value != null) {
                        OverlayUnlockState.MASTER_PASSWORD_FALLBACK
                    } else {
                        OverlayUnlockState.NEEDS_SETUP_IN_MAIN_APP
                    }
            return
        }

        val cryptoObject = biometricManager.createDecryptCryptoObject(uid)
        if (cryptoObject == null) {
            _unlockState.value = OverlayUnlockState.MASTER_PASSWORD_FALLBACK
            _errorMessage.value = app.getString(R.string.error_biometric_invalidated)
            return
        }

        _unlockState.value = OverlayUnlockState.AUTHENTICATING
        _errorMessage.value = null

        val promptInfo =
                biometricManager.buildPromptInfo(
                        title = app.getString(R.string.biometric_prompt_overlay_title),
                        subtitle = app.getString(R.string.biometric_prompt_overlay_subtitle),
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
                                _unlockState.value = OverlayUnlockState.UNLOCKED
                            } finally {
                                VaultCrypto.wipe(unwrapped)
                            }
                        } else {
                            biometricManager.clearBiometricVaultKey(uid)
                            _unlockState.value = OverlayUnlockState.MASTER_PASSWORD_FALLBACK
                            _errorMessage.value =
                                    app.getString(R.string.error_biometric_unwrap_overlay)
                        }
                    }
                },
                onError = { _, errString ->
                    _unlockState.value = OverlayUnlockState.NEEDS_BIOMETRIC_RETRY
                    if (errString.isNotBlank()) {
                        _errorMessage.value = errString.toString()
                    }
                },
        )
    }

    fun switchToMasterPasswordFallback() {
        _errorMessage.value = null
        _unlockState.value = OverlayUnlockState.MASTER_PASSWORD_FALLBACK
    }

    fun unlockWithMasterPassword(password: String) {
        if (_isBusy.value || password.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val chars = password.toCharArray()
            var vaultKey: ByteArray? = null
            try {
                vaultKey = sessionManager.unlockWithMasterPassword(chars)
                _unlockState.value = OverlayUnlockState.UNLOCKED
            } catch (_: Throwable) {
                _errorMessage.value = app.getString(R.string.error_incorrect_master_password)
            } finally {
                VaultCrypto.wipe(vaultKey)
                VaultCrypto.wipe(chars)
                _isBusy.value = false
            }
        }
    }
}
