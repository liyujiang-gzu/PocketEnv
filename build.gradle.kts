plugins {
    // 版本统一走 gradle/libs.versions.toml，具体坐标见 app/build.gradle.kts
    alias(libs.plugins.android.application) apply false
    // AGP 9.5 内置 Kotlin 默认版本较低；显式声明 2.4.21 以消除 Configuration.setVisible 弃用告警
    // （KGP 2.3.20 起移除 isVisible/setVisible 调用，见 KT-78754），Gradle 会把内置 Kotlin 对齐到该版本
    alias(libs.plugins.kotlin.compose) apply false
    // Navigation 3 的路由 key 用 kotlinx.serialization 持久化到 saved state
    alias(libs.plugins.kotlin.serialization) apply false
    // Room 注解处理（KSP）
    alias(libs.plugins.ksp) apply false
    // 代码风格与版权头
    alias(libs.plugins.spotless) apply false
}
