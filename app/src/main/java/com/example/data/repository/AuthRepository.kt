package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.core.model.PrivateUserInfo
import com.example.core.model.SubscriptionTier
import com.example.core.model.UserProfile
import com.example.core.util.OperationType
import com.example.core.util.handleFirestoreError
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun currentUser(): FirebaseUser? = auth.currentUser

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    @Suppress("DEPRECATION")
    fun getAppSigningSha1(context: Context): String? {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: return null
                if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures
            }
            val cert = signatures?.firstOrNull() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(cert.toByteArray())
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ): kotlinx.coroutines.Job? {
        if (auth.currentUser != null) {
            onAuthSuccess()
            return null
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return null
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return null
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    ensureUserProfile(preferredLanguage = "ar")
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        preferredLanguage: String,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: (String?) -> Unit = {}
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("Unable to launch Google Sign-In without an Activity context")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    ensureUserProfile(preferredLanguage = preferredLanguage)
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
                val msg = e.message?.trim().orEmpty()
                val sha1 = getAppSigningSha1(context)
                val isConfigCancel = msg.contains("16") ||
                    msg.contains("10") ||
                    msg.contains("28444") ||
                    msg.contains("developer", ignoreCase = true) ||
                    msg.contains("credential", ignoreCase = true) ||
                    msg.contains("whitelist", ignoreCase = true) ||
                    msg.contains("mismatch", ignoreCase = true) ||
                    msg.contains("failed", ignoreCase = true)
                val hint = if (isConfigCancel) {
                    buildString {
                        append(msg)
                        if (!sha1.isNullOrBlank()) append("\nAPK SHA-1: $sha1")
                    }
                } else {
                    null
                }
                onAuthCancelled(hint)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                val sha1 = getAppSigningSha1(context)
                val baseMsg = e.localizedMessage ?: "Sign in failed"
                val fullMsg = if (!sha1.isNullOrBlank()) "$baseMsg\nAPK SHA-1: $sha1" else baseMsg
                onAuthError(fullMsg)
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    auth.signOut()
                    onSignOutComplete()
                }
            }
        }
    }

    suspend fun ensureUserProfile(preferredLanguage: String = "ar"): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val userRef = db.collection("users").document(uid)
        val privateRef = userRef.collection("private").document("info")

        return try {
            val existing = userRef.get().await()
            if (!existing.exists()) {
                val profile = UserProfile(
                    userId = uid,
                    displayName = (user.displayName ?: user.email?.substringBefore("@") ?: "Juthoori Member").take(120),
                    photoUrl = user.photoUrl?.toString(),
                    preferredLanguage = if (preferredLanguage == "en") "en" else "ar",
                    themeMode = "system",
                    subscriptionTier = SubscriptionTier.FREE.name,
                    notificationsEnabled = true,
                    eventRemindersEnabled = true
                )
                userRef.set(profile.toCreateMap()).await()
            }
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                val info = PrivateUserInfo(
                    userId = uid,
                    email = user.email,
                    phone = user.phoneNumber,
                    country = null,
                    privacyHideBirthDates = false,
                    privacyHideLocations = false,
                    privacyProtectChildren = true
                )
                privateRef.set(info.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$uid")
                }
                throw error
            }

    fun observePrivateInfo(uid: String): Flow<PrivateUserInfo?> =
        db.collection("users").document(uid).collection("private").document("info")
            .snapshots()
            .map { snap -> snap.toObject(PrivateUserInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$uid/private/info")
                }
                throw error
            }

    suspend fun updateUserProfile(
        displayName: String? = null,
        photoUrl: String? = null,
        preferredLanguage: String? = null,
        themeMode: String? = null,
        subscriptionTier: String? = null,
        notificationsEnabled: Boolean? = null,
        eventRemindersEnabled: Boolean? = null
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid)
        return try {
            val updates = buildMap<String, Any> {
                displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { put("displayName", it.take(120)) }
                photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(150000)) }
                preferredLanguage?.takeIf { it in listOf("ar", "en") }?.let { put("preferredLanguage", it) }
                themeMode?.takeIf { it in listOf("system", "light", "dark") }?.let { put("themeMode", it) }
                subscriptionTier?.let { put("subscriptionTier", SubscriptionTier.safe(it).name) }
                notificationsEnabled?.let { put("notificationsEnabled", it) }
                eventRemindersEnabled?.let { put("eventRemindersEnabled", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivateInfo(
        phone: String? = null,
        country: String? = null,
        hideBirthDates: Boolean? = null,
        hideLocations: Boolean? = null,
        protectChildren: Boolean? = null
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("private").document("info")
        return try {
            val updates = buildMap<String, Any> {
                phone?.trim()?.let { if (it.isNotEmpty()) put("phone", it.take(40)) }
                country?.trim()?.let { if (it.isNotEmpty()) put("country", it.take(100)) }
                hideBirthDates?.let { put("privacyHideBirthDates", it) }
                hideLocations?.let { put("privacyHideLocations", it) }
                protectChildren?.let { put("privacyProtectChildren", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountData(credentialManager: CredentialManager): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        return try {
            db.collection("users").document(uid).collection("private").document("info").delete().await()
            db.collection("users").document(uid).delete().await()
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (_: Exception) {
                }
                try {
                    user.delete().await()
                } catch (_: Exception) {
                    auth.signOut()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }
}
