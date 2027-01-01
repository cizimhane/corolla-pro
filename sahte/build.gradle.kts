// Yalnizca sanal cihaz testi: ZLink'in secim sayfasini taklit eder. Yayinlanmaz.
plugins { id("com.android.application") }
android {
    namespace = "com.zjinnova.zlink"
    compileSdk = 35
    defaultConfig { applicationId = "com.zjinnova.zlink"; minSdk = 26; targetSdk = 28; versionCode = 1; versionName = "sahte" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { checkReleaseBuilds = false; abortOnError = false }
}
