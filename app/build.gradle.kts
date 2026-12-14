import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.shabbatsilent"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.shabbatsilent"
        // Android 12: needed for the exact-alarm permission check (canScheduleExactAlarms).
        minSdk = 31
        targetSdk = 37
        versionCode = 26
        versionName = "1.0.0"
    }

    // Release signing with the upload key. The key and its passwords are never in the repo:
    // they come from keystore.properties (gitignored) or, in CI, environment variables.
    // Without them a release build is left unsigned.
    val keystoreProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
    }
    fun secret(name: String, env: String): String? = keystoreProps.getProperty(name) ?: System.getenv(env)
    val storePath = secret("storeFile", "SS_UPLOAD_KEYSTORE")
    signingConfigs {
        if (storePath != null) {
            create("upload") {
                storeFile = rootProject.file(storePath)
                storePassword = secret("storePassword", "SS_UPLOAD_STORE_PASSWORD")
                keyAlias = secret("keyAlias", "SS_UPLOAD_KEY_ALIAS") ?: "upload"
                keyPassword = secret("keyPassword", "SS_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    // Screenshot tests (Robolectric + Roborazzi) render the screens on the build machine.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Pass -Droborazzi.test.record=true through to the tests to save screenshots.
            all { it.systemProperty("roborazzi.test.record", System.getProperty("roborazzi.test.record") ?: "false") }
        }
    }
}

dependencies {
    implementation(project(":engine"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.work:work-runtime:2.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
