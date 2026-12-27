import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Opsional: isi keystore.properties untuk menandatangani APK rilis (lihat README).
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) } }

android {
    namespace = "id.posheet.kasir"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.posheet.kasir"
        minSdk = 26
        targetSdk = 36
        versionCode = 20
        versionName = "1.12"
    }
    if (keystoreFile.exists()) {
        signingConfigs.create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug {
            // -PidSuffix=.uji memasang salinan terpisah untuk uji coba, tanpa menyentuh data aplikasi asli.
            applicationIdSuffix = providers.gradleProperty("idSuffix").orNull
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    // Code.gs dibawa di dalam APK agar bisa dikirim dari menu Panduan; berkas backend lain tidak ikut.
    sourceSets["main"].assets.directories.add("../../apps-script")
    androidResources.ignoreAssetsPattern = "!<dir>test:!*.json:!.*"
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.work:work-runtime-ktx:2.10.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
