plugins {
    // 版本统一走 gradle/libs.versions.toml，具体坐标见 app/build.gradle.kts
    alias(libs.plugins.android.application) apply false
    // 版本必须与 AGP 9.x 内置的 Kotlin（2.2.10）一致
    alias(libs.plugins.kotlin.compose) apply false
    // Navigation 3 的路由 key 用 kotlinx.serialization 持久化到 saved state
    alias(libs.plugins.kotlin.serialization) apply false
    // 代码风格与版权头
    alias(libs.plugins.spotless) apply false
}
