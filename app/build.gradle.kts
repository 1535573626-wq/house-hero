import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

// 从 local.properties 读取 Tripo token，避免把敏感信息写进代码或 Git
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}
val tripApiToken: String = localProperties.getProperty("TRIPO_API_TOKEN", "").ifBlank {
    // 支持不把 key 贴进对话：把 token 写在 /tmp/tripo_token.txt，构建时会自动注入 BuildConfig
    val tmpTokenFile = file("/tmp/tripo_token.txt")
    if (tmpTokenFile.exists()) tmpTokenFile.readText().trim() else ""
}
val tripApiEndpoint: String = localProperties.getProperty("TRIPO_API_ENDPOINT", "https://openapi.tripo3d.ai/v3")

android {
    namespace = "com.roomhero.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.roomhero.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        ndk { abiFilters.add("arm64-v8a") }
        androidResources { noCompress += listOf(".bundle", ".ktx") }

        buildConfigField("String", "TRIPO_API_TOKEN", "\"$tripApiToken\"")
        buildConfigField("String", "TRIPO_API_ENDPOINT", "\"$tripApiEndpoint\"")
    }

    signingConfigs {
        create("release") {
            // 使用 debug keystore 生成可安装的 release APK
            // 正式提交前替换为正式签名
            storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.foundation)
    implementation(libs.spatial.ui.tracking)
    implementation(libs.spatial.ml.securemr)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.tooling.preview)
}

configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
