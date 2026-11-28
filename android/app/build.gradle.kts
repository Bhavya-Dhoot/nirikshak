plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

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
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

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
}
