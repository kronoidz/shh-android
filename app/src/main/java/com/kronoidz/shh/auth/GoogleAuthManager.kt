package com.kronoidz.shh.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.kronoidz.shh.R
import kotlinx.coroutines.tasks.await

class GoogleAuthManager(
        private val context: Context,
        private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    private val credentialManager = CredentialManager.create(context)

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        return runCatching {
            val webClientId = context.getString(R.string.default_web_client_id)
            require(!webClientId.startsWith("REPLACE_WITH_YOUR")) {
                context.getString(R.string.error_firebase_not_configured)
            }

            val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()

            val result =
                    credentialManager.getCredential(
                            context = activityContext,
                            request = request,
                    )

            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(result.credential.data)
            val firebaseCredential =
                    GoogleAuthProvider.getCredential(
                            googleIdTokenCredential.idToken,
                            null,
                    )

            val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
            authResult.user ?: error(context.getString(R.string.error_firebase_no_user))
        }
                .recoverCatching { throwable ->
                    Log.e(TAG, "Google Sign-In failed", throwable)
                    when (throwable) {
                        is GetCredentialCancellationException -> {
                            val detail =
                                    throwable.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                            throw IllegalStateException(
                                    detail?.let {
                                        context.getString(
                                                R.string.error_google_signin_cancelled_detail,
                                                it,
                                        )
                                    }
                                            ?: context.getString(
                                                    R.string.error_google_signin_cancelled
                                            ),
                                    throwable,
                            )
                        }
                        is GetCredentialException ->
                                throw IllegalStateException(
                                        throwable.errorMessage?.toString()
                                                ?: context.getString(
                                                        R.string.error_google_signin_failed_detail,
                                                        throwable::class.java.simpleName,
                                                ),
                                        throwable,
                                )
                        else -> throw throwable
                    }
                }
    }

    suspend fun signOut() {
        firebaseAuth.signOut()
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
    }

    companion object {
        private const val TAG = "GoogleAuthManager"
    }
}
