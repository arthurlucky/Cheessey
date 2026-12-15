plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.xzyyysh.cheessey.lspatch"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.xzyyysh.cheessey.lspatch"
        minSdk = 28
        targetSdk = 37
        versionCode = 16
        versionName = "1.7.8-lspatch"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("shared") {
            storeFile = rootProject.file("keystore/cheessey.jks")
            storePassword = "womp-womp"
            keyAlias = "cheessey"
            keyPassword = "womp-womp"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            signingConfig = signingConfigs.getByName("shared")
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        jniLibs {
            pickFirsts += listOf(
                "lib/arm64-v8a/libc++_shared.so",
                "lib/arm64-v8a/libshadowhook.so"
            )
            useLegacyPackaging = true
        }
    }

    sourceSets["main"].jniLibs.srcDir(rootProject.file("app/src/main/jniLibs"))
}

dependencies {
    implementation(project(":chessEngine"))
    implementation(project(":cheessey"))
    implementation(project(":CheesseyGUI"))
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.hiddenapibypass)

    // Provided at runtime by LSPatch/LSPosed. The module APK only needs the API at compile time.
    compileOnly("de.robv.android.xposed:api:82")
}
