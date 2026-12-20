plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "no.oterbust.ekko"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "no.oterbust.ekko"
        minSdk = 35
        targetSdk = 37
        // The release workflow sets these; local builds keep the defaults.
        versionCode = System.getenv("EKKO_VERSION_CODE")?.toInt() ?: 1
        versionName = System.getenv("EKKO_VERSION_NAME") ?: "0.1.0"
    }

    signingConfigs {
        // Only present in the release workflow, which decodes the keystore from a secret.
        System.getenv("EKKO_KEYSTORE_PATH")?.let { keystorePath ->
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("EKKO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("EKKO_KEY_ALIAS")
                keyPassword = System.getenv("EKKO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.activity.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}
