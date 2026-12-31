plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val workflowBuildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 2
val workflowVersionName = System.getenv("WIDGET_VERSION_NAME") ?: "0.2.0"
val stableSigningPassword = System.getenv("WIDGETS_KEYSTORE_PASSWORD")

android {
    namespace = "com.liveshine.linkwidget"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.liveshine.linkwidget"
        minSdk = 26
        targetSdk = 35
        versionCode = workflowBuildNumber
        versionName = workflowVersionName
    }

    signingConfigs {
        create("stableRelease") {
            storeFile = rootProject.file("app-signing.p12")
            storeType = "PKCS12"
            storePassword = stableSigningPassword
            keyAlias = "widgetstudio"
            keyPassword = stableSigningPassword
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("stableRelease")
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.glance:glance-appwidget:1.2.0")
}
