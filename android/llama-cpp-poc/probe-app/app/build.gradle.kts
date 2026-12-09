import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildCommit = System.getenv("VYRON_BUILD_COMMIT") ?: "local"

android {
    namespace = "com.vyronai.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vyronai.llamacpp.probe"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0-probe"
        buildConfigField("String", "BUILD_COMMIT", "\"$buildCommit\"")
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildFeatures {
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDir("src/main/jniLibs")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
}