package com.kronoidz.shh.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.kronoidz.shh.crypto.CryptoProfile
import com.kronoidz.shh.crypto.NotePayload
import com.kronoidz.shh.crypto.PasswordPayload
import com.kronoidz.shh.crypto.VaultCrypto
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VaultSessionManager(
        private val repository: VaultRepository,
        private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _currentUser = MutableStateFlow<FirebaseUser?>(firebaseAuth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _cryptoProfile = MutableStateFlow<CryptoProfile?>(null)
    val cryptoProfile: StateFlow<CryptoProfile?> = _cryptoProfile.asStateFlow()

    private val _isProfileLoaded = MutableStateFlow(false)
    val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded.asStateFlow()

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _decryptedItems = MutableStateFlow<List<DecryptedVaultItem>>(emptyList())
    val decryptedItems: StateFlow<List<DecryptedVaultItem>> = _decryptedItems.asStateFlow()

    private val _isFromCache = MutableStateFlow(false)
    val isFromCache: StateFlow<Boolean> = _isFromCache.asStateFlow()

    private val _hasPendingWrites = MutableStateFlow(false)
    val hasPendingWrites: StateFlow<Boolean> = _hasPendingWrites.asStateFlow()

    private val encryptedItems = MutableStateFlow<List<EncryptedVaultItem>>(emptyList())
    private val startedActivities = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile private var vaultKeyInRam: ByteArray? = null

    private var profileListenerJob: Job? = null
    private var itemsListenerJob: Job? = null

    private val authListener =
            FirebaseAuth.AuthStateListener { auth ->
                val user = auth.currentUser
                val previousUid = _currentUser.value?.uid
                _currentUser.value = user
                if (user == null) {
                    stopListeners()
                    lock()
                    _cryptoProfile.value = null
                    _isProfileLoaded.value = true
                    encryptedItems.value = emptyList()
                } else if (user.uid != previousUid || profileListenerJob == null) {
                    lock()
                    startListeners(user.uid)
                }
            }

    init {
        firebaseAuth.addAuthStateListener(authListener)
        firebaseAuth.currentUser?.let { startListeners(it.uid) }
                ?: run { _isProfileLoaded.value = true }
    }

    fun onActivityStarted(activityToken: String) {
        startedActivities.add(activityToken)
    }

    fun onActivityStopped(activityToken: String, isChangingConfigurations: Boolean) {
        startedActivities.remove(activityToken)
        if (!isChangingConfigurations && startedActivities.isEmpty()) {
            lock()
        }
    }

    fun forceLock() {
        lock()
    }

    private fun startListeners(userId: String) {
        stopListeners()
        _isProfileLoaded.value = false

        profileListenerJob =
                scope.launch {
                    // Try server/default fetch first so returning users on a new device don't flash
                    // Setup
                    runCatching { repository.getCryptoProfile(userId) }
                            .onSuccess { fetched ->
                                if (fetched != null) {
                                    _cryptoProfile.value = fetched
                                }
                                _isProfileLoaded.value = true
                            }
                            .onFailure { _isProfileLoaded.value = true }

                    repository.observeCryptoProfile(userId).collect { (profile, isFromCache) ->
                        if (profile != null || !isFromCache) {
                            _cryptoProfile.value = profile
                            _isProfileLoaded.value = true
                        }
                    }
                }

        itemsListenerJob =
                scope.launch {
                    repository.observeEncryptedItems(userId).collect { snapshot ->
                        encryptedItems.value = snapshot.items
                        _isFromCache.value = snapshot.isFromCache
                        _hasPendingWrites.value = snapshot.hasPendingWrites
                        val key = vaultKeyInRam
                        if (key != null) {
                            decryptIntoRam(key, snapshot.items)
                        }
                    }
                }
    }

    private fun stopListeners() {
        profileListenerJob?.cancel()
        profileListenerJob = null
        itemsListenerJob?.cancel()
        itemsListenerJob = null
    }

    suspend fun createMasterProfile(masterPassword: CharArray): ByteArray {
        val userId = _currentUser.value?.uid ?: error("Not signed in")
        val (profile, vaultKey) =
                withContext(Dispatchers.Default) { VaultCrypto.createVaultProfile(masterPassword) }
        repository.saveCryptoProfile(userId, profile)
        _cryptoProfile.value = profile
        _isProfileLoaded.value = true
        unlockWithVaultKey(vaultKey.copyOf())
        return vaultKey
    }

    suspend fun unlockWithMasterPassword(masterPassword: CharArray): ByteArray {
        val profile =
                _cryptoProfile.value
                        ?: _currentUser.value?.uid?.let { repository.getCryptoProfile(it) }
                                ?: error("Vault crypto profile not found")
        val vaultKey =
                withContext(Dispatchers.Default) {
                    VaultCrypto.unlockVaultKey(masterPassword, profile)
                }
        unlockWithVaultKey(vaultKey.copyOf())
        return vaultKey
    }

    suspend fun unlockWithVaultKey(vaultKey: ByteArray) {
        val oldKey = vaultKeyInRam
        vaultKeyInRam = vaultKey.copyOf()
        VaultCrypto.wipe(oldKey)
        _isUnlocked.value = true
        decryptIntoRam(vaultKeyInRam!!, encryptedItems.value)
    }

    fun lock() {
        val existingKey = vaultKeyInRam
        vaultKeyInRam = null
        VaultCrypto.wipe(existingKey)
        _decryptedItems.value = emptyList()
        _isUnlocked.value = false
    }

    suspend fun savePasswordItem(
            itemId: String? = null,
            title: String,
            username: String?,
            password: String,
            url: String?,
    ) {
        val userId = _currentUser.value?.uid ?: error("Not signed in")
        val key = vaultKeyInRam ?: error("Vault is locked")
        val payload =
                PasswordPayload(
                        title = title.trim(),
                        username = username?.trim()?.takeIf { it.isNotEmpty() },
                        password = password,
                        url = url?.trim()?.takeIf { it.isNotEmpty() },
                )
        val blob =
                withContext(Dispatchers.Default) {
                    VaultCrypto.encryptPasswordPayload(key, payload)
                }
        repository.upsertEncryptedItem(
                userId = userId,
                itemId = itemId,
                type = VaultItemType.PASSWORD,
                blob = blob,
        )
    }

    suspend fun saveNoteItem(
            itemId: String? = null,
            title: String,
            content: String,
    ) {
        val userId = _currentUser.value?.uid ?: error("Not signed in")
        val key = vaultKeyInRam ?: error("Vault is locked")
        val payload =
                NotePayload(
                        title = title.trim(),
                        content = content,
                )
        val blob = withContext(Dispatchers.Default) { VaultCrypto.encryptNotePayload(key, payload) }
        repository.upsertEncryptedItem(
                userId = userId,
                itemId = itemId,
                type = VaultItemType.NOTE,
                blob = blob,
        )
    }

    fun deleteItem(itemId: String) {
        val userId = _currentUser.value?.uid ?: error("Not signed in")
        repository.softDeleteItem(userId, itemId)
    }

    private suspend fun decryptIntoRam(
            key: ByteArray,
            items: List<EncryptedVaultItem>,
    ) {
        val decrypted =
                withContext(Dispatchers.Default) {
                    items
                            .mapNotNull { item ->
                                runCatching {
                                            when (item.type) {
                                                VaultItemType.PASSWORD -> {
                                                    val payload =
                                                            VaultCrypto.decryptPasswordPayload(
                                                                    key,
                                                                    item.ivBase64,
                                                                    item.ciphertextBase64,
                                                            )
                                                    DecryptedVaultItem.PasswordItem(
                                                            id = item.id,
                                                            title = payload.title,
                                                            username = payload.username,
                                                            password = payload.password,
                                                            url = payload.url,
                                                            updatedAtMillis = item.updatedAtMillis,
                                                    )
                                                }
                                                VaultItemType.NOTE -> {
                                                    val payload =
                                                            VaultCrypto.decryptNotePayload(
                                                                    key,
                                                                    item.ivBase64,
                                                                    item.ciphertextBase64,
                                                            )
                                                    DecryptedVaultItem.NoteItem(
                                                            id = item.id,
                                                            title = payload.title,
                                                            content = payload.content,
                                                            updatedAtMillis = item.updatedAtMillis,
                                                    )
                                                }
                                            }
                                        }
                                        .getOrNull()
                            }
                            .sortedBy { it.title.lowercase() }
                }
        if (vaultKeyInRam != null) {
            _decryptedItems.value = decrypted
        }
    }
}
