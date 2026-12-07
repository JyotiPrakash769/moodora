import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing comes from android/keystore.properties, which is never committed (see docs/deploy.md):
//   storeFile=/absolute/path/to/moodora-release.jks
//   storePassword=…
//   keyAlias=moodora
//   keyPassword=…
val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

// The API address built into the app. The emulator reaches the laptop at 10.0.2.2; a release for real phones
// must use the public https address:  ./gradlew assembleRelease -PmoodoraApi=https://api.example.com/
val apiBase = (project.findProperty("moodoraApi") as String?) ?: "http://10.0.2.2:8080/"
// Optional: the website's app-config.json, where the app looks up the API's current address at startup, so the
// API can move (e.g. a quick tunnel's new address) without a new APK:  -PmoodoraConfig=https://<site>/app-config.json
val apiConfig = (project.findProperty("moodoraConfig") as String?) ?: ""

android {
    namespace = "app.moodora.android"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.moodora"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.0"
        buildConfigField("String", "API_BASE", "\"$apiBase\"")
        buildConfigField("String", "API_CONFIG", "\"$apiConfig\"")
    }

    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.datastore.preferences)
}

// A release build must not talk to the backend over plain http, except the emulator's own address for testing.
gradle.taskGraph.whenReady {
    val releasing = allTasks.any { it.project == project && it.name.contains("Release") }
    if (releasing && !apiBase.startsWith("https://") && !apiBase.startsWith("http://10.0.2.2")) {
        throw GradleException("Release builds need -PmoodoraApi=https://…  (got $apiBase)")
    }
    if (releasing && apiConfig.isNotEmpty() && !apiConfig.startsWith("https://")) {
        throw GradleException("-PmoodoraConfig must be an https:// address (got $apiConfig)")
    }
}
