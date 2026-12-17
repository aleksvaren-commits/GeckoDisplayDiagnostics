plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.geckotouch.displaydiag"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.geckotouch.displaydiag"
        minSdk = 29
        targetSdk = 34
        versionCode = 5
        versionName = "0.2.4"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
