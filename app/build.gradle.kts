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
    // CI 环境通过环境变量注入（GitHub Actions secrets → env）
    // 环境变量优先于本地临时文件，避免 CI 上被本机残留的 /tmp 文件遮蔽
    System.getenv("TRIPO_API_TOKEN").orEmpty().ifBlank {
        // 支持不把 key 贴进对话：把 token 写在 /tmp/tripo_token.txt，构建时会自动注入 BuildConfig
        val tmpTokenFile = file("/tmp/tripo_token.txt")
        if (tmpTokenFile.exists()) tmpTokenFile.readText().trim() else ""
    }
}
val tripApiEndpoint: String = localProperties.getProperty("TRIPO_API_ENDPOINT", "").ifBlank {
    System.getenv("TRIPO_API_ENDPOINT").orEmpty()
}.ifBlank { "https://openapi.tripo3d.ai/v3" }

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
            // CI 注入正式 keystore 路径；未注入时该配置不会被 release 使用
            val keystorePath = System.getenv("RELEASE_KEYSTORE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD").orEmpty()
                keyAlias = System.getenv("RELEASE_KEY_ALIAS").orEmpty()
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD").orEmpty()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 无正式 keystore 时复用 AGP 自动生成的 debug 签名，避免 CI 上 signReleaseApk 失败
            signingConfig = if (System.getenv("RELEASE_KEYSTORE").isNullOrBlank()) {
                signingConfigs.getByName("debug")
            } else {
                signingConfigs.getByName("release")
            }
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
    packagingOptions {
        resources {
            // 生成请求归档与系统文件不参与运行时，避免打进 APK
            excludes += setOf(
                "assets/tripo/*.zip",
                "assets/tripo/.DS_Store",
                "assets/.DS_Store",
            )
        }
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
    implementation(libs.androidx.activity.compose)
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
