plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.toolex"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.toolex"
        minSdk = 24
        targetSdk = 36
        versionCode = System.getenv("TOOLX_BUILD_CODE")?.toIntOrNull() ?: 7
        versionName = "2.0.5" + (System.getenv("TOOLX_BUILD_NUMBER")?.let { "-build-$it" } ?: "")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time / streams backport for minSdk 24 devices.
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    val ciKey = System.getenv("TOOLX_KEYSTORE_PATH")
    if (!ciKey.isNullOrBlank()) {
        signingConfigs.create("ciRelease") {
            storeFile = file(ciKey)
            storePassword = System.getenv("TOOLX_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("TOOLX_KEY_ALIAS")
            keyPassword = System.getenv("TOOLX_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (ciKey.isNullOrBlank()) "debug" else "ciRelease")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("app/proguard-rules.pro"))
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    testImplementation("junit:junit:4.13.2")
}
