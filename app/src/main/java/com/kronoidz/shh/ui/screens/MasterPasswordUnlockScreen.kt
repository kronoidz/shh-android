package com.kronoidz.shh.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun MasterPasswordUnlockScreen(
        userEmail: String?,
        hasBiometricsEnrolled: Boolean,
        canUseBiometrics: Boolean,
        isBusy: Boolean,
        errorMessage: String?,
        statusMessage: String?,
        onUnlockWithPassword: (password: String, enrollBiometrics: Boolean) -> Unit,
        onUnlockWithBiometrics: () -> Unit,
        onSignOut: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var enrollBiometrics by remember { mutableStateOf(canUseBiometrics && !hasBiometricsEnrolled) }

    LaunchedEffect(hasBiometricsEnrolled) {
        if (hasBiometricsEnrolled) {
            onUnlockWithBiometrics()
        }
    }

    Scaffold { padding ->
        Column(
                modifier =
                        Modifier.fillMaxSize()
                                .padding(padding)
                                .imePadding()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                    text = "Unlock shh",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                    text = userEmail ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (hasBiometricsEnrolled) {
                OutlinedButton(
                        onClick = onUnlockWithBiometrics,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Unlock with Biometrics")
                }

                Spacer(modifier = Modifier.height(20.dp))
            }

            OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Master Password") },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation =
                            if (showPassword) VisualTransformation.None
                            else PasswordVisualTransformation(),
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
                                            onUnlockWithPassword(p, enrollBiometrics)
                                        }
                                    },
                            ),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                    imageVector =
                                            if (showPassword) Icons.Rounded.VisibilityOff
                                            else Icons.Rounded.Visibility,
                                    contentDescription =
                                            if (showPassword) "Hide password" else "Show password",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
            )

            if (canUseBiometrics && !hasBiometricsEnrolled) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                ) {
                    Checkbox(
                            checked = enrollBiometrics,
                            onCheckedChange = { enrollBiometrics = it },
                            enabled = !isBusy,
                    )
                    Text(
                            text = "Enable Biometric / Device Credential quick unlock",
                            style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                    )
                }
            } else if (!statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                        text = statusMessage,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                    onClick = {
                        val p = password
                        password = ""
                        onUnlockWithPassword(p, enrollBiometrics)
                    },
                    enabled = !isBusy && password.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Unlocking…")
                } else {
                    Text("Unlock with Master Password")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            TextButton(
                    onClick = onSignOut,
                    enabled = !isBusy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Sign out") }
        }
    }
}
