plugins {
    id("com.android.application") version "9.5.3" apply false
    // AGP 9 起内置 Kotlin 支持，不再需要 org.jetbrains.kotlin.android。
    // 声明 compose 编译器插件的版本即可把内置 KGP 对齐到该 Kotlin 版本（要求 >= 2.2.10）。
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
