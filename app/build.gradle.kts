plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
android {
    namespace = "dev.magic.launcher"
    compileSdk = 35
    defaultConfig { applicationId = "dev.magic.launcher"; minSdk = 26; targetSdk = 35; versionCode = 6; versionName = "0.6" }
    signingConfigs { create("magic") { storeFile = file("release.keystore"); storePassword = System.getenv("KEYSTORE_PASSWORD"); keyAlias = "magic"; keyPassword = storePassword } }
    buildTypes { getByName("release") { isMinifyEnabled = true; signingConfig = signingConfigs.getByName("magic"); proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) } }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
