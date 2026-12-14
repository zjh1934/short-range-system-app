import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// 固定身份：applicationId 写死，versionCode 由 CI 用提交数注入，签名用同一把固定私钥。
// 这样每次 CI 出的包都能直接覆盖安装，永远不需要卸载重装。
val appVersionCode = providers.gradleProperty("appVersionCode").orElse("1").get().toInt()
val appVersionName = providers.gradleProperty("appVersionName").orElse("0.1.0-dev").get()
val fixedKeystore = System.getenv("SHORTRANGE_KEYSTORE_PATH")?.let { File(it) }?.takeIf { it.exists() }

android {
    namespace = "com.yuanbao.shortrange"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yuanbao.shortrange"   // 固定包名，不随版本/分支/CI 变化
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode               // CI: git rev-list --count HEAD，严格递增
        versionName = appVersionName
    }

    signingConfigs {
        if (fixedKeystore != null) {
            create("fixed") {
                storeFile = fixedKeystore
                storeType = "PKCS12"
                storePassword = System.getenv("SHORTRANGE_STORE_PASSWORD")
                keyAlias = System.getenv("SHORTRANGE_KEY_ALIAS")
                keyPassword = System.getenv("SHORTRANGE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug { if (fixedKeystore != null) signingConfig = signingConfigs.findByName("fixed") }
        release {
            isMinifyEnabled = false
            if (fixedKeystore != null) signingConfig = signingConfigs.findByName("fixed")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // ADR-0026：真 Material 图标（filled 激活 / outlined 未激活），替代 Unicode 占位符
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.crypto.tink:tink-android:1.15.0")
    // ADR-0025：Shizuku 官方 API + Provider（binder 由服务端投递给 provider）
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
}
