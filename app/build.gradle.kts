plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "br.com.afseguranca.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.com.afseguranca.mobile"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "0.3.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
\ndependencies {\n    implementation("com.journeyapps:zxing-android-embedded:4.3.0")\n    implementation("com.google.zxing:core:3.5.3")\n}\n