plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "id.kruku.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.kruku.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 31
        versionName = "0.6.15"
        vectorDrawables { useSupportLibrary = true }
    }

    // Fixed debug key (shipped inside the project zip) so every CI build has
    // the SAME signature and updates install over the previous build.
    signingConfigs {
        getByName("debug") {
            val ks = rootProject.file("debug.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            // The shipped artifact is a RELEASE build from v0.6.0 on
            // (audit fix: a debuggable build lets anyone with USB access
            // read the app's private storage via run-as). It is signed
            // with the same in-repo key as the debug builds so updates
            // keep installing over the previous version; moving that key
            // into CI secrets is a separate, owner-run step.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The CI artifact is a MINIFIED debug build: an unoptimized debug
        // build makes Compose visibly janky on real hardware (owner report,
        // v0.3.0), while R8 optimization brings it to release-class speed
        // and keeps the existing assembleDebug pipeline + artifact path.
        debug {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.biometric:biometric:1.1.0")
    // Push notifications (v0.6.5): FCM client. The google-services plugin
    // reads app/google-services.json (owner's Firebase project).
    implementation("com.google.firebase:firebase-messaging:24.1.0")
    // Realtime chat socket (v0.6.13): owner WebSocket to the backend hub.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
