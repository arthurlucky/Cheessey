plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dev.xzyyysh.cheesseygui"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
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
    implementation(project(":chessEngine"))
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.hiddenapibypass)
}
