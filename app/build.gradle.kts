plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.moibarra"
    compileSdk = 36

    defaultConfig {
        // Le Live Update esistono da Android 16. -PminSdk=33 serve solo a provare la grafica su emulatore
        minSdk = (project.findProperty("minSdk") as String?)?.toInt() ?: 36
        targetSdk = 36
        versionCode = 10
        versionName = "0.10"
    }

    // Stessa firma delle versioni precedenti, così si aggiorna senza disinstallare
    buildTypes {
        getByName("release") { signingConfig = signingConfigs.getByName("debug") }
    }

    flavorDimensions += "telefono"
    productFlavors {
        create("standard") {
            dimension = "telefono"
            applicationId = "dev.moibarra"
        }
        // La Now Bar Samsung accetta solo certi nomi di pacchetto: questo usa quello di Kakao T
        create("samsung") {
            dimension = "telefono"
            applicationId = "com.kakao.taxi"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
