plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.spotless)
}

// The Foldyard box and Android Studio share this folder. Keep their build output apart.
// See docs/architecture.md#separate-build-directories-for-the-sandbox
if (System.getenv("IS_SANDBOX") == "1") {
    allprojects {
        layout.buildDirectory.set(
            rootDir.resolve(".sandbox/build/${path.removePrefix(":").replace(':', '/')}")
        )
    }
}

spotless {
    kotlin {
        target("app/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
