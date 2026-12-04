package com.kronoidz.shh

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kronoidz.shh.ui.OverlayVaultViewModel
import com.kronoidz.shh.ui.screens.OverlayVaultSheet
import com.kronoidz.shh.ui.theme.ShhTheme
import com.kronoidz.shh.util.SensitiveClipboard

class OverlayVaultActivity : FragmentActivity() {

    private val viewModel: OverlayVaultViewModel by viewModels()
    private val activityToken = "OverlayVaultActivity@${System.identityHashCode(this)}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenSecurity()
        enableEdgeToEdge()

        val sessionManager = (application as ShhApplication).sessionManager
        sessionManager.forceLock()

        setContent {
            ShhTheme {
                val unlockState by viewModel.unlockState.collectAsStateWithLifecycle()
                val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
                val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                val filteredItems by viewModel.filteredItems.collectAsStateWithLifecycle()
                val expandedNoteId by viewModel.expandedNoteId.collectAsStateWithLifecycle()
                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

                OverlayVaultSheet(
                        unlockState = unlockState,
                        activeTab = activeTab,
                        searchQuery = searchQuery,
                        items = filteredItems,
                        expandedNoteId = expandedNoteId,
                        isBusy = isBusy,
                        errorMessage = errorMessage,
                        onSelectTab = viewModel::selectTab,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onPasswordTap = { item ->
                            SensitiveClipboard.copy(
                                    context = this,
                                    label =
                                            getString(
                                                    R.string.clipboard_password_label,
                                                    item.title,
                                            ),
                                    secretText = item.password,
                                    sensitive = true,
                            )
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toast.makeText(
                                                this,
                                                getString(R.string.toast_password_copied),
                                                Toast.LENGTH_SHORT,
                                        )
                                        .show()
                            }
                            finishWithNoAnimation()
                        },
                        onNoteTap = viewModel::toggleNoteExpanded,
                        onCopyNoteContent = { note ->
                            SensitiveClipboard.copy(
                                    context = this,
                                    label = note.title,
                                    secretText = note.content,
                                    sensitive = true,
                            )
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toast.makeText(
                                                this,
                                                getString(R.string.toast_note_copied),
                                                Toast.LENGTH_SHORT,
                                        )
                                        .show()
                            }
                        },
                        onSavePassword = viewModel::savePasswordItem,
                        onSaveNote = viewModel::saveNoteItem,
                        onDeleteItem = viewModel::deleteItem,
                        onRetryBiometrics = { viewModel.startBiometricUnlock(this) },
                        onSwitchToMasterPassword = viewModel::switchToMasterPasswordFallback,
                        onUnlockWithMasterPassword = viewModel::unlockWithMasterPassword,
                        onOpenMainApp = {
                            startActivity(
                                    Intent(this, MainActivity::class.java).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    },
                            )
                            finishWithNoAnimation()
                        },
                        onDismiss = { finishWithNoAnimation() },
                )
            }
        }

        if (savedInstanceState == null) {
            viewModel.startBiometricUnlock(this)
        }
    }

    override fun onStart() {
        super.onStart()
        (application as ShhApplication).sessionManager.onActivityStarted(activityToken)
    }

    override fun onStop() {
        (application as ShhApplication).sessionManager.onActivityStopped(
                activityToken = activityToken,
                isChangingConfigurations = isChangingConfigurations,
        )
        super.onStop()
    }

    private fun finishWithNoAnimation() {
        (application as ShhApplication).sessionManager.forceLock()
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION") overridePendingTransition(0, 0)
        }
    }

    private fun applyScreenSecurity() {
        window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
    }
}
