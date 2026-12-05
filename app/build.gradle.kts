plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.finvault.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.finvault.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "1.1.1"
        vectorDrawables { useSupportLibrary = true }
    }

    // A fixed signing key (committed once by CI) so every update installs over
    // the previous one with your data intact. Falls back to the default debug
    // key only until that keystore exists.
    val keystoreFile = file("finvault-release.jks")
    signingConfigs {
        if (keystoreFile.exists()) {
            create("shared") {
                storeFile = keystoreFile
                storePassword = "finvault"
                keyAlias = "finvault"
                keyPassword = "finvault"
            }
        }
    }

    buildTypes {
        // Debug builds are what you'll install from CI.
        debug {
            isMinifyEnabled = false
            if (keystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("shared")
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")

    // Compose UI
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Room (local database)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // SQLCipher — encrypts the entire local database at rest
    implementation("net.zetetic:android-database-sqlcipher:4.5.4")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")

    // Encrypted key storage (Android Keystore backed)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Fingerprint / device-credential lock
    implementation("androidx.biometric:biometric:1.1.0")
    // Force a modern Fragment: biometric:1.1.0 otherwise drags in fragment 1.2.x,
    // whose FragmentActivity rejects the request codes the Activity Result API
    // (permission/file launchers) generates -> "Can only use lower 16 bits for
    // requestCode" crash when importing SMS.
    implementation("androidx.fragment:fragment-ktx:1.8.3")

    // WorkManager — schedules offline bill reminders (no network used)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Unit tests
    testImplementation("junit:junit:4.13.2")
}
