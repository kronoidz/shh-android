package com.kronoidz.shh.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestoreSettings
import com.kronoidz.shh.crypto.CryptoProfile
import com.kronoidz.shh.crypto.EncryptedBlob
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class VaultRepository(
        private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    companion object {
        @Volatile private var cacheConfigured = false

        fun configureOfflineCache(firestore: FirebaseFirestore = FirebaseFirestore.getInstance()) {
            if (cacheConfigured) return
            synchronized(this) {
                if (cacheConfigured) return
                val settings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
                firestore.firestoreSettings = settings
                cacheConfigured = true
            }
        }
    }

    private fun profileDoc(userId: String) =
            firestore.collection("users").document(userId).collection("crypto").document("profile")

    private fun itemsCollection(userId: String) =
            firestore.collection("users").document(userId).collection("items")

    suspend fun getCryptoProfile(userId: String): CryptoProfile? {
        val snapshot = profileDoc(userId).get().await()
        return snapshot.toCryptoProfile()
    }

    fun observeCryptoProfile(userId: String): Flow<Pair<CryptoProfile?, Boolean>> = callbackFlow {
        val registration =
                profileDoc(userId).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        trySend(null to false)
                        return@addSnapshotListener
                    }
                    val profile = snapshot?.toCryptoProfile()
                    val isFromCache = snapshot?.metadata?.isFromCache ?: false
                    trySend(profile to isFromCache)
                }
        awaitClose { registration.remove() }
    }

    fun saveCryptoProfile(userId: String, profile: CryptoProfile) {
        val data =
                hashMapOf(
                        "kdfAlgorithm" to profile.kdfAlgorithm,
                        "kdfSalt" to profile.kdfSalt,
                        "kdfMemory" to profile.kdfMemory,
                        "kdfIterations" to profile.kdfIterations,
                        "kdfParallelism" to profile.kdfParallelism,
                        "encryptedVaultKey" to profile.encryptedVaultKey,
                        "vaultKeyIv" to profile.vaultKeyIv,
                        "updatedAt" to FieldValue.serverTimestamp(),
                )
        profileDoc(userId).set(data, SetOptions.merge())
    }

    fun observeEncryptedItems(userId: String): Flow<EncryptedItemsSnapshot> = callbackFlow {
        val registration =
                itemsCollection(userId).addSnapshotListener(MetadataChanges.INCLUDE) {
                        querySnapshot,
                        error ->
                    if (error != null || querySnapshot == null) {
                        return@addSnapshotListener
                    }

                    val items =
                            querySnapshot.documents
                                    .mapNotNull { doc ->
                                        val deletedAt = doc.getTimestamp("deletedAt")
                                        if (deletedAt != null) return@mapNotNull null

                                        val type =
                                                VaultItemType.fromFirestore(doc.getString("type"))
                                                        ?: return@mapNotNull null
                                        val iv = doc.getString("iv") ?: return@mapNotNull null
                                        val ciphertext =
                                                doc.getString("ciphertext")
                                                        ?: return@mapNotNull null
                                        val updatedAt =
                                                doc.getTimestamp(
                                                                "updatedAt",
                                                                DocumentSnapshot
                                                                        .ServerTimestampBehavior
                                                                        .ESTIMATE,
                                                        )
                                                        ?.toDate()
                                                        ?.time
                                                        ?: System.currentTimeMillis()

                                        EncryptedVaultItem(
                                                id = doc.id,
                                                type = type,
                                                ivBase64 = iv,
                                                ciphertextBase64 = ciphertext,
                                                updatedAtMillis = updatedAt,
                                                deletedAtMillis = null,
                                        )
                                    }
                                    .sortedByDescending { it.updatedAtMillis }

                    trySend(
                            EncryptedItemsSnapshot(
                                    items = items,
                                    isFromCache = querySnapshot.metadata.isFromCache,
                                    hasPendingWrites = querySnapshot.metadata.hasPendingWrites(),
                            ),
                    )
                }

        awaitClose { registration.remove() }
    }

    fun upsertEncryptedItem(
            userId: String,
            itemId: String? = null,
            type: VaultItemType,
            blob: EncryptedBlob,
    ): String {
        val id = itemId ?: UUID.randomUUID().toString()
        val data =
                hashMapOf<String, Any?>(
                        "type" to type.firestoreValue,
                        "iv" to blob.ivBase64,
                        "ciphertext" to blob.ciphertextBase64,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "deletedAt" to null,
                )
        itemsCollection(userId).document(id).set(data)
        return id
    }

    fun softDeleteItem(userId: String, itemId: String) {
        val updates =
                hashMapOf<String, Any>(
                        "deletedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                )
        itemsCollection(userId).document(itemId).update(updates)
    }

    private fun DocumentSnapshot.toCryptoProfile(): CryptoProfile? {
        if (!exists()) return null
        val encryptedVaultKey = getString("encryptedVaultKey") ?: return null
        val vaultKeyIv = getString("vaultKeyIv") ?: return null
        val kdfSalt = getString("kdfSalt") ?: return null
        return CryptoProfile(
                kdfAlgorithm = getString("kdfAlgorithm") ?: CryptoProfile.KDF_ALGORITHM_ARGON2ID,
                kdfSalt = kdfSalt,
                kdfMemory =
                        (getLong("kdfMemory") ?: CryptoProfile.DEFAULT_ARGON2_MEMORY_KIB.toLong())
                                .toInt(),
                kdfIterations =
                        (getLong("kdfIterations")
                                        ?: CryptoProfile.DEFAULT_ARGON2_ITERATIONS.toLong())
                                .toInt(),
                kdfParallelism =
                        (getLong("kdfParallelism")
                                        ?: CryptoProfile.DEFAULT_ARGON2_PARALLELISM.toLong())
                                .toInt(),
                encryptedVaultKey = encryptedVaultKey,
                vaultKeyIv = vaultKeyIv,
                updatedAtMillis =
                        getTimestamp(
                                        "updatedAt",
                                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                                )
                                ?.toDate()
                                ?.time,
        )
    }
}
