import org.gradle.api.initialization.resolve.RepositoriesMode

pluginManagement {
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // PREFER_SETTINGS：仓库统一走下面这份 curated 列表（阿里云 google/central/public 镜像 + jitpack）。
    // 旧版本设置页曾往 ~/.gradle/init.gradle 写 allprojects 注入项目级仓库，那种文件可能仍残留在
    // 用户机器上：FAIL_ON_PROJECT_REPOS 会因它直接报错，PREFER_PROJECT 会因它挤掉 jitpack/google
    // 导致 terminal-view 等解析失败。PREFER_SETTINGS 忽略这类项目级注入，构建最稳。
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/central") }
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "PocketEnv"
include(":app")
