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
        // El número sube solo: KRNL_BUILD = cantidad de commits (lo pone GitHub Actions).
        // Para un salto grande (0.3, 1.0…) cambia VERSION_BASE aquí y en los workflows.
        val VERSION_BASE = "0.2"
        val build = System.getenv("KRNL_BUILD")?.toIntOrNull() ?: 0
        versionCode = build + 1
        versionName = "$VERSION_BASE.$build"
    }

    // Firma:
    // - "release": llave privada de krnlco. GitHub Actions la arma desde los secretos
    //   KRNL_KEYSTORE (base64), KRNL_KEYSTORE_PASSWORD, KRNL_KEY_ALIAS y KRNL_KEY_PASSWORD.
    // - Si no hay secretos (por ejemplo, compilando en otra compu), se usa la llave de PRUEBAS
    //   app/debug.keystore, que es pública a propósito y no sirve para publicar.
    val releaseStore = System.getenv("KRNL_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.isFile }
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseStore != null) create("release") {
            storeFile = releaseStore
            storePassword = System.getenv("KRNL_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KRNL_KEY_ALIAS")
            keyPassword = System.getenv("KRNL_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
