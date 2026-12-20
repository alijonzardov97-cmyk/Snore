plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.snore"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.snore"
        minSdk = 26
        targetSdk = 35
        // Номер сборки задаёт CI (-PbuildNumber=N), он же в теге релиза build-N
        versionCode = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1
        versionName = "1.0"
    }

    // Одна и та же подпись у всех сборок, иначе Android не даст поставить обновление поверх.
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
        }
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
    androidResources {
        noCompress += "tflite"
    }
}

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Сканер QR-кода браслета (не требует разрешения на камеру)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // YAMNet (AudioSet, есть класс "Snoring") через TFLite Task Library
    implementation("org.tensorflow:tensorflow-lite-task-audio:0.4.4")
}
