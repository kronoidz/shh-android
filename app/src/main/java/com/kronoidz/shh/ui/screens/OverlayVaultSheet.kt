package com.kronoidz.shh.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.kronoidz.shh.R
import com.kronoidz.shh.data.DecryptedVaultItem
import com.kronoidz.shh.data.VaultItemType
import com.kronoidz.shh.ui.OverlayUnlockState
import com.kronoidz.shh.ui.VaultTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlayVaultSheet(
        unlockState: OverlayUnlockState,
        activeTab: VaultTab,
        searchQuery: String,
        items: List<DecryptedVaultItem>,
        expandedNoteId: String?,
        isBusy: Boolean,
        errorMessage: String?,
        onSelectTab: (VaultTab) -> Unit,
        onSearchQueryChange: (String) -> Unit,
        onPasswordTap: (DecryptedVaultItem.PasswordItem) -> Unit,
        onNoteTap: (String) -> Unit,
        onCopyNoteContent: (DecryptedVaultItem.NoteItem) -> Unit,
        onSavePassword:
                (
                        id: String?,
                        title: String,
                        username: String?,
                        password: String,
                        url: String?) -> Unit,
        onSaveNote: (id: String?, title: String, content: String) -> Unit,
        onDeleteItem: (id: String) -> Unit,
        onRetryBiometrics: () -> Unit,
        onSwitchToMasterPassword: () -> Unit,
        onUnlockWithMasterPassword: (String) -> Unit,
        onOpenMainApp: () -> Unit,
        onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val searchFocusRequester = remember { FocusRequester() }
    var editorTarget by remember { mutableStateOf<EditorMode?>(null) }
    var itemToDelete by remember { mutableStateOf<DecryptedVaultItem?>(null) }

    LaunchedEffect(unlockState) {
        if (unlockState == OverlayUnlockState.UNLOCKED) {
            searchFocusRequester.requestFocus()
        }
    }

    ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            scrimColor = Color.Transparent,
            properties =
                    ModalBottomSheetProperties(
                            securePolicy = SecureFlagPolicy.SecureOn,
                            shouldDismissOnBackPress = true,
                    ),
    ) {
        Column(
                modifier =
                        Modifier.fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(bottom = 12.dp),
        ) {
            Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                        text = stringResource(R.string.overlay_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                )
                if (unlockState == OverlayUnlockState.UNLOCKED) {
                    IconButton(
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
                }
            }

            when (unlockState) {
                OverlayUnlockState.AUTHENTICATING -> {
                    Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 44.dp),
                            contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                    text = stringResource(R.string.overlay_waiting_biometrics),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                OverlayUnlockState.NEEDS_BIOMETRIC_RETRY -> {
                    Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier =
                                    Modifier.fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                    ) {
                        Text(
                                text =
                                        errorMessage
                                                ?: stringResource(
                                                        R.string.overlay_biometric_cancelled
                                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                                onClick = onRetryBiometrics,
                                modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.unlock_with_biometrics))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onSwitchToMasterPassword) {
                            Text(stringResource(R.string.overlay_use_master_password))
                        }
                    }
                }
                OverlayUnlockState.MASTER_PASSWORD_FALLBACK -> {
                    var password by remember { mutableStateOf("") }
                    Column(
                            modifier =
                                    Modifier.fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!errorMessage.isNullOrBlank()) {
                            Text(
                                    text = errorMessage,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(stringResource(R.string.master_password_label)) },
                                singleLine = true,
                                enabled = !isBusy,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions =
                                        KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done,
                                        ),
                                keyboardActions =
                                        KeyboardActions(
                                                onDone = {
                                                    if (password.isNotEmpty() && !isBusy) {
                                                        val p = password
                                                        password = ""
                                                        onUnlockWithMasterPassword(p)
                                                    }
                                                },
                                        ),
                                modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                                onClick = {
                                    val p = password
                                    password = ""
                                    onUnlockWithMasterPassword(p)
                                },
                                enabled = !isBusy && password.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.overlay_deriving_key))
                            } else {
                                Text(stringResource(R.string.overlay_unlock_vault))
                            }
                        }
                    }
                }
                OverlayUnlockState.NEEDS_SETUP_IN_MAIN_APP -> {
                    Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier =
                                    Modifier.fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                    ) {
                        Text(
                                text = stringResource(R.string.overlay_needs_setup),
                                style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                                onClick = onOpenMainApp,
                                modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.overlay_open_main_app)) }
                    }
                }
                OverlayUnlockState.UNLOCKED -> {
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                                text = errorMessage,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }

                    OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = {
                                Text(stringResource(R.string.overlay_filter_placeholder))
                            },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(
                                                Icons.Rounded.Clear,
                                                contentDescription =
                                                        stringResource(R.string.action_clear),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier =
                                    Modifier.fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                            .focusRequester(searchFocusRequester),
                    )

                    PrimaryTabRow(selectedTabIndex = activeTab.ordinal) {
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
                                modifier = Modifier.fillMaxWidth().height(160.dp),
                                contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                    text =
                                            stringResource(
                                                    when {
                                                        searchQuery.isNotBlank() &&
                                                                activeTab == VaultTab.PASSWORDS ->
                                                                R.string
                                                                        .overlay_no_matching_passwords
                                                        searchQuery.isNotBlank() ->
                                                                R.string.overlay_no_matching_notes
                                                        activeTab == VaultTab.PASSWORDS ->
                                                                R.string.overlay_no_passwords
                                                        else -> R.string.overlay_no_notes
                                                    },
                                            ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .heightIn(min = 160.dp, max = 380.dp),
                        ) {
                            items(items, key = { it.id }) { item ->
                                when (item) {
                                    is DecryptedVaultItem.PasswordItem ->
                                            OverlayPasswordRow(
                                                    item = item,
                                                    onTap = { onPasswordTap(item) },
                                                    onEdit = { editorTarget = EditorMode.Edit(item) },
                                                    onDelete = { itemToDelete = item },
                                            )
                                    is DecryptedVaultItem.NoteItem ->
                                            OverlayNoteRow(
                                                    item = item,
                                                    isExpanded = expandedNoteId == item.id,
                                                    onTap = { onNoteTap(item.id) },
                                                    onCopy = { onCopyNoteContent(item) },
                                                    onEdit = { editorTarget = EditorMode.Edit(item) },
                                                    onDelete = { itemToDelete = item },
                                            )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    itemToDelete?.let { current ->
        AlertDialog(
                onDismissRequest = { itemToDelete = null },
                properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
                title = { Text(stringResource(R.string.delete_dialog_title)) },
                text = { Text(stringResource(R.string.delete_dialog_message, current.title)) },
                confirmButton = {
                    TextButton(
                            onClick = {
                                itemToDelete = null
                                onDeleteItem(current.id)
                            },
                    ) {
                        Text(
                                stringResource(R.string.action_delete),
                                color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { itemToDelete = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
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
private fun OverlayPasswordRow(
        item: DecryptedVaultItem.PasswordItem,
        onTap: () -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit,
) {
    Card(
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    ),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
    ) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                )
                val sub = item.username ?: item.url
                if (!sub.isNullOrBlank()) {
                    Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(36.dp),
            ) {
                Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.action_edit),
                        modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp),
            ) {
                Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun OverlayNoteRow(
        item: DecryptedVaultItem.NoteItem,
        isExpanded: Boolean,
        onTap: () -> Unit,
        onCopy: () -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit,
) {
    Card(
            colors =
                    CardDefaults.cardColors(
                            containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    ),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                )
                Text(
                        text =
                                stringResource(
                                        if (isExpanded) R.string.action_hide
                                        else R.string.action_reveal,
                                ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth(),
                    ) {
                        TextButton(onClick = onDelete) {
                            Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                    stringResource(R.string.action_delete),
                                    color = MaterialTheme.colorScheme.error,
                            )
                        }
                        TextButton(onClick = onEdit) {
                            Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_edit))
                        }
                        TextButton(onClick = onCopy) {
                            Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_copy))
                        }
                    }
                }
            }
        }
    }
}
