plugins {
    id("com.android.application")
}

android {
    namespace = "id.habung.extracttest"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.habung.extracttest"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1-test"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-auth:22.0.0")
}