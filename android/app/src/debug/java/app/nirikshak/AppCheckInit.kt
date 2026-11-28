package app.nirikshak

import android.app.Application
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize

/**
 * Debug builds: App Check debug provider. When local.properties has appcheck.debugToken, the build injects it as the
 * string resource firebase_app_check_debug_token, which the provider uses instead of generating a random secret.
 */
internal fun installAppCheck(app: Application) {
    Firebase.initialize(app)
    Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    if (BuildConfig.APPCHECK_DEBUG_TOKEN.isEmpty()) {
        Log.i("AppCheck", "No appcheck.debugToken configured: find 'Enter this debug secret' in logcat and register it.")
    }
}
