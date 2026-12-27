import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 签名信息不进仓库：从 local.properties（已被 .gitignore 忽略）或环境变量读取。
// 没配置时 release 也能编，只是产出未签名的包。
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun secret(key: String, env: String): String? =
    (localProps.getProperty(key) ?: System.getenv(env))?.takeIf { it.isNotBlank() }

val ksFile = secret("leaplite.storeFile", "LEAPLITE_STORE_FILE")
val ksStorePass = secret("leaplite.storePassword", "LEAPLITE_STORE_PASSWORD")
val ksAlias = secret("leaplite.keyAlias", "LEAPLITE_KEY_ALIAS")
val ksKeyPass = secret("leaplite.keyPassword", "LEAPLITE_KEY_PASSWORD")
val canSign = ksFile != null && ksStorePass != null && ksAlias != null && ksKeyPass != null

android {
    namespace = "cn.imartin.leaplite"
    compileSdk = 35

    val buildStamp: String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

    defaultConfig {
        applicationId = "cn.imartin.leaplite"
        minSdk = 26
        targetSdk = 35
        versionCode = 70
        versionName = "1.66"
        resourceConfigurations += setOf("zh", "en")
        buildConfigField("String", "BUILD_TIME", "\"$buildStamp\"")
    }

    signingConfigs {
        if (canSign) {
            create("rel") {
                storeFile = rootProject.file(ksFile!!)
                storePassword = ksStorePass
                keyAlias = ksAlias
                keyPassword = ksKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (canSign) signingConfig = signingConfigs.getByName("rel")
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
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
