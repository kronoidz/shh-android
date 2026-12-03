package com.kronoidz.shh

import android.app.Application
import com.google.firebase.FirebaseApp
import com.kronoidz.shh.auth.GoogleAuthManager
import com.kronoidz.shh.crypto.BiometricKeystoreManager
import com.kronoidz.shh.data.VaultRepository
import com.kronoidz.shh.data.VaultSessionManager

class ShhApplication : Application() {

    lateinit var repository: VaultRepository
        private set

    lateinit var sessionManager: VaultSessionManager
        private set

    lateinit var googleAuthManager: GoogleAuthManager
        private set

    lateinit var biometricKeystoreManager: BiometricKeystoreManager
        private set

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        VaultRepository.configureOfflineCache()

        repository = VaultRepository()
        sessionManager = VaultSessionManager(repository)
        googleAuthManager = GoogleAuthManager(this)
        biometricKeystoreManager = BiometricKeystoreManager(this)
    }
}
