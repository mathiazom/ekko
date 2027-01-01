import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.kotlin.serialization)
}

// The address of a development server for debug builds, from the uncommitted local.properties:
//   ekko.serverAddress=http://10.0.2.2:8090
// Release builds start with none; the app asks for it. See
// docs/architecture.md#the-server-address-is-entered-in-the-app
val debugServerAddress = providers.fileContents(
    rootProject.layout.projectDirectory.file("local.properties")
)
    .asText
    .orElse("")
    .map { text ->
        Properties().apply { load(text.reader()) }.getProperty("ekko.serverAddress", "")
    }

val proxyProperties = listOf(
    "http.proxyHost",
    "http.proxyPort",
    "https.proxyHost",
    "https.proxyPort",
    "http.nonProxyHosts"
)

// MigrationTest reads the exported schemas as assets, and Robolectric only sees the assets of
// the build variant under test, so debug APKs carry them too. They are copied first: merging
// straight from schemas/ fails with "Duplicate resources" on the build after a new version.
// The build that first writes a new schema can miss it in MigrationTest; run the tests again.
abstract class CopySchemaAssets : DefaultTask() {
    @get:InputDirectory
    abstract val schemas: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        files.sync {
            from(schemas)
            into(output)
        }
    }
}

androidComponents {
    onVariants(selector().withName("debug")) { variant ->
        val copySchemaAssets = tasks.register<CopySchemaAssets>("copySchemaAssets") {
            dependsOn("copyRoomSchemas")
            schemas.set(layout.projectDirectory.dir("schemas"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(
            copySchemaAssets,
            CopySchemaAssets::output
        )
    }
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
        debug {
            buildConfigField("String", "DEFAULT_SERVER_ADDRESS", "\"${debugServerAddress.get()}\"")
        }
        release {
            buildConfigField("String", "DEFAULT_SERVER_ADDRESS", "\"\"")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Robolectric downloads Android jars from Maven when tests run. The forked
                // test JVM doesn't inherit Gradle's proxy settings (the sandbox needs them).
                proxyProperties.forEach { name ->
                    System.getProperty(name)?.let { test.systemProperty(name, it) }
                }
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.media3.test.utils)
    testImplementation(libs.androidx.media3.test.utils.robolectric)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
