import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    // data layer
    alias(libs.plugins.google.services)
    alias(libs.plugins.ksp)
}

// data layer: App Check debug token from local.properties (never committed)
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val appCheckDebugToken: String = localProps.getProperty("appcheck.debugToken", "")

val seedAssetsDir = layout.buildDirectory.dir("generated/seedAssets")

val copySeedAssets by tasks.registering(Copy::class) {
    into(seedAssetsDir.map { it.dir("seed") })
    from("../../seed/labels") { include("*.png"); into("labels") }
    from("../../seed") { include("label_manifest.json", "skus.json", "batches.json") }
}

android {
    namespace = "app.nirikshak"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.nirikshak"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
    }

    // data layer: the debug token is compiled into debug builds only. The App Check debug AAR reads the string resource
    // firebase_app_check_debug_token (debuggable builds only) as its secret, so no runtime pre-seeding is needed.
    buildTypes {
        debug {
            buildConfigField("String", "APPCHECK_DEBUG_TOKEN", "\"${appCheckDebugToken}\"")
            if (appCheckDebugToken.isNotEmpty()) resValue("string", "firebase_app_check_debug_token", appCheckDebugToken)
        }
        release {
            buildConfigField("String", "APPCHECK_DEBUG_TOKEN", "\"\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true; buildConfig = true; resValues = true }

    sourceSets["main"].assets.directories.addAll(
        listOf("../../shared", seedAssetsDir.get().asFile.absolutePath)
    )

    testOptions {
        unitTests.all {
            it.systemProperty(
                "nirikshak.vectors",
                file("../../shared/test_vectors.json").canonicalPath
            )
            it.testLogging { showStandardStreams = true }
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// Generated seed assets must exist before any task that packages assets.
tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("Assets")) dependsOn(copySeedAssets)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    // --- UI agent additions ---
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    // --- end UI agent additions ---

    // --- data layer: Firebase AI Logic hybrid, Firestore, Auth, Remote Config, App Check ---
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.ai.ondevice)
    ksp(libs.firebase.ai.ksp)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.config)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.mlkit.genai.common)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.kotlinx.coroutines.play.services)
    // --- end data layer ---

    // --- auth sign-in: Google Sign-In via Credential Manager ---
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    // --- end auth sign-in ---
}
