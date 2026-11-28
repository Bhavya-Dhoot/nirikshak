package app.nirikshak.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** Anonymous auth + invite-code join. orgId / role are remembered locally so the app starts offline. */
class AuthRepo(context: Context) {
    private val auth: FirebaseAuth = Firebase.auth
    private val db: FirebaseFirestore = Firebase.firestore
    private val prefs = context.getSharedPreferences("nirikshak", Context.MODE_PRIVATE)

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Restores the saved session. Does not need the network. */
    fun restore() {
        val uid = prefs.getString(K_UID, null)
        val org = prefs.getString(K_ORG, null)
        val role = prefs.getString(K_ROLE, null)
        val current = auth.currentUser?.uid
        _session.value = if (uid != null && org != null && role != null && (current == null || current == uid)) {
            Session(uid, org, role)
        } else null
        _loading.value = false
    }

    /** Best-effort anonymous sign-in; returns null when it cannot be done (offline first run). */
    suspend fun ensureSignedIn(): String? {
        auth.currentUser?.let { return it.uid }
        return try {
            auth.signInAnonymously().await().user?.uid
        } catch (e: Exception) {
            Log.w(TAG, "anonymous sign-in failed: ${e.message}")
            null
        }
    }

    suspend fun join(inviteCode: String): Session {
        val code = inviteCode.trim().uppercase()
        require(code.isNotEmpty()) { "Enter an invite code." }
        val uid = ensureSignedIn() ?: throw OfflineException("Joining needs a network connection once.")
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
