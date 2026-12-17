plugins {
    id("com.android.application")
}

android {
    namespace = "com.puestointeligente.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.puestointeligente.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            // Llave comunitaria pública incluida a propósito para que cualquiera
            // pueda compilar y firmar la app (ver README).
            storeFile = file("puesto-release.jks")
            storePassword = "puesto-inteligente"
            keyAlias = "puesto"
            keyPassword = "puesto-inteligente"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
