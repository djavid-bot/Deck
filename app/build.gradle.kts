import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val buildNumber: Int = providers.gradleProperty("buildNumber")
    .map { it.toIntOrNull() ?: 1 }
    .getOrElse(1)

val deckKeystorePath: String? = System.getenv("DECK_KEYSTORE_PATH")
val deckKeystorePassword: String? = System.getenv("DECK_KEYSTORE_PASSWORD")
val hasDeckKeystore: Boolean = !deckKeystorePath.isNullOrBlank() &&
    !deckKeystorePassword.isNullOrBlank() &&
    File(deckKeystorePath).exists()

android {
    namespace = "com.deck.terminal"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.deck.terminal"
        minSdk = 24
        @Suppress("ExpiredTargetSdkVersion")
        targetSdk = 28
        versionCode = buildNumber
        versionName = "1.8.0-b$buildNumber"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasDeckKeystore) {
            create("deck") {
                storeFile = File(deckKeystorePath!!)
                storePassword = deckKeystorePassword
                keyAlias = "deck"
                keyPassword = deckKeystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasDeckKeystore) {
                signingConfig = signingConfigs.getByName("deck")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
            if (hasDeckKeystore) {
                signingConfig = signingConfigs.getByName("deck")
            }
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
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        abortOnError = false
        disable += setOf("ExpiredTargetSdkVersion", "ExpiringTargetSdkVersion")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.github.termux.termux-app:terminal-emulator:v0.118.0")
    implementation("com.github.termux.termux-app:terminal-view:v0.118.0")
    implementation("com.github.mwiede:jsch:0.2.20")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
