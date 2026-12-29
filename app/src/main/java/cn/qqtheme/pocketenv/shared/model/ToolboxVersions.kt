/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.shared.model

/** 工具 id 与版本号的绑定，供安装命令、设置选项、状态兜底与资源文案共用。 */
data class ToolVersion(
    val id: String,
    val version: String,
)

/**
 * 多版本工具的唯一版本契约。
 *
 * <p>宿主侧命令生成、设置页版本选项与状态解析兜底都从这里取值；资源文案只保留
 * 格式占位符，guest 脚本的版本/SHA 清单由单测交叉校验。
 */
object ToolboxVersions {
    /** Android NDK 版本目录：与 guest 脚本 `ubox-android-ndk` 的 NDK_VER 保持一致。 */
    const val ANDROID_NDK = "31.0.16996043-beta1"

    /** Node.js 官方 linux-arm64 tarball 版本（默认项在首位）。 */
    val NODE: List<ToolVersion> =
        listOf(
            ToolVersion("node", "22.24.0"),
            ToolVersion("node24", "24.24.0"),
            ToolVersion("node26", "26.15.1"),
        )

    /** 预编译 CPython 版本（默认项在首位）。 */
    val PYTHON: List<ToolVersion> =
        listOf(
            ToolVersion("python", "3.12.16"),
            ToolVersion("python313", "3.13.18"),
            ToolVersion("python314", "3.14.11"),
            ToolVersion("python315", "3.15.3"),
        )

    val NODE_DEFAULT_VERSION: String = NODE.first().version
    val PYTHON_DEFAULT_VERSION: String = PYTHON.first().version

    fun nodeVersion(id: String): String = NODE.firstOrNull { it.id == id }?.version ?: NODE_DEFAULT_VERSION

    fun pythonVersion(id: String): String = PYTHON.firstOrNull { it.id == id }?.version ?: PYTHON_DEFAULT_VERSION

    /** 展示用主次版本号（如 3.12.16 → 3.12）。 */
    fun majorMinor(version: String): String = version.substringBeforeLast('.')
}
