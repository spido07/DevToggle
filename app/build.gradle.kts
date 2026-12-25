plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes from environment variables (set by the GitHub workflow
// from repository secrets). Keeping ONE stable key matters: an APK signed with a
// different key cannot update the installed one, and uninstalling drops the
// one-time `pm grant`.
val ksFile = System.getenv("DEVTOGGLE_KEYSTORE_FILE")
val ksPass = System.getenv("DEVTOGGLE_KEYSTORE_PASSWORD")
val ksAlias = System.getenv("DEVTOGGLE_KEY_ALIAS")
val keyPass = System.getenv("DEVTOGGLE_KEY_PASSWORD")
val hasReleaseKey = !ksFile.isNullOrBlank() && !ksPass.isNullOrBlank() && !ksAlias.isNullOrBlank()

android {
    namespace = "com.devtoggle.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.devtoggle.app"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("DEVTOGGLE_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("DEVTOGGLE_VERSION_NAME") ?: "1.0"
        // Test builds can shorten auto-off (DEVTOGGLE_AUTO_OFF_MIN=1); releases use 30.
        buildConfigField("int", "AUTO_OFF_MINUTES", System.getenv("DEVTOGGLE_AUTO_OFF_MIN") ?: "30")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(ksFile!!)
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = keyPass ?: ksPass
                storeType = "pkcs12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        viewBinding = false
        buildConfig = true
    }
    lint {
        // WRITE_SECURE_SETTINGS is granted over adb, by design.
        disable += "ProtectedPermissions"
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
}
