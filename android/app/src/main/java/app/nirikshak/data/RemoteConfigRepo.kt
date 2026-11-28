package app.nirikshak.data

import android.util.Log
import app.nirikshak.ai.RoutingConfig
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class RemoteConfigRepo(debug: Boolean) {
    private val rc: FirebaseRemoteConfig = Firebase.remoteConfig
    private val _config = MutableStateFlow(RoutingConfig()) // defaults until setDefaultsAsync lands
    val config: StateFlow<RoutingConfig> = _config.asStateFlow()

    init {
        rc.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = if (debug) 0 else 300 })
        rc.setDefaultsAsync(DEFAULTS).addOnCompleteListener { _config.value = read() }
        rc.addOnConfigUpdateListener(object : ConfigUpdateListener {
            override fun onUpdate(configUpdate: ConfigUpdate) {
                rc.activate().addOnCompleteListener { _config.value = read() }
            }

            override fun onError(error: FirebaseRemoteConfigException) {
                Log.w(TAG, "config update listener: ${error.message}")
            }
        })
    }

    /** Fetch and activate; failure (offline) keeps the last activated values or the defaults. */
    suspend fun refresh() {
        try {
            withTimeoutOrNull(10_000) { rc.fetchAndActivate().await() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetch failed: ${e.message}")
        }
        _config.value = read()
    }

    private fun read(): RoutingConfig = RoutingConfig(
        cloudModelName = rc.getString("cloud_model_name").ifBlank { DEFAULT.cloudModelName },
        cloudLiteModelName = rc.getString("cloud_lite_model_name").ifBlank { DEFAULT.cloudLiteModelName },
        ondeviceModelCategory = rc.getString("ondevice_model_category").ifBlank { DEFAULT.ondeviceModelCategory },
        ondeviceConfThreshold = rc.getDouble("ondevice_conf_threshold"),
        criticalAlwaysCloud = rc.getBoolean("critical_always_cloud"),
        secondOpinionSendImage = rc.getBoolean("second_opinion_send_image"),
        maxOndeviceTokensAndroid = rc.getLong("max_ondevice_tokens_android").toInt(),
        maxOndeviceTokensWeb = rc.getLong("max_ondevice_tokens_web").toInt(),
        capaTriggerFailCount = rc.getLong("capa_trigger_fail_count").toInt(),
        defectTaxonomyVersion = rc.getString("defect_taxonomy_version").ifBlank { DEFAULT.defectTaxonomyVersion },
        promptT1Version = rc.getString("prompt_t1_version").ifBlank { DEFAULT.promptT1Version },
    )

    companion object {
        private const val TAG = "RemoteConfigRepo"
        private val DEFAULT = RoutingConfig()

        /** Equal to firebase/remoteconfig.template.json (RoutingConfig's constructor defaults are the same values). */
        val DEFAULTS: Map<String, Any> = mapOf(
            "cloud_model_name" to DEFAULT.cloudModelName,
            "cloud_lite_model_name" to DEFAULT.cloudLiteModelName,
            "ondevice_model_category" to DEFAULT.ondeviceModelCategory,
            "ondevice_conf_threshold" to DEFAULT.ondeviceConfThreshold,
            "critical_always_cloud" to DEFAULT.criticalAlwaysCloud,
            "second_opinion_send_image" to DEFAULT.secondOpinionSendImage,
            "max_ondevice_tokens_android" to DEFAULT.maxOndeviceTokensAndroid.toLong(),
            "max_ondevice_tokens_web" to DEFAULT.maxOndeviceTokensWeb.toLong(),
            "capa_trigger_fail_count" to DEFAULT.capaTriggerFailCount.toLong(),
            "defect_taxonomy_version" to DEFAULT.defectTaxonomyVersion,
            "prompt_t1_version" to DEFAULT.promptT1Version,
        )
    }
}
