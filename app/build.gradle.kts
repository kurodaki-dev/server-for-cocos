plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
val appVersionName = (project.findProperty("versionName") as String?) ?: "1.0.0-dev"

android {
    namespace = "dev.kurodaki.serverforcocos"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.kurodaki.serverforcocos"
        minSdk = 24
        // 28: the on-device compiler is executed from the app's data folder (allowed up to API 28 targets)
        targetSdk = 28
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("SFC_KEYSTORE") ?: rootProject.file("signing/ci-dev.jks").path
            storeFile = file(ks)
            storePassword = System.getenv("SFC_KEYSTORE_PASSWORD") ?: "sfc-dev-pass"
            keyAlias = System.getenv("SFC_KEY_ALIAS") ?: "serverforcocos"
            keyPassword = System.getenv("SFC_KEY_PASSWORD") ?: "sfc-dev-pass"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    // assets/buildkit (compiler + engine, ~150 MB) is downloaded by CI from the "toolchain-dev" release
    androidResources { noCompress += listOf("xz") }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/DEPENDENCIES") }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.tukaani:xz:1.10")
    implementation("com.android.tools.build:apksig:8.5.2")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
