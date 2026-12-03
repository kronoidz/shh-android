package com.kronoidz.shh.data

enum class VaultItemType(val firestoreValue: String) {
    PASSWORD("password"),
    NOTE("note");

    companion object {
        fun fromFirestore(value: String?): VaultItemType? =
                entries.firstOrNull { it.firestoreValue == value }
    }
}

data class EncryptedVaultItem(
        val id: String,
        val type: VaultItemType,
        val ivBase64: String,
        val ciphertextBase64: String,
        val updatedAtMillis: Long,
        val deletedAtMillis: Long? = null,
)

data class EncryptedItemsSnapshot(
        val items: List<EncryptedVaultItem>,
        val isFromCache: Boolean,
        val hasPendingWrites: Boolean,
)

sealed interface DecryptedVaultItem {
    val id: String
    val type: VaultItemType
    val title: String
    val updatedAtMillis: Long

    data class PasswordItem(
            override val id: String,
            override val title: String,
            val username: String?,
            val password: String,
            val url: String?,
            override val updatedAtMillis: Long,
    ) : DecryptedVaultItem {
        override val type: VaultItemType = VaultItemType.PASSWORD
    }

    data class NoteItem(
            override val id: String,
            override val title: String,
            val content: String,
            override val updatedAtMillis: Long,
    ) : DecryptedVaultItem {
        override val type: VaultItemType = VaultItemType.NOTE
    }
}
