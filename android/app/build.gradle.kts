plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.cs22study.cm2explorer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cs22study.cm2explorer"
        minSdk = 21
        targetSdk = 35
        versionCode = 12
        versionName = "0.2.10"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    applicationVariants.all {
        val variant = this
        outputs.all {
            val output = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
            val suffix = if (variant.buildType.name == "debug") "" else "-${variant.buildType.name}"
            output.outputFileName = "cm2explorer-v${variant.versionName}${suffix}.apk"
        }
    }

    signingConfigs {
        create("cm2Shared") {
            val envPath = System.getenv("CM2_KEYSTORE_PATH")
            val customFile = if (!envPath.isNullOrBlank()) file(envPath) else null
            val sharedFile = rootProject.file("signing/cm2explorer-shared.jks")
            storeFile = customFile?.takeIf { it.exists() } ?: sharedFile
            storePassword = System.getenv("CM2_KEYSTORE_PASSWORD") ?: "cm2explorer"
            keyAlias = System.getenv("CM2_KEY_ALIAS") ?: "cm2explorer"
            keyPassword = System.getenv("CM2_KEY_PASSWORD") ?: "cm2explorer"
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("cm2Shared")
        }
        release {
            signingConfig = signingConfigs.getByName("cm2Shared")
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.documentfile:documentfile:1.0.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    val shizukuVersion = "13.1.5"
    implementation("dev.rikka.shizuku:api:$shizukuVersion")
    implementation("dev.rikka.shizuku:provider:$shizukuVersion")
}
