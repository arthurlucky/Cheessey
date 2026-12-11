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
        
        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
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
}
