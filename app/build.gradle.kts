plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization) // 7A: the API's JSON
}

// 7B: Firebase Cloud Messaging reads app/google-services.json (Firebase
// project "RoamReady", Android app co.bitfuse.roamready). It is NOT committed
// (.gitignore). Without the file the plugin is skipped: the app builds and
// runs, and push stays off (PushRegistrar checks that Firebase is configured),
// so CI and other machines build too.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

android {
    namespace = "co.bitfuse.roamready"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "co.bitfuse.roamready"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.2.0" // 7B: shared trips, planning, near me, push

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The RoamReady API (7A). The emulator reaches the Mac as 10.0.2.2.
        // A phone: -ProamreadyApiBaseUrl=http://192.168.x.x:8010/api/v1/
        // (or `adb reverse tcp:8010 tcp:8010` and http://127.0.0.1:8010/api/v1/).
        // The Docker stack (Phase 8) is behind nginx: http://10.0.2.2:8090/api/v1/
        val apiBaseUrl = providers.gradleProperty("roamreadyApiBaseUrl")
            .getOrElse("http://10.0.2.2:8010/api/v1/")
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        // 7A: java.time (Instant, ISO-8601) on minSdk 24.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true // 7A: API_BASE_URL
    }
}

// 7A: MigrationTest reads the exported schemas (app/schemas/) as test assets,
// and the device tests' fake server answers with the API answers recorded
// for ApiContractTest (src/test/resources/contract/*.json).
android.sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
android.sourceSets.getByName("androidTest").assets.srcDir("$projectDir/src/test/resources")

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.hilt.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.compose)
    // 7A: the API, the background sync
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.androidx.work.runtime.ktx)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    // 7B: push (trip changes, trip reminders)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.kotlinx.coroutines.play.services) // Task.await()
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.okhttp.mockwebserver)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
