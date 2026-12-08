plugins {
    id("com.android.application")
}

android {
    namespace = "de.ezchess"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.ezchess"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Stockfish is shipped as an executable named lib*.so; it must be extracted to disk to run.
    packaging { jniLibs { useLegacyPackaging = true } }
    // The NNUE net is ~100 MB of incompressible data: store it uncompressed.
    androidResources { noCompress += listOf("nnue") }
}


dependencies {
    testImplementation("junit:junit:4.13.2")
}
