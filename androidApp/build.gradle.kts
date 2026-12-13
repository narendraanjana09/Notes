plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.googleServices)
    alias(libs.plugins.crashlytics)
}

android {
    namespace = "com.nsa.notes"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.nsa.notes"
        minSdk = 24
        targetSdk = 36
        versionCode = 8
        versionName = "2.0.0"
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
            isMinifyEnabled = false
            signingConfigs.findByName("upload")?.let { signingConfig = it }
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
}
