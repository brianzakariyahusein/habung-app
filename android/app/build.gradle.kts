plugins {
    id("com.android.application")
}

// Default backend URL baked into the APK. Override without editing code via
// `-PhabungApiBaseUrl=https://<project>.vercel.app/v1`, `HABUNG_API_BASE_URL`,
// or uncomment `habungApiBaseUrl` in android/gradle.properties. Users can still
// override it at runtime with the URL button in the app.
val habungApiBaseUrl: String = (project.findProperty("habungApiBaseUrl") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: System.getenv("HABUNG_API_BASE_URL")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "http://10.0.2.2:3000/v1"

android {
    namespace = "id.habung.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.habung.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        val escapedBaseUrl = habungApiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "API_BASE_URL", "\"$escapedBaseUrl\"")
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            manifestPlaceholders["usesCleartextTraffic"] = "false"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
}
