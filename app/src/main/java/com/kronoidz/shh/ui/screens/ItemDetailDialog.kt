package com.kronoidz.shh.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.kronoidz.shh.data.DecryptedVaultItem

@Composable
fun ItemDetailDialog(
        item: DecryptedVaultItem,
        onDismiss: () -> Unit,
        onCopySensitive: (label: String, text: String) -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit,
) {
    var revealPassword by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
                onDismissRequest = { confirmDelete = false },
                properties = DialogProperties(securePolicy = SecureFlagPolicyCompat),
                title = { Text("Delete item?") },
                text = { Text("\"${item.title}\" will be removed across synced devices.") },
                confirmButton = {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                },
        )
        return
    }

    AlertDialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(securePolicy = SecureFlagPolicyCompat),
            title = {
                Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                            text = item.title,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            text = {
                Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (item) {
                        is DecryptedVaultItem.PasswordItem -> {
                            if (!item.username.isNullOrBlank()) {
                                DetailField(
                                        label = "Username",
                                        value = item.username,
                                        onCopy = { onCopySensitive("Username", item.username) },
                                )
                            }
                            DetailField(
                                    label = "Password",
                                    value = if (revealPassword) item.password else "•".repeat(12),
                                    monospace = true,
                                    trailingExtra = {
                                        IconButton(onClick = { revealPassword = !revealPassword }) {
                                            Icon(
                                                    imageVector =
                                                            if (revealPassword) {
                                                                Icons.Rounded.VisibilityOff
                                                            } else {
                                                                Icons.Rounded.Visibility
                                                            },
                                                    contentDescription =
                                                            if (revealPassword) "Hide"
                                                            else "Reveal",
                                            )
                                        }
                                    },
                                    onCopy = { onCopySensitive("Password", item.password) },
                            )
                            if (!item.url.isNullOrBlank()) {
                                DetailField(
                                        label = "URL / App",
                                        value = item.url,
                                        onCopy = { onCopySensitive("URL", item.url) },
                                )
                            }
                        }
                        is DecryptedVaultItem.NoteItem -> {
                            Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                        text = item.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp),
                                )
                            }
                            Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth(),
                            ) {
                                TextButton(
                                        onClick = { onCopySensitive("Note", item.content) },
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                    Spacer(modifier = Modifier.padding(4.dp))
                                    Text("Copy Note")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private val SecureFlagPolicyCompat = androidx.compose.ui.window.SecureFlagPolicy.SecureOn

@Composable
private fun DetailField(
        label: String,
        value: String,
        monospace: Boolean = false,
        trailingExtra: (@Composable () -> Unit)? = null,
        onCopy: () -> Unit,
) {
    Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                        text = value,
                        style =
                                MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily =
                                                if (monospace) FontFamily.Monospace
                                                else FontFamily.Default,
                                ),
                )
            }
            trailingExtra?.invoke()
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label")
            }
        }
    }
}
