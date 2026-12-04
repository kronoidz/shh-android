package com.kronoidz.shh.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import com.kronoidz.shh.R
import com.kronoidz.shh.crypto.VaultCrypto
import com.kronoidz.shh.data.DecryptedVaultItem
import com.kronoidz.shh.data.VaultItemType

sealed interface EditorMode {
    data class Create(val type: VaultItemType) : EditorMode
    data class Edit(val item: DecryptedVaultItem) : EditorMode
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemEditorSheet(
        mode: EditorMode,
        onDismiss: () -> Unit,
        onSavePassword:
                (
                        id: String?,
                        title: String,
                        username: String?,
                        password: String,
                        url: String?) -> Unit,
        onSaveNote: (id: String?, title: String, content: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val editingItem = (mode as? EditorMode.Edit)?.item
    val type =
            when (mode) {
                is EditorMode.Create -> mode.type
                is EditorMode.Edit -> mode.item.type
            }

    var title by remember(mode) { mutableStateOf(editingItem?.title ?: "") }
    var username by
            remember(mode) {
                mutableStateOf((editingItem as? DecryptedVaultItem.PasswordItem)?.username ?: "")
            }
    var password by
            remember(mode) {
                mutableStateOf((editingItem as? DecryptedVaultItem.PasswordItem)?.password ?: "")
            }
    var url by
            remember(mode) {
                mutableStateOf((editingItem as? DecryptedVaultItem.PasswordItem)?.url ?: "")
            }
    var noteContent by
            remember(mode) {
                mutableStateOf((editingItem as? DecryptedVaultItem.NoteItem)?.content ?: "")
            }
    var showPassword by remember { mutableStateOf(false) }

    ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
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
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                    text =
                            stringResource(
                                    when {
                                        editingItem != null && type == VaultItemType.PASSWORD ->
                                                R.string.editor_edit_password
                                        editingItem != null && type == VaultItemType.NOTE ->
                                                R.string.editor_edit_note
                                        type == VaultItemType.PASSWORD ->
                                                R.string.editor_new_password
                                        else -> R.string.editor_new_note
                                    },
                            ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.editor_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
            )

            if (type == VaultItemType.PASSWORD) {
                OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.editor_username_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.editor_password_label)) },
                        singleLine = true,
                        visualTransformation =
                                if (showPassword) VisualTransformation.None
                                else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            Row {
                                IconButton(
                                        onClick = {
                                            password = VaultCrypto.generateStrongPassword()
                                        }
                                ) {
                                    Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription =
                                                    stringResource(
                                                            R.string.editor_generate_password
                                                    ),
                                    )
                                }
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                            imageVector =
                                                    if (showPassword) Icons.Rounded.VisibilityOff
                                                    else Icons.Rounded.Visibility,
                                            contentDescription =
                                                    stringResource(
                                                            if (showPassword) {
                                                                R.string.action_hide_password
                                                            } else {
                                                                R.string.action_show_password
                                                            },
                                                    ),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(stringResource(R.string.editor_url_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                        value = noteContent,
                        onValueChange = { noteContent = it },
                        label = { Text(stringResource(R.string.editor_note_content_label)) },
                        minLines = 5,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.action_cancel)) }

                val canSave =
                        if (type == VaultItemType.PASSWORD) {
                            title.isNotBlank() && password.isNotEmpty()
                        } else {
                            title.isNotBlank() && noteContent.isNotBlank()
                        }

                Button(
                        onClick = {
                            if (type == VaultItemType.PASSWORD) {
                                onSavePassword(editingItem?.id, title, username, password, url)
                            } else {
                                onSaveNote(editingItem?.id, title, noteContent)
                            }
                        },
                        enabled = canSave,
                        modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.editor_save_encrypted)) }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
