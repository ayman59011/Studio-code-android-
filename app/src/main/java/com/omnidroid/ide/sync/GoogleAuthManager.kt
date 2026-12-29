package com.omnidroid.ide.sync

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Observes Firebase Auth state reactively for Compose Auth Gating.
 */
fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Google Sign-In authentication helper powered exclusively by Jetpack Credential Manager
 * (`GetSignInWithGoogleOption` and `GetGoogleIdOption`) + Firebase Auth.
 */
object GoogleAuthManager {

    private const val TAG = "GoogleAuthManager"

    suspend fun signInWithGoogle(
        activity: Activity,
        autoOnly: Boolean = false
    ): Result<FirebaseUser> {
        val credentialManager = CredentialManager.create(activity)
        val webClientResId = activity.resources.getIdentifier(
            "default_web_client_id",
            "string",
            activity.packageName
        )
        if (webClientResId == 0) {
            return Result.failure(
                IllegalStateException("Google Sign-In is not configured (missing google-services.json / default_web_client_id).")
            )
        }
        val serverClientId = activity.getString(webClientResId)

        val request = if (autoOnly) {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(true)
                .build()
            GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
        } else {
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId)
                .build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
        }

        return try {
            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = result.credential
            if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
                val user = authResult.user
                    ?: return Result.failure(IllegalStateException("فشل تسجيل الدخول: لم يُرجع Firebase مستخدماً."))
                IdeLogBus.log(
                    LogLevel.INFO,
                    "GoogleAuth",
                    "Authenticated session active for ${user.email ?: user.uid}"
                )
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("نوع بيانات اعتماد غير مدعوم: ${credential.type}"))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(Exception("تم إلغاء تسجيل الدخول من قبل المستخدم."))
        } catch (e: NoCredentialException) {
            Result.failure(Exception("لا توجد حسابات Google مسجلة في الجهاز أو يلزم إضافة حساب Google."))
        } catch (e: Exception) {
            Log.e(TAG, "Google sign-in failed", e)
            IdeLogBus.log(LogLevel.ERROR, "GoogleAuth", "Sign-in error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun signOut(context: Context) {
        runCatching {
            Firebase.auth.signOut()
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            IdeLogBus.log(LogLevel.INFO, "GoogleAuth", "Signed out from Google & Firebase Auth")
        }
    }
}
