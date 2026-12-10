package com.aitestdevelop.todong.auth

import android.annotation.SuppressLint
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Account(val uid: String, val email: String?, val name: String?, val photoUrl: String?)

/**
 * Google sign-in via Credential Manager + Firebase Auth.
 * Everything is a no-op until app/google-services.json is added (see plan §12).
 */
class AuthManager(private val appContext: Context) {

    val isConfigured: Boolean
        get() = FirebaseApp.getApps(appContext).isNotEmpty()

    private val auth: FirebaseAuth? get() = if (isConfigured) FirebaseAuth.getInstance() else null

    val currentAccount: Account?
        get() = auth?.currentUser?.let { Account(it.uid, it.email, it.displayName, it.photoUrl?.toString()) }

    val account: Flow<Account?>
        get() {
            val a = auth ?: return flowOf(null)
            return callbackFlow {
                val l = FirebaseAuth.AuthStateListener { fa ->
                    trySend(fa.currentUser?.let { Account(it.uid, it.email, it.displayName, it.photoUrl?.toString()) })
                }
                a.addAuthStateListener(l)
                awaitClose { a.removeAuthStateListener(l) }
            }
        }

    @SuppressLint("DiscouragedApi")
    private fun webClientId(): String? {
        val id = appContext.resources.getIdentifier("default_web_client_id", "string", appContext.packageName)
        return if (id == 0) null else appContext.getString(id)
    }

    /** [activityContext] must be an Activity so the account picker can be shown. */
    suspend fun signIn(activityContext: Context): Result<Account> = runCatching {
        val fa = auth ?: error("Cloud sync isn't set up yet (missing google-services.json)")
        val clientId = webClientId() ?: error("Missing default_web_client_id. Enable Google sign-in in Firebase")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val result = CredentialManager.create(activityContext).getCredential(activityContext, request)
        val cred = result.credential
        require(cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected credential type"
        }
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        fa.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        currentAccount ?: error("Sign-in failed")
    }

    suspend fun signOut() {
        auth?.signOut()
        runCatching { CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest()) }
    }
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { t ->
        val e = t.exception
        if (e != null) cont.resumeWithException(e)
        else if (t.isCanceled) cont.cancel()
        else @Suppress("UNCHECKED_CAST") cont.resume(t.result as T)
    }
}
