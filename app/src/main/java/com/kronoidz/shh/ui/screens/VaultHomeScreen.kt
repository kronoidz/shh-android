package com.kronoidz.shh.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kronoidz.shh.R
import com.kronoidz.shh.data.DecryptedVaultItem
import com.kronoidz.shh.data.VaultItemType
import com.kronoidz.shh.ui.VaultTab
import com.kronoidz.shh.util.SensitiveClipboard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultHomeScreen(
        activeTab: VaultTab,
        searchQuery: String,
        items: List<DecryptedVaultItem>,
        isFromCache: Boolean,
        hasPendingWrites: Boolean,
        errorMessage: String?,
        statusMessage: String?,
        onSelectTab: (VaultTab) -> Unit,
        onSearchQueryChange: (String) -> Unit,
        onSavePassword:
                (
                        id: String?,
                        title: String,
                        username: String?,
                        password: String,
                        url: String?) -> Unit,
        onSaveNote: (id: String?, title: String, content: String) -> Unit,
        onDeleteItem: (id: String) -> Unit,
        onLockVault: () -> Unit,
        onSignOut: () -> Unit,
        onClearMessages: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var editorTarget by remember { mutableStateOf<EditorMode?>(null) }
    var detailItem by remember { mutableStateOf<DecryptedVaultItem?>(null) }

    LaunchedEffect(errorMessage, statusMessage) {
        val msg = errorMessage ?: statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearMessages()
        }
    }

    Scaffold(
            topBar = {
                TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                        text = stringResource(R.string.app_name),
                                        fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                SyncStatusChip(
                                        isFromCache = isFromCache,
                                        hasPendingWrites = hasPendingWrites,
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = onLockVault) {
                                Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = stringResource(R.string.cd_lock_vault),
                                )
                            }
                            IconButton(onClick = onSignOut) {
                                Icon(
                                        Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = stringResource(R.string.cd_sign_out),
                                )
                            }
                        },
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                        onClick = {
                            editorTarget =
                                    when (activeTab) {
                                        VaultTab.PASSWORDS ->
                                                EditorMode.Create(VaultItemType.PASSWORD)
                                        VaultTab.NOTES -> EditorMode.Create(VaultItemType.NOTE)
                                    }
                        },
                ) {
                    Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription =
                                    stringResource(
                                            if (activeTab == VaultTab.PASSWORDS) {
                                                R.string.cd_add_password
                                            } else {
                                                R.string.cd_add_note
                                            },
                                    ),
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
                modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                                stringResource(
                                        if (activeTab == VaultTab.PASSWORDS) {
                                            R.string.search_passwords_placeholder
                                        } else {
                                            R.string.search_notes_placeholder
                                        },
                                ),
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                        Icons.Rounded.Clear,
                                        contentDescription =
                                                stringResource(R.string.cd_clear_search),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            PrimaryTabRow(
                    selectedTabIndex = activeTab.ordinal,
            ) {
                VaultTab.entries.forEach { tab ->
                    Tab(
                            selected = activeTab == tab,
                            onClick = { onSelectTab(tab) },
                            text = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }

            if (items.isEmpty()) {
                Box(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        contentAlignment = Alignment.Center,
                ) {
                    Text(
                            text =
                                    stringResource(
                                            when {
                                                searchQuery.isNotBlank() &&
                                                        activeTab == VaultTab.PASSWORDS ->
                                                        R.string.empty_search_passwords
                                                searchQuery.isNotBlank() ->
                                                        R.string.empty_search_notes
                                                activeTab == VaultTab.PASSWORDS ->
                                                        R.string.empty_passwords
                                                else -> R.string.empty_notes
                                            },
                                    ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                        contentPadding =
                                PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 12.dp,
                                        bottom = 88.dp,
                                ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                ) {
                    items(items, key = { it.id }) { item ->
                        when (item) {
                            is DecryptedVaultItem.PasswordItem ->
                                    PasswordRowCard(
                                            item = item,
                                            onClick = { detailItem = item },
                                            onCopyPassword = {
                                                SensitiveClipboard.copy(
                                                        context = context,
                                                        label =
                                                                context.getString(
                                                                        R.string.clipboard_password_label,
                                                                        item.title,
                                                                ),
                                                        secretText = item.password,
                                                        sensitive = true,
                                                )
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                            context.getString(
                                                                    R.string.snackbar_password_copied
                                                            )
                                                    )
                                                }
                                            },
                                    )
                            is DecryptedVaultItem.NoteItem ->
                                    NoteRowCard(
                                            item = item,
                                            onClick = { detailItem = item },
                                    )
                        }
                    }
                }
            }
        }
    }

    detailItem?.let { current ->
        ItemDetailDialog(
                item = current,
                onDismiss = { detailItem = null },
                onCopySensitive = { label, text ->
                    SensitiveClipboard.copy(context, label, text, sensitive = true)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                                context.getString(R.string.snackbar_item_copied, label)
                        )
                    }
                },
                onEdit = {
                    detailItem = null
                    editorTarget = EditorMode.Edit(current)
                },
                onDelete = {
                    detailItem = null
                    onDeleteItem(current.id)
                },
        )
    }

    editorTarget?.let { mode ->
        ItemEditorSheet(
                mode = mode,
                onDismiss = { editorTarget = null },
                onSavePassword = { id, title, username, password, url ->
                    onSavePassword(id, title, username, password, url)
                    editorTarget = null
                },
                onSaveNote = { id, title, content ->
                    onSaveNote(id, title, content)
                    editorTarget = null
                },
        )
    }
}

@Composable
private fun SyncStatusChip(
        isFromCache: Boolean,
        hasPendingWrites: Boolean,
) {
    val label =
            stringResource(
                    when {
                        hasPendingWrites -> R.string.sync_queued_offline
                        isFromCache -> R.string.sync_cached
                        else -> R.string.sync_synced
                    },
            )
    val icon =
            if (hasPendingWrites || isFromCache) {
                Icons.Rounded.CloudSync
            } else {
                Icons.Rounded.CloudDone
            }

    Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PasswordRowCard(
        item: DecryptedVaultItem.PasswordItem,
        onClick: () -> Unit,
        onCopyPassword: () -> Unit,
) {
    Card(
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp),
            ) {
                Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(9.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                )
                val subtitle = item.username ?: item.url
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onCopyPassword) {
                Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_password),
                )
            }
        }
    }
}

@Composable
private fun NoteRowCard(
        item: DecryptedVaultItem.NoteItem,
        onClick: () -> Unit,
) {
    Card(
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(40.dp),
            ) {
                Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(9.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                        text = stringResource(R.string.note_subtitle_tap_to_reveal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
