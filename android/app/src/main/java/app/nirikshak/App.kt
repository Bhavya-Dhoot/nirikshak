package app.nirikshak

import android.app.Application
import app.nirikshak.data.AppGraph
import app.nirikshak.data.AppGraphProvider
import app.nirikshak.data.FirebaseAppGraph

class NirikshakApp : Application(), AppGraphProvider {
    override lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        installAppCheck(this) // before any other Firebase SDK is used
        graph = FirebaseAppGraph(this)
    }
}
