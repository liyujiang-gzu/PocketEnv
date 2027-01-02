import java.time.Duration
import java.util.Properties
import org.gradle.api.artifacts.dsl.LockMode
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application)
    jacoco
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.spotless)
}

// ---------------------------------------------------------------------------
// Spotless：自动维护 Mulan PSL 版权文件头与 Kotlin 代码风格
//
// - licenseHeaderFile：校验/补齐所有 .kt 文件的 Mulan PSL v2 版权声明
//   （模板单点维护在根目录 COPYRIGHT，site 侧 ESLint 复用同一模板）
// - ktlint：官方代码风格（ktlint_official，4 空格、import 重排、行宽 120），
//   参数在 .editorconfig 与下方 editorConfigOverride 中配置
// - 排除：assets（许可文件）、jniLibs（二进制）
//
// 任务：
//   ./gradlew spotlessCheck   校验（缺文件头/风格不符则失败，已挂到 check）
//   ./gradlew spotlessApply   自动修复（补文件头、格式化）
// ---------------------------------------------------------------------------
spotless {
    kotlin {
        target("src/**/*.kt")
        targetExclude("**/assets/**", "**/jniLibs/**")
        // 分隔符 "package "：文件头后紧跟 package 声明处插入
        licenseHeaderFile(rootProject.file("COPYRIGHT"), "package ")
        // 豁免项（确有冲突）：
        //  - filename：多顶层定义文件（LicenseModels.kt 等）是常见 Kotlin 模式
        //  - max-line-length：stringResource 资源引用与 KDoc 长行，强制换行收益低
        // 注：@Composable 走 PascalCase（Compose 官方惯例，见 ktlint_function_naming_ignore_when_annotated_with）；
        //     测试方法用中文命名，在 .editorconfig 按 test 目录 glob 豁免 function-naming
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(
            mapOf(
                "ktlint_code_style" to "ktlint_official",
                "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                "ktlint_standard_filename" to "disabled",
                "ktlint_standard_max-line-length" to "disabled",
            ),
        )
    }
}

// 依赖锁定：为全部可解析配置生成 gradle.lockfile 并入库，锁定传递依赖的精确版本，
// 避免上游发布新版本时构建悄悄漂移（依赖地狱）。依赖变更后用
//   ./gradlew dependencies --write-locks
// 重新生成锁文件；CI 用 `--offline`/无写锁模式校验一致性。
dependencyLocking {
    // 显式只锁定普通项目依赖的解析配置（编译/运行时/测试/AndroidTest），排除 AGP 自建的
    // androidApis、lint、androidTestUtil 等无法稳定产生锁状态的特殊配置。
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}

// AGP 自建的特殊配置不在依赖地狱风险面、且无法生成稳定锁状态：关闭其锁定。
listOf("androidApis", "androidTestUtil", "coreLibraryDesugaring", "lintChecks", "lintPublish").forEach { name ->
    configurations.matching { it.name == name }.configureEach {
        resolutionStrategy.deactivateDependencyLocking()
    }
}
// spotlessXXXX 是 Spotless 插件为解析 ktlint 等工具依赖而自建的配置（名字带动态后缀），
// 同样无法生成稳定锁状态，按前缀匹配一并关闭。
configurations.matching { it.name.startsWith("spotless") }.configureEach {
    resolutionStrategy.deactivateDependencyLocking()
}
// AGP 为 KSP 自建的内部配置（如 _agp_internal_debug_kspClasspath）同样不在稳定锁范围，
// 注解处理器 classpath 已由 ksp*ProcessorClasspath 锁定。
configurations.matching { it.name.startsWith("_agp_internal_") }.configureEach {
    resolutionStrategy.deactivateDependencyLocking()
}

// 签名信息放在本地 keystore.properties（已 gitignore），不入库
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

// ---------------------------------------------------------------------------
// 版本号三段式：解析逻辑与 release 计数器写回外置到 gradle/version.gradle.kts
// （取值来源：入库的 app/version.properties；debug 只读不增，release 成功后计数器 +1）。
// 算好的 versionCode / versionName 通过 extra 属性回传，此处读取后注入 defaultConfig。
// ---------------------------------------------------------------------------
apply(from = "$rootDir/gradle/version.gradle.kts")
val versionCodeValue: Int = extra["versionCodeValue"] as Int
val versionNameValue: String = extra["versionNameValue"] as String

android {
    namespace = "cn.qqtheme.pocketenv"
    // API 37 起平台号带小版本：compileSdk 取 37.1（与 guest 侧安装的 android-37.1 一致）。
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    // 与 compileSdk 同步：37.0.0 起 Google 只发 x86_64 原生工具，arm64 上用
    // Commit451/android-arm-build-tools 的同版本二进制替换（见 docs/pitfalls/arm64-android-sdk.md）
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "cn.qqtheme.pocketenv"
        minSdk = 29
        targetSdk = 37
        versionCode = versionCodeValue
        versionName = versionNameValue
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        // 只启用 v2/v3 签名（release 同）。
        // v2：APK 全文件签名，Android 7+ 必须；v3（PKCS#7）：支持密钥轮换，Android 9+ 推荐。
        // v1（JAR 签名）仅 Android 6 及以下需要，本项目 minSdk 29 用不到；
        // v4（增量安装签名）按需开启，这里不需要。
        maybeCreate("debug").apply {
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = false
        }
        maybeCreate("release").apply {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = false
        }
    }

    buildTypes {
        debug {
            // debug 包 applicationId 加 .debug 后缀，与 release 包（cn.qqtheme.pocketenv）共存；
            // provider authority 走 manifest 占位符 ${applicationId}.rootfs 随之区分，避免撞车装不上。
            applicationIdSuffix = ".debug"
        }
        release {
            // R8 代码压缩/混淆 + 资源压缩；keep 规则见 proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // 应用内语言切换：AAB 不按语言拆分，避免切换后缺少其它语言资源
    bundle {
        language {
            enableSplit = false
        }
    }

    packaging {
        jniLibs {
            // proot 及其 loader 必须解压到 nativeLibraryDir 才能被 exec（W^X）
            useLegacyPackaging = true
            // 使用 jniLibs 内预编译的 16KB 对齐版本（上游 termux.c 未修改），覆盖 AAR 自带的 4KB 版本
            pickFirsts += "**/libtermux.so"
            excludes += listOf("**/x86/**", "**/x86_64/**", "**/armeabi-v7a/**")
            keepDebugSymbols += listOf("**/libproot.so", "**/libprootloader.so", "**/libprootloader32.so")
        }
    }
    buildFeatures {
        // 生成 BuildConfig.VERSION_NAME / VERSION_CODE，供设置页显示版本
        buildConfig = true
        // 启用 Compose；编译参数由 org.jetbrains.kotlin.plugin.compose 注入
        compose = true
    }

    testOptions {
        unitTests {
            // Robolectric 需要 Android 资源/主题支持（SharedPreferences 测试无需，但主题相关断言需要）
            isIncludeAndroidResources = true
            all { test ->
                test.extensions.configure<JacocoTaskExtension> {
                    // 单元测试启用 JaCoCo，供 jacocoTestReport 生成覆盖率
                    isEnabled = true
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // Lint 护栏：把「新增 API 误用」等问题提为 error，构建期直接失败，
        // 避免这类崩溃进 release。
        checkDependencies = false
        abortOnError = true
        // 任何 warning 都按 error 处理：新增问题在编译期暴露，不允许带病合入
        warningsAsErrors = true
        // 以下三项逐一提升为 error：
        // NewApi：调用了高于 minSdk 的 API（如 API 33+），在 API 29 设备上会抛
        //   NoSuchMethodError / NoClassDefFoundError，属必现崩溃，构建期直接拦下。
        // InlinedApi：编译期内联了旧系统不存在的常量，运行时同样会找不到符号，
        //   风险与 NewApi 同类，一并拦截。
        // ObsoleteSdkInt：SDK_INT 判断已被 minSdk 覆盖、永远为真/假，
        //   保留会误导维护者，提示后应删除死分支而非放任累积。
        error += listOf("NewApi", "InlinedApi", "ObsoleteSdkInt")
        // GestureBackNavigation：已迁移到 OnBackPressedDispatcher（预测性返回），保持 error 护栏
        error += "GestureBackNavigation"
        // 这些项按需处理，先不阻断构建
        disable += listOf("MissingTranslation", "ContentDescription", "InvalidPackage")
        // AndroidGradlePluginVersion：提示「AGP 有更新版本可用」，属版本升级建议而非代码缺陷，
        // 不应拦停 release 构建；是否升级由维护者主动决定。
        disable += "AndroidGradlePluginVersion"
    }
}

// ---------------------------------------------------------------------------
// 产物命名：正式包（release）按 PocketEnv-<versionName>.apk 命名，
// 便于对外分发与版本归档；debug 包保持默认 app-debug.apk 以示区分。
// 注：AGP 9 已移除 applicationVariants，且 onVariants 里 outputFileName 不可写，
// 故把重命名挂到聚合任务 assembleRelease（每次必执行且晚于 packageRelease）：
// 先清掉同目录下旧的 PocketEnv-*.apk（规避版本升级残留），再把 app-release.apk 改名。
// versionName 配置期已静态确定，从 defaultConfig 读取。
// ---------------------------------------------------------------------------
val buildDirPath = layout.buildDirectory.get().asFile

// run 块内声明为局部变量：doLast 只捕获局部值，不捕获脚本对象（配置缓存要求）
run {
    val releaseApkDir = File(buildDirPath, "outputs/apk/release")
    val releaseApkName = "PocketEnv-${android.defaultConfig.versionName}.apk"
    // 配置期解析好的 APK 路径：doLast 里调用 file() 会引用脚本对象，配置缓存不允许
    val releaseApkSrc = File(releaseApkDir, "app-release.apk")
    val releaseApkDst = File(releaseApkDir, releaseApkName)
    tasks.configureEach {
        if (name == "assembleRelease") {
            doLast {
                // 清掉历史版本的 PocketEnv-*.apk，避免发新版后残留旧文件
                if (releaseApkDir.isDirectory) {
                    releaseApkDir.listFiles()
                        ?.filter { it.name.matches(Regex("""PocketEnv-.*\.apk""")) && it.name != releaseApkName }
                        ?.forEach { it.delete() }
                }
                if (releaseApkSrc.exists() && releaseApkSrc != releaseApkDst) {
                    releaseApkSrc.renameTo(releaseApkDst)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// EVALS 门禁：构建 debug 时强制触发，门禁失败即中断构建。
//
// `python3 -m evals gate` 是本仓库唯一权威门禁（门禁自测 + spotless + 许可清单
// + 全量单测 + 领域回归用例），退出码 0 才通过；任何一项失败都产出非 0 退出码，
// 从而阻止产出未过门禁的 debug 包。
//
// 前置条件（本机 python3 + PyYAML、已构建 site/dist）统一见 docs/RID.md，此处不再重复。
//
// 门禁内部会以子进程再次调用 ./gradlew（spotless / 许可 / 单测），与本构建同目录
// 并行运行，已实测不构成嵌套死锁；门禁对每项检查已单独限时（单测上限 30 分钟），
// 此处再设一层总超时兜底，避免异常挂起拖死构建。
// ---------------------------------------------------------------------------
tasks.register<Exec>("evalGate") {
    group = "verification"
    description = "触发 EVALS 门禁（python3 -m evals gate），失败即中断构建"
    workingDir = rootProject.projectDir
    commandLine("python3", "-m", "evals", "gate")
    // 总超时兜底：门禁内部各项检查限时合计最坏约 52 分钟，90 分钟留足余量。
    timeout.set(Duration.ofMinutes(90))
}

// 编译时强制执行 lint：打包 APK / AAB 之前先跑对应变体的 lint，
// 有 error（warningsAsErrors 打开后包含全部 warning）即中断构建。
// assembleDebug 额外依赖 evalGate：构建 debug 必须先过 EVALS 门禁。
tasks.configureEach {
    when (name) {
        "assembleDebug" -> dependsOn("lintDebug", "evalGate")
        "assembleRelease", "bundleRelease" -> dependsOn("lintRelease")
    }
}

// spotlessCheck 挂到 check 任务：CI / 本地 check 时自动校验版权文件头与代码风格
tasks.named("check") {
    dependsOn("spotlessCheck")
    // 许可清单漂移护栏：重算并与入库产物对比，防止依赖增删后清单不同步
    dependsOn("verifyLicenseReport")
}

dependencies {
    implementation(libs.termux.terminal.view)
    implementation(libs.commons.compress)
    // 内置代码编辑器：Git 管理文件树点击文件后打开，支持语法高亮、软换行与编辑保存
    implementation(libs.sora.editor)
    implementation(libs.sora.language.monarch)
    implementation(libs.monarch.language.pack)
    implementation(libs.monarch.json.loader)
    // activity 1.12+ 实现 NavigationEventDispatcherOwner，Navigation 3 的系统返回依赖它
    implementation(libs.androidx.activity)
    // Compose：BOM 统一版本（1.11.0 / Material3 1.4.0）
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // ViewModel + StateFlow：设置页许可列表的状态宿主
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    // Navigation 3：设置页内二级页（第三方许可 / 许可详情）在同一 Activity 内切换
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // SplashScreen API：启动页品牌闪屏（图标+背景），首启下载 rootfs 的宿主
    implementation(libs.androidx.core.splashscreen)
    // 协程 / 序列化：源码直接使用，显式声明避免依赖上游传递
    implementation(libs.acp.sdk)
    // SLF4J：ACP SDK 经 kotlin-logging 在运行时依赖日志门面与绑定，仅测试依赖会导致派活时 NoClassDefFoundError
    runtimeOnly(libs.slf4j.api)
    runtimeOnly(libs.slf4j.simple)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    // 偏好持久化（阶段二：SharedPreferences 替换为 DataStore）
    implementation(libs.androidx.datastore.preferences)
    // 派活任务持久化：Room + KSP 生成 DAO 实现
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    // Robolectric：JVM 上运行依赖 Android framework 的单元测试（如 SharedPreferences）
    testImplementation(libs.robolectric)
    // Mockito：mock 构造器以模拟 IO 失败等分支（如编辑器文件读写）
    testImplementation(libs.mockito.core)
    // mockk：Kotlin 友好的 mock 框架（验证调用次序等）
    testImplementation(libs.mockk)
    // SLF4J：ACP SDK 依赖的日志门面，测试用 simple 绑定
    testImplementation(libs.slf4j.api)
    testImplementation(libs.slf4j.simple)
    // Compose 测试依赖
    testImplementation(composeBom)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
}

// ---------------------------------------------------------------------------
// 第三方组件与开源许可清单
//
// 三张许可映射表 + `generateLicenseReport` 任务已外置到 `gradle/licenses.gradle.kts`，
// 此处 apply 引入（脚本内路径已显式锚定 rootProject，行为与内联时一致）。
// 依赖增删后重跑 `./gradlew generateLicenseReport` 同步清单。
// ---------------------------------------------------------------------------
apply(from = "$rootDir/gradle/licenses.gradle.kts")

// ---------------------------------------------------------------------------
// 单元测试覆盖率（JaCoCo）
//
// `jacocoTestReport` 生成 debug 单测的覆盖率报告（HTML + XML）：
//   ./gradlew jacocoTestReport
// 报告输出到 app/build/reports/jacoco/jacocoTestReport/。
// 生产代码来自 AGP 9 的 debug 编译输出；排除 R/BuildConfig/测试类等生成代码。
// ---------------------------------------------------------------------------
tasks.register<JacocoReport>("jacocoTestReport") {
    group = "verification"
    description = "生成 debug 单元测试的 JaCoCo 覆盖率报告"
    dependsOn("testDebugUnitTest")

    reports {
        xml.required = true
        html.required = true
    }

    val excludes = listOf(
        "**/R.class",
        "**/R\$*.class",
        "**/BuildConfig.*",
        "**/Manifest*.*",
        "**/*Test*.*",
        "**/licenses/**",
    )
    val classesTree = fileTree(File(buildDirPath, "intermediates/javac/debug/compileDebugJavaWithJavac/classes")) {
        exclude(excludes)
    }
    val kotlinTree = fileTree(File(buildDirPath, "tmp/kotlin-classes/debug")) {
        exclude(excludes)
    }
    sourceDirectories.setFrom(files("$projectDir/src/main/java"))
    classDirectories.setFrom(files(classesTree, kotlinTree))
    // AGP 9 单测执行数据位置，兼容两种常见输出
    executionData.setFrom(fileTree(buildDirPath) {
        include(
            listOf(
                "outputs/code-coverage/debugUnitTest/*.exec",
                "jacoco/testDebugUnitTest.exec",
                "test-results/testDebugUnitTest/*.exec",
            )
        )
    })
}
