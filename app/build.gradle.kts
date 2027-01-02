plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.corollapro.tani"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.corollapro.tani"
        minSdk = 26
        // 28: Wi-Fi'i uygulamadan acip kapatabilmek icin son surum. Uygulama yalnizca bu araca kurulur.
        targetSdk = 28
        versionCode = 13
        versionName = "0.8.0"
        // Istemci kimligi gizli degildir; tek basina hicbir yetki vermez.
        buildConfigField("String", "GITHUB_ISTEMCI", "\"Iv23liM8FsHLdRMvGb6P\"")
        buildConfigField("String", "KAYIT_DEPOSU", "\"cizimhane/corolla-kayit\"")
        buildConfigField("String", "SURUM_ADRESI", "\"https://raw.githubusercontent.com/cizimhane/corolla-pro/gh-pages/surum.json\"")
    }
    buildTypes { release { isMinifyEnabled = false } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false; abortOnError = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.github.mik3y:usb-serial-for-android:3.8.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
