import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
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
    compileSdk = 37
    compileSdkMinor = 2

    val buildStamp: String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

    defaultConfig {
        applicationId = "cn.imartin.leaplite"
        minSdk = 26
        targetSdk = 35
        versionCode = 70
        versionName = "1.66"
        buildConfigField("String", "BUILD_TIME", "\"$buildStamp\"")
    }

    androidResources {
        // AGP 9 起 resourceConfigurations 被 localeFilters 取代
        localeFilters += listOf("zh", "en")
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

kotlin {
    compilerOptions {
        // 内置 Kotlin 下默认跟随 compileOptions.targetCompatibility，此处显式写明便于阅读
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // ---- 视觉层：玻璃雾化 / 矢量动效 / 骨架微光 / 图表 ----
    // Haze 2.3.0 与 Compose 1.13 严格对齐；haze-blur 出效果，materials 提供预设风格
    implementation("dev.chrisbanes.haze:haze:2.3.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.3.0")
    implementation("dev.chrisbanes.haze:haze-blur-materials:2.3.0")
    implementation("com.airbnb.android:lottie-compose:6.7.1")
    implementation("com.valentinilk.shimmer:compose-shimmer:1.5.0")
    implementation("com.patrykandpatrick.vico:compose:3.4.0")
    implementation("com.patrykandpatrick.vico:compose-m3:3.4.0")
}
