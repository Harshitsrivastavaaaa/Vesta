plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.voiceagent.minichat"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.voiceagent.minichat"
        minSdk = 24
        targetSdk = 37
        versionCode = 3
        versionName = "2.0"

        // Phones only: skip the 11 MB x86_64 copy of the LiteRT-LM native library.
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        // Not debuggable, so animations run at full speed, but signed with the debug key
        // and without R8 (which needs more memory than this PC has free).
        create("preview") {
            initWith(getByName("debug"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        noCompress += "bin"   // lets the model file be read straight from the APK
    }
    testOptions {
        // This PC has 8 GB of RAM: a small heap stops the test JVM failing to start beside Gradle.
        unitTests.all { it.maxHeapSize = "512m" }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // Google's on-device LLM runtime, used to run the ready-made Qwen3.5 0.8B model
    implementation(libs.litertlm.android)
    // reads web pages and search results for Vesta's internet access
    implementation(libs.jsoup)
    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
