package app.nirikshak.data

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Firebase Auth (anonymous, email, Google, phone) + invite-code join. orgId / role are remembered locally so the app starts offline. */
class AuthRepo(context: Context) {
    private val auth: FirebaseAuth = Firebase.auth
    private val db: FirebaseFirestore = Firebase.firestore
    private val prefs = context.getSharedPreferences("nirikshak", Context.MODE_PRIVATE)

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _authUser = MutableStateFlow(auth.currentUser?.toAuthUser())
    val authUser: StateFlow<AuthUser?> = _authUser.asStateFlow()
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    init {
        auth.addAuthStateListener { a ->
            val u = a.currentUser
            _authUser.value = u?.toAuthUser()
            // A saved session belongs to one account; drop it when that account is gone or replaced.
            val s = _session.value
            if (s != null && u?.uid != s.uid) clearSession()
        }
    }

    /** Restores the saved session. Does not need the network. */
    fun restore() {
        val uid = prefs.getString(K_UID, null)
        val org = prefs.getString(K_ORG, null)
        val role = prefs.getString(K_ROLE, null)
        val current = auth.currentUser?.uid
        _session.value = if (uid != null && org != null && role != null && current == uid) Session(uid, org, role) else null
        _loading.value = false
    }

    private fun clearSession() {
        prefs.edit().remove(K_UID).remove(K_ORG).remove(K_ROLE).apply()
        _session.value = null
    }

    private fun FirebaseUser.toAuthUser() = AuthUser(
        uid = uid, isAnonymous = isAnonymous, displayName = displayName?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() }, phoneNumber = phoneNumber?.takeIf { it.isNotBlank() },
        providers = providerData.map { it.providerId }.filter { it != "firebase" },
    )

    private fun fail(e: Throwable): Nothing {
        if (e is CancellationException) throw e
        val code = when (e) {
            is FirebaseNetworkException -> AuthErrors.NETWORK
            is FirebaseTooManyRequestsException -> "ERROR_TOO_MANY_REQUESTS"
            is FirebaseAuthException -> e.errorCode
            else -> null
        }
        Log.w(TAG, "auth failed: ${e.javaClass.simpleName} $code ${e.message}")
        throw AuthException(AuthErrors.message(code), e)
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = try { block() } catch (e: Exception) { fail(e) }

    suspend fun signInAnonymously() { guarded { auth.signInAnonymously().await() } }
    suspend fun signInWithEmail(email: String, password: String) {
        guarded { auth.signInWithEmailAndPassword(email.trim(), password).await() }
    }
    suspend fun createAccountWithEmail(email: String, password: String) {
        guarded { auth.createUserWithEmailAndPassword(email.trim(), password).await() }
    }
    suspend fun sendPasswordReset(email: String) { guarded { auth.sendPasswordResetEmail(email.trim()).await() } }
    suspend fun signInWithGoogleIdToken(idToken: String) {
        guarded { auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await() }
    }
    suspend fun confirmPhoneCode(verificationId: String, code: String) {
        guarded { auth.signInWithCredential(PhoneAuthProvider.getCredential(verificationId, code.trim())).await() }
    }

    suspend fun startPhoneSignIn(phoneE164: String, activity: Activity): PhoneStep = try {
        suspendCancellableCoroutine { cont ->
            val cb = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(c: PhoneAuthCredential) {
                    // Instant verification or SMS auto-retrieval. Resumes only once; later callbacks are ignored.
                    auth.signInWithCredential(c).addOnCompleteListener { t ->
                        if (!cont.isActive) return@addOnCompleteListener
                        if (t.isSuccessful) cont.resume(PhoneStep.Verified)
                        else cont.resumeWithException(t.exception ?: IllegalStateException("phone sign-in failed"))
                    }
                }
                override fun onVerificationFailed(e: FirebaseException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }
                override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                    resendToken = token
                    if (cont.isActive) cont.resume(PhoneStep.CodeSent(id))
                }
            }
            val b = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phoneE164).setTimeout(60L, TimeUnit.SECONDS).setActivity(activity).setCallbacks(cb)
            resendToken?.let { b.setForceResendingToken(it) }
            PhoneAuthProvider.verifyPhoneNumber(b.build())
        }
    } catch (e: Exception) { fail(e) }

    fun signOut() {
        auth.signOut()
        clearSession()
    }

    suspend fun join(inviteCode: String): Session {
        val code = inviteCode.trim().uppercase()
        require(code.isNotEmpty()) { "Enter an invite code." }
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Sign in first.")
        val invite = try {
            db.collection("invites").document(code).get().await()
        } catch (e: FirebaseFirestoreException) {
            throw IllegalArgumentException("Invite code not accepted.", e)
        }
        if (!invite.exists()) throw IllegalArgumentException("Invite code not found.")
        val orgId = invite.getString("orgId") ?: throw IllegalArgumentException("Invite code is incomplete.")
        val role = invite.getString("role") ?: "inspector"
        val member = db.collection("orgs").document(orgId).collection("members").document(uid)
        val finalRole = try {
            member.set(mapOf("role" to role, "inviteCode" to code, "joinedAt" to FieldValue.serverTimestamp())).await()
            role
        } catch (e: FirebaseFirestoreException) {
            // Already a member (the doc cannot be re-created): read the stored role instead.
            val existing = member.get().await()
            if (!existing.exists()) throw e
            existing.getString("role") ?: role
        }
        val s = Session(uid, orgId, finalRole)
        prefs.edit().putString(K_UID, uid).putString(K_ORG, orgId).putString(K_ROLE, finalRole).apply()
        _session.value = s
        return s
    }

    private companion object {
        const val TAG = "AuthRepo"
        const val K_UID = "uid"
        const val K_ORG = "orgId"
        const val K_ROLE = "role"
    }
}
