plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dev.xzyyysh.chessengine"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":cheessey"))
    // ONNX Runtime for the bundled Maia 3 neural network
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
}
