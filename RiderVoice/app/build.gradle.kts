plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.ridervoice"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.ridervoice"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        // Your Cloud Run / Firebase Functions endpoint (HTTPS). Leave blank to run without a backend.
        buildConfigField("String", "BACKEND_URL", "\"https://e232mkv6wj4kc5s5lqxtyltkxi0zhjus.lambda-url.us-east-1.on.aws/translate\"")
        buildConfigField("String", "APP_TOKEN", "\"kq1fr2jlui9mhtop3xv6a8cy7g4s0ne5\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
