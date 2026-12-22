import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ihsenapps.mawquti"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.ihsenapps.mawquti"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "2.2"
        resourceConfigurations += listOf("en", "fr", "ar", "fa", "ur", "tr", "in", "hi", "de", "bs", "vi", "bn", "sw")
    }

    // clé de signature : keystore/ (hors git) ; sans elle, l'APK de version n'est pas signé
    val ks = rootProject.file("../keystore/keystore.properties")
    if (ks.exists()) {
        val p = Properties().apply { ks.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = rootProject.file("../keystore/" + p.getProperty("storeFile"))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (ks.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    // pas de bloc de dépendances chiffré par Google dans l'APK (demandé par F-Droid)
    dependenciesInfo {
        includeInApk = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.all {
            it.systemProperty("ref.dir", rootProject.file("../../tmp/mawquti/ref-out/UTC").path)
            it.maxHeapSize = "1g"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
}
