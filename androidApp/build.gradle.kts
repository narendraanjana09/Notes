import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.googleServices)
    alias(libs.plugins.crashlytics)
}

// The version is shared with the iPhone app.
val appVersion = Properties().apply { rootProject.file("Version.xcconfig").inputStream().use { load(it) } }

android {
    namespace = "com.nsa.notes"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.nsa.notes"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersion.getProperty("CURRENT_PROJECT_VERSION").trim().toInt()
        versionName = appVersion.getProperty("MARKETING_VERSION").trim()
    }
    // Upload key lives outside the repo; its path and passwords come from ~/.gradle/gradle.properties.
    signingConfigs {
        val storePath = providers.gradleProperty("NOTES_UPLOAD_STORE_FILE").orNull
        if (storePath != null) create("upload") {
            storeFile = file(storePath)
            storePassword = providers.gradleProperty("NOTES_UPLOAD_STORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("NOTES_UPLOAD_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("NOTES_UPLOAD_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        release {
            // R8 + resource shrinking: smaller download, faster class loading and startup.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
            signingConfigs.findByName("upload")?.let { signingConfig = it }
        }
        // Small, shrunk build for Firebase App Distribution tests. Signed with the debug key so it installs over the debug-signed old app.
        create("beta") {
            initWith(getByName("release"))
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    // Installs the baseline profile (src/main/baseline-prof.txt + Compose's own) so the first launch is already AOT-compiled.
    implementation(libs.androidx.profileinstaller)
    // Reports slow/frozen frames, which are logged to Crashlytics and shown in Perfetto traces.
    implementation(libs.androidx.jankstats)
}
