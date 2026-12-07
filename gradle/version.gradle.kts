// ---------------------------------------------------------------------------
// 版本号三段式（由 app/build.gradle.kts 通过 apply from 引入）
//
// versionCode / versionName 的取值来源：入库的 app/version.properties。
//
//   versionCode = YY(年2位) + MM(大版本号2位) + RRRR(计数器4位，补零) → 8 位
//   versionName = "YYYY.M.RRRR"（大版本不补零，R 为同一计数器）
//   例：2026 年 / 大版本 1 / 计数 571 → versionCode=26010571，versionName="2026.1.571"
//
// 计数器 buildCounter 存于 app/version.properties：
//   - debug 构建只读，不递增；
//   - release 构建（assembleRelease / bundleRelease）成功后 +1 写回；
//   - 文件/键缺失时兜底用 git 提交数（git rev-list --count HEAD），再兜底 1。
// 大版本号 majorVersion 由人工在大版本发布时维护（v1→1、v2→2）。
//
// 对外契约：算好的 versionCodeValue(Int) / versionNameValue(String) 通过 project extra
// 属性暴露，主脚本 apply 本文件后用 `extra["versionCodeValue"]` 读取。
// ---------------------------------------------------------------------------

import java.time.LocalDate
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean

val versionPropsFile = rootProject.file("app/version.properties")

fun loadBuildCounter(): Long {
    if (versionPropsFile.exists()) {
        runCatching {
            val props = Properties()
            versionPropsFile.inputStream().use { props.load(it) }
            props.getProperty("buildCounter")?.trim()?.toLongOrNull()
        }.getOrNull()?.let { return it }
    }
    // 兜底：git 提交数（非 git 环境或命令失败再退回 1）
    val gitCount = runCatching {
        providers.exec {
            commandLine("git", "rev-list", "--count", "HEAD")
        }.standardOutput.asText.get().trim().toLongOrNull()
    }.getOrNull()
    return gitCount ?: 1L
}

val buildCounter: Long = loadBuildCounter()
val buildYear: Int = LocalDate.now().year
val buildMajor: Int = run {
    if (versionPropsFile.exists()) {
        runCatching {
            val props = Properties()
            versionPropsFile.inputStream().use { props.load(it) }
            props.getProperty("majorVersion")?.trim()?.toIntOrNull()
        }.getOrNull()
    } else {
        null
    }
} ?: 1

// YY + MM + RRRR：年取后两位，大版本与计数器各占 2/4 位（计数器补零到 4 位）
val versionCodeValue: Int =
    (buildYear % 100) * 1_000_000 + (buildMajor % 100) * 10_000 + (buildCounter % 10_000).toInt()
val versionNameValue: String = "$buildYear.$buildMajor.$buildCounter"

// 暴露给主脚本（app/build.gradle.kts）读取
extra["versionCodeValue"] = versionCodeValue
extra["versionNameValue"] = versionNameValue

// ---------------------------------------------------------------------------
// release 构建成功后递增计数器并写回 app/version.properties（debug 只读，不挂此逻辑）。
// 同一次构建里 assembleRelease / bundleRelease 可能都在任务图内，用本构建会话内的
// bumped 标记保证只递增一次。
// 配置缓存要求：doLast 只捕获 run 块内的局部值，不捕获脚本级函数/属性（否则无法序列化）。
// 注：本次构建产物用的仍是递增前的 versionName（配置期已定），写回值供下一次构建使用。
// ---------------------------------------------------------------------------
run {
    val propsFile = versionPropsFile
    val prevCounter = buildCounter
    val major = buildMajor
    val bumped = AtomicBoolean(false)
    // 只改键值行、保留文件头部注释：Properties.store() 会清掉注释，故按文本行替换。
    fun updateKeyValue(text: String, key: String, value: String): String =
        if (Regex("^$key=.*$", RegexOption.MULTILINE).containsMatchIn(text)) {
            text.replace(Regex("^$key=.*$", RegexOption.MULTILINE), "$key=$value")
        } else {
            text.trimEnd('\n') + "\n$key=$value\n"
        }

    tasks.configureEach {
        if (name == "assembleRelease" || name == "bundleRelease") {
            doLast {
                if (!bumped.compareAndSet(false, true)) return@doLast
                val existing = if (propsFile.exists()) propsFile.readText() else ""
                val current = Regex("^buildCounter=(\\d+)$", RegexOption.MULTILINE)
                    .find(existing)?.groupValues?.get(1)?.toLongOrNull() ?: prevCounter
                var text = existing
                text = updateKeyValue(text, "majorVersion", major.toString())
                text = updateKeyValue(text, "buildCounter", (current + 1).toString())
                propsFile.writeText(text)
            }
        }
    }
}
