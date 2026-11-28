package app.nirikshak.ui

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException

sealed interface GoogleResult {
    data class Token(val idToken: String) : GoogleResult
    data object Cancelled : GoogleResult
    data class Failed(val message: String) : GoogleResult
}

/** Asks Credential Manager for a Google ID token (shows the account chooser). The token is then passed to AppGraph. */
suspend fun requestGoogleIdToken(activity: Activity, serverClientId: String): GoogleResult {
    val option = GetGoogleIdOption.Builder()
        .setServerClientId(serverClientId)
        .setFilterByAuthorizedAccounts(false)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val cred = CredentialManager.create(activity).getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleResult.Token(GoogleIdTokenCredential.createFrom(cred.data).idToken)
        } else GoogleResult.Failed("Google sign-in returned an unexpected result.")
    } catch (e: GetCredentialCancellationException) {
        GoogleResult.Cancelled
    } catch (e: NoCredentialException) {
        GoogleResult.Failed("No Google account on this device. Add one in Settings, or use email or phone.")
    } catch (e: GetCredentialException) {
        GoogleResult.Failed("Google sign-in failed. Try again, or use email or phone.")
    } catch (e: GoogleIdTokenParsingException) {
        GoogleResult.Failed("Google sign-in returned an invalid token.")
    } catch (e: CancellationException) {
        throw e
    }
}
