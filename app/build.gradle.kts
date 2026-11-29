plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.krnlco.arcade"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.krnlco.arcade"
        minSdk = 33          // Retroid Pocket 5: Android 13
        targetSdk = 35
        // Cada build de GitHub Actions sube el número solo (GITHUB_RUN_NUMBER).
        // Para un salto grande (0.2, 1.0…) cambia VERSION_BASE aquí y en .github/workflows/apk.yml.
        val VERSION_BASE = "0.1"
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
        versionCode = build + 1
        versionName = "$VERSION_BASE.$build"
    }

    // Llave de PRUEBAS (pública a propósito, como cualquier debug.keystore de Android) para que
    // cada build de GitHub se instale encima de la anterior sin perder favoritos ni tiempos.
    // Antes de publicar en Releases/itch.io se cambia por una llave propia guardada como secreto.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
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
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    // Servidor web mínimo para recibir juegos por Wi-Fi desde cualquier computadora.
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    // Motor krnl: frontend libretro (GPL-3.0), el mismo que usa Lemuroid. Los núcleos se descargan aparte.
    implementation("com.github.Swordfish90:LibretroDroid:0.14.0")
}
