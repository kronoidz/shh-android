package com.kronoidz.shh

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kronoidz.shh.ui.MainScreenState
import com.kronoidz.shh.ui.MainVaultViewModel
import com.kronoidz.shh.ui.screens.LoginScreen
import com.kronoidz.shh.ui.screens.MasterPasswordSetupScreen
import com.kronoidz.shh.ui.screens.MasterPasswordUnlockScreen
import com.kronoidz.shh.ui.screens.VaultHomeScreen
import com.kronoidz.shh.ui.theme.ShhTheme

class MainActivity : FragmentActivity() {

    private val viewModel: MainVaultViewModel by viewModels()
    private val activityToken = "MainActivity@${System.identityHashCode(this)}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenSecurity()
        enableEdgeToEdge()

        setContent {
            ShhTheme {
                val screenState by viewModel.screenState.collectAsStateWithLifecycle()
                val user by viewModel.currentUser.collectAsStateWithLifecycle()
                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
                val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
                val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
                val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                val filteredItems by viewModel.filteredItems.collectAsStateWithLifecycle()
                val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
                val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()

                when (screenState) {
                    MainScreenState.Loading -> {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator() }
                        }
                    }
                    MainScreenState.LoggedOut -> {
                        LoginScreen(
                                isBusy = isBusy,
                                errorMessage = errorMessage,
                                onSignInClick = { viewModel.signInWithGoogle(this) },
                        )
                    }
                    MainScreenState.SetupMasterPassword -> {
                        MasterPasswordSetupScreen(
                                userEmail = user?.email,
                                canUseBiometrics = viewModel.canUseBiometrics(),
                                isBusy = isBusy,
                                errorMessage = errorMessage,
                                onCreateVault = { password, confirm, enableBiometrics ->
                                    viewModel.createMasterPassword(
                                            activity = this,
                                            password = password,
                                            confirmPassword = confirm,
                                            enableBiometricQuickUnlock = enableBiometrics,
                                    )
                                },
                                onSignOut = { viewModel.signOut() },
                        )
                    }
                    MainScreenState.UnlockVault -> {
                        MasterPasswordUnlockScreen(
                                userEmail = user?.email,
                                hasBiometricsEnrolled = viewModel.hasBiometricKeyEnrolled(),
                                canUseBiometrics = viewModel.canUseBiometrics(),
                                isBusy = isBusy,
                                errorMessage = errorMessage,
                                statusMessage = statusMessage,
                                onUnlockWithPassword = { password, enrollBiometrics ->
                                    viewModel.unlockWithMasterPassword(
                                            activity = this,
                                            password = password,
                                            enrollBiometricsOnSuccess = enrollBiometrics,
                                    )
                                },
                                onUnlockWithBiometrics = { viewModel.triggerBiometricUnlock(this) },
                                onSignOut = { viewModel.signOut() },
                        )
                    }
                    MainScreenState.VaultUnlocked -> {
                        VaultHomeScreen(
                                activeTab = activeTab,
                                searchQuery = searchQuery,
                                items = filteredItems,
                                isFromCache = isFromCache,
                                hasPendingWrites = hasPendingWrites,
                                errorMessage = errorMessage,
                                statusMessage = statusMessage,
                                onSelectTab = viewModel::selectTab,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSavePassword = viewModel::savePasswordItem,
                                onSaveNote = viewModel::saveNoteItem,
                                onDeleteItem = viewModel::deleteItem,
                                onLockVault = viewModel::lockVault,
                                onSignOut = viewModel::signOut,
                                onClearMessages = viewModel::clearMessages,
                        )
                    }
                }
            }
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
