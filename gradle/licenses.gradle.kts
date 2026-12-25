// ---------------------------------------------------------------------------
// 第三方组件与开源许可清单（由 app/build.gradle.kts 通过 apply from 引入）
//
// `generateLicenseReport` 任务：
//   1) 自动枚举 runtimeClasspath 解析出的全部依赖（含传递依赖），不会随 build.gradle 漂移；
//   2) 合并 jniLibs 原生库、随包 assets 许可等「无包管理元数据」的组件（靠下方映射表）；
//   3) 产出两份产物：
//        - app/src/main/assets/licenses/licenses.json：应用内「第三方开源许可」页读取渲染
//        - THIRD_PARTY_NOTICES.md：人工核对用的人类可读报告
//
// 许可归属严格照 README「许可协议」章节记录；无法确证的如实标 UNKNOWN，绝不臆造。
// 依赖发生增删后重跑 `./gradlew generateLicenseReport` 即可让清单与代码重新同步。
// ---------------------------------------------------------------------------

import groovy.json.JsonBuilder
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

// 全部数据结构与任务都在 afterEvaluate 内定义成局部变量：
// 1) AGP 在 afterEvaluate 阶段才创建 variant 配置；
// 2) doLast 只捕获局部变量，不会捕获脚本对象，配置缓存可正常序列化。
afterEvaluate {
    // Gradle 依赖 → 许可。key 为 "group:name"；未命中时按 group 前缀兜底；再未命中标 UNKNOWN。
    val licenseByArtifact: Map<String, Map<String, String?>> = mapOf(
        "com.termux.termux-app:terminal-view" to mapOf(
            "name" to "Termux terminal-view", "license" to "Apache-2.0",
            "homepage" to "https://github.com/termux/termux-app",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to "bundled",
        ),
        "org.apache.commons:commons-compress" to mapOf(
            "name" to "Apache Commons Compress", "license" to "Apache-2.0",
            "homepage" to "https://commons.apache.org/proper/commons-compress/",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to "bundled",
        ),
        // nemo-editor（MIT）：代码迁移完成前暂存；任务 7 随依赖一并移除
        "io.github.ma7moud3ly:nemo-editor" to mapOf(
            "name" to "Nemo Code Editor", "license" to "MIT",
            "homepage" to "https://github.com/Ma7moud3ly/nemo-editor",
            "licenseFile" to "licenses/nemo-editor-MIT.txt", "type" to null,
        ),
        "io.github.ma7moud3ly:nemo-editor-android" to mapOf(
            "name" to "Nemo Code Editor", "license" to "MIT",
            "homepage" to "https://github.com/Ma7moud3ly/nemo-editor",
            "licenseFile" to "licenses/nemo-editor-MIT.txt", "type" to null,
        ),
        "io.github.ma7moud3ly:nemo-core" to mapOf(
            "name" to "Nemo Editor Core", "license" to "MIT",
            "homepage" to "https://github.com/Ma7moud3ly/nemo-editor",
            "licenseFile" to "licenses/nemo-editor-MIT.txt", "type" to null,
        ),
        "io.github.ma7moud3ly:nemo-core-android" to mapOf(
            "name" to "Nemo Editor Core", "license" to "MIT",
            "homepage" to "https://github.com/Ma7moud3ly/nemo-editor",
            "licenseFile" to "licenses/nemo-editor-MIT.txt", "type" to null,
        ),
        // sora-editor（editor + language-monarch）为 LGPL-2.1：保留许可声明，源码可获取说明见 README 与 THIRD_PARTY_NOTICES
        "io.github.rosemoe:editor" to mapOf(
            "name" to "sora-editor", "license" to "LGPL-2.1",
            "homepage" to "https://github.com/Rosemoe/sora-editor",
            "licenseFile" to "licenses/LGPL-2.1.txt", "type" to "bundled",
        ),
        "io.github.rosemoe:language-monarch" to mapOf(
            "name" to "sora-editor language-monarch", "license" to "LGPL-2.1",
            "homepage" to "https://github.com/Rosemoe/sora-editor",
            "licenseFile" to "licenses/LGPL-2.1.txt", "type" to "bundled",
        ),
    )
    // group 前缀兜底（覆盖 activity 及其传递依赖；这些库统一 Apache-2.0）
    val licenseByGroupPrefix: Map<String, Map<String, String?>> = linkedMapOf(
        "androidx." to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://developer.android.com/jetpack/androidx",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        "org.jetbrains.kotlin." to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/JetBrains/kotlin",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        "org.jetbrains.kotlinx" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/Kotlin",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // Compose Multiplatform（nemo-editor 2.x 的传递依赖），Apache-2.0；
        // 必须排在 org.jetbrains 之前，否则会被 java-annotations 的条目兜底
        "org.jetbrains.compose" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/JetBrains/compose-multiplatform",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // 注意不带尾点：annotations 的 group 恰好是 org.jetbrains
        "org.jetbrains" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/JetBrains/java-annotations",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        "com.termux." to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/termux/termux-app",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        "org.apache.commons" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://commons.apache.org/",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // nemo-editor（MIT）：任务 7 随依赖一并移除
        "io.github.ma7moud3ly" to mapOf(
            "name" to "Nemo Code Editor", "license" to "MIT",
            "homepage" to "https://github.com/Ma7moud3ly/nemo-editor",
            "licenseFile" to "licenses/nemo-editor-MIT.txt", "type" to null,
        ),
        // monarch 语法库（dingyi222666），Apache-2.0
        "io.github.dingyi222666.monarch" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to null, "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // regex-lib（dingyi222666，oniguruma 为纯 Java joni 实现），Apache-2.0
        "io.github.dingyi222666.regex-lib" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to null, "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // jruby joni / jcodings（monarch 的正则实现，纯 Java），MIT
        "org.jruby" to mapOf(
            "name" to null, "license" to "MIT",
            "homepage" to "https://github.com/jruby/joni", "licenseFile" to "licenses/MIT.txt", "type" to null,
        ),
        // moshi（monarch 的 JSON 解析），Apache-2.0
        "com.squareup.moshi" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/square/moshi", "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // re2j（regex-lib-re2j 的纯 Java 正则实现），BSD-3-Clause（Go License）
        "com.google.re2j" to mapOf(
            "name" to null, "license" to "BSD-3-Clause",
            "homepage" to "https://github.com/google/re2j", "licenseFile" to "licenses/BSD-3-Clause.txt", "type" to null,
        ),
        "commons-" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://commons.apache.org/",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        "com.google.guava" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/google/guava",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
        // jspecify 仅提供注解，随 guava 传递引入
        "org.jspecify" to mapOf(
            "name" to null, "license" to "CC0-1.0",
            "homepage" to "https://github.com/jspecify/jspecify",
            "licenseFile" to "licenses/CC0-1.0.txt", "type" to null,
        ),
        // okio 为 androidx.datastore 的传递依赖（非 richtext 残留），统一 Apache-2.0
        "com.squareup.okio" to mapOf(
            "name" to null, "license" to "Apache-2.0",
            "homepage" to "https://github.com/square/okio",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to null,
        ),
    )

    // 非包管理组件：jniLibs 原生库 + 随包基线代码。许可照 README「许可协议」如实记录。
    val licenseBundledComponents: List<Map<String, Any?>> = listOf(
        mapOf(
            "name" to "proot (libproot.so / libprootloader.so / libprootloader32.so)", "version" to "5.1.107.105",
            "license" to "GPL-2.0", "homepage" to "https://github.com/termux/proot",
            "licenseFile" to "licenses/proot-COPYING.txt", "type" to "native",
        ),
        mapOf(
            "name" to "talloc (libtalloc.so)", "version" to null,
            "license" to "LGPL-3.0", "homepage" to "https://talloc.samba.org",
            "licenseFile" to "licenses/LGPL-3.0.txt", "type" to "native",
        ),
        mapOf(
            "name" to "android-shmem (libandroidshmem.so)", "version" to null,
            "license" to "BSD 3-Clause", "homepage" to "https://github.com/termux/libandroid-shmem",
            "licenseFile" to "licenses/android-shmem-LICENSE.txt", "type" to "native",
        ),
        mapOf(
            "name" to "Termux JNI (libtermux.so)", "version" to "0.118.0",
            "license" to "Apache-2.0", "homepage" to "https://github.com/termux/termux-app",
            "licenseFile" to "licenses/Apache-2.0.txt", "type" to "native",
        ),
        mapOf(
            "name" to "ubuntu-box (基线代码，剥离自 DSHA)", "version" to null,
            "license" to "MIT", "homepage" to "https://github.com/biyan113/ubuntu-box",
            "licenseFile" to "licenses/DSHA-LICENSE.txt", "type" to "forked",
        ),
    )

    // 用 Provider 捕获 runtimeClasspath，执行期不再直接访问 configurations（配置缓存友好）。
    // AGP 9 的 runtime classpath 按 variant 命名（无裸 runtimeClasspath）；
    // debug/release 依赖一致，取 debug 即可覆盖打包进 APK 的全部组件。
    // 声明在 resolveComponents 之前，供 generate/verify 两个任务共享。
    val debugArtifacts = configurations.named("debugRuntimeClasspath").map { configuration ->
        configuration.incoming.artifactView { }.artifacts
    }

    // 解析当前 debugRuntimeClasspath 的组件集合；由 generate/verify 两个任务共享。
    // 依赖与 logger 均显式传参，避免闭包捕获脚本的 Project（配置缓存序列化要求）。
    fun resolveComponents(
        artifacts: org.gradle.api.provider.Provider<org.gradle.api.artifacts.ArtifactCollection>,
        log: org.gradle.api.logging.Logger,
    ): List<Map<String, Any?>> {
        val components = mutableListOf<Map<String, Any?>>()
        val seen = HashSet<String>()
        artifacts.get().artifacts.forEach { result ->
            val id = result.id.componentIdentifier as? ModuleComponentIdentifier ?: return@forEach
            val key = "${id.group}:${id.module}"
            if (!seen.add(key)) return@forEach
            var meta = licenseByArtifact[key]
            if (meta == null) {
                for ((prefix, candidate) in licenseByGroupPrefix) {
                    if (id.group.startsWith(prefix)) {
                        meta = candidate
                        break
                    }
                }
            }
            if (meta == null) {
                log.lifecycle("generateLicenseReport: WARNING 未识别的依赖 $key，许可标为 UNKNOWN")
                meta = mapOf(
                    "name" to null, "license" to "UNKNOWN",
                    "homepage" to null, "licenseFile" to null, "type" to null,
                )
            }
            components += mapOf<String, Any?>(
                "name" to (meta["name"] ?: id.module),
                "version" to id.version,
                "license" to meta["license"],
                "homepage" to meta["homepage"],
                "licenseFile" to meta["licenseFile"],
                "type" to "gradle",
            )
        }
        components += licenseBundledComponents
        components.sortWith(
            compareBy<Map<String, Any?>> { it["type"].toString() }
                .thenBy { it["name"].toString().lowercase() }
        )
        return components
    }

    fun buildJson(components: List<Map<String, Any?>>): String =
        JsonBuilder(components).toPrettyString()

    fun buildMarkdown(components: List<Map<String, Any?>>): String {
        val md = StringBuilder()
        md.append("# 第三方组件与开源许可清单\n\n")
        md.append("自动生成，共 **${components.size}** 个组件。重新生成：`./gradlew generateLicenseReport`\n\n")
        md.append("| 组件 | 版本 | 许可 | 来源 | 主页 |\n|---|---|---|---|---|\n")
        components.forEach { c ->
            md.append("| ${c["name"]} | ${c["version"] ?: "—"} | ${c["license"]} | ${c["type"]} | ${c["homepage"] ?: "—"} |\n")
        }
        val unknown = components.filter { it["license"].toString().startsWith("UNKNOWN") }
        if (unknown.isNotEmpty()) {
            md.append("\n## ⚠️ 许可待确认\n\n以下组件许可无法确证，对外分发前请人工核实：\n\n")
            unknown.forEach { md.append("- **${it["name"]}**：${it["license"]}\n") }
        }
        return md.toString()
    }

    // 显式锚定到 rootProject，避免依赖 `apply from` 下 file() 以应用方项目为基准的隐式语义
    val outputFile = rootProject.file("app/src/main/assets/licenses/licenses.json")
    // Markdown 报告输出到项目根目录，与 README.md 同级，便于随源码分发查看
    val reportFile = rootProject.file("THIRD_PARTY_NOTICES.md")

    tasks.register("generateLicenseReport") {
        group = "documentation"
        description = "枚举打包进 APK 的第三方组件及其开源许可，产出 JSON（驱动应用内许可页）+ Markdown 报告"
        dependsOn("processDebugResources") // 确保 configuration 可解析
        inputs.files(debugArtifacts.map { it.artifactFiles })
        inputs.files(rootProject.file("app/jniLibs")) // 原生库变化时重新生成
        outputs.file(outputFile)
        outputs.file(reportFile)

        doLast {
            val components = resolveComponents(debugArtifacts, logger)
            // 3) 写 JSON（应用内许可页消费）
            val json = buildJson(components)
            outputFile.parentFile.mkdirs()
            if (!outputFile.exists() || outputFile.readText() != json) {
                outputFile.writeText(json)
                logger.lifecycle("generateLicenseReport: 已更新 $outputFile（${components.size} 个组件）")
            } else {
                logger.lifecycle("generateLicenseReport: 清单未变化（${components.size} 个组件）")
            }

            // 4) 写 Markdown 报告（人工核对）
            val md = buildMarkdown(components)
            reportFile.parentFile.mkdirs()
            reportFile.writeText(md)
            logger.lifecycle("generateLicenseReport: 报告已写入 $reportFile")
        }
    }

    // 清单漂移护栏：与 lockfile(--offline) / spotlessCheck 同思路。先快照当前已入库的
    // 两份许可产物，再按同一逻辑重算，若任一文件被改动则说明原文件与实际打包依赖不一致。
    // 挂到 check，CI / 本地 check 时自动校验依赖增删后是否忘了重新 generate。
    tasks.register("verifyLicenseReport") {
        group = "verification"
        description = "重算第三方许可清单并断言与已入库产物一致，防止依赖变化后清单漂移"
        dependsOn("processDebugResources") // 确保 configuration 可解析
        inputs.files(debugArtifacts.map { it.artifactFiles })
        inputs.files(rootProject.file("app/jniLibs"))
        inputs.files(outputFile, reportFile)

        doLast {
            val components = resolveComponents(debugArtifacts, logger)
            val expectedJson = buildJson(components)
            val expectedMd = buildMarkdown(components)
            val drifted = mutableListOf<String>()
            if (outputFile.exists() && outputFile.readText() != expectedJson) {
                drifted += outputFile.path
            }
            if (reportFile.exists() && reportFile.readText() != expectedMd) {
                drifted += reportFile.path
            }
            if (drifted.isNotEmpty()) {
                throw GradleException(
                    "第三方许可清单漂移：${drifted.joinToString(", ")} 与当前打包依赖不一致。\n" +
                        "请运行 ./gradlew generateLicenseReport 重新生成并提交更新后的文件。"
                )
            }
            logger.lifecycle("verifyLicenseReport: 许可清单与实际打包依赖一致")
        }
    }
}
