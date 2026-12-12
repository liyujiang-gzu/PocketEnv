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
package dev.ubox.pocketenv.model

import android.content.Context
import dev.ubox.pocketenv.R

/**
 * 直装工具的下载源。
 *
 * <p>[url] 可以是目录基地址，也可以是完整文件地址：guest 安装脚本会把用户选中的源
 * 插到内置回退列表最前面，下载或固定 SHA-256 校验失败时自动换下一个源。
 * 自定义地址走同一通道，因此这里不区分内置源与自定义源。
 */
class ToolSource(
    @JvmField val id: String,
    @JvmField val labelRes: Int,
    @JvmField val url: String,
) {
    /** 弹窗条目第一行文案。 */
    fun label(context: Context): String = context.getString(labelRes)

    companion object {
        private val NODE =
            arrayOf(
                ToolSource("npmmirror", R.string.mirror_npm_alibaba, "https://npmmirror.com/mirrors/node"),
                ToolSource("tencent", R.string.mirror_tencent, "https://mirrors.cloud.tencent.com/nodejs-release"),
                ToolSource("official", R.string.source_official, "https://nodejs.org/dist"),
            )

        private val GO =
            arrayOf(
                ToolSource("go_cn", R.string.source_go_cn, "https://golang.google.cn/dl"),
                ToolSource("aliyun", R.string.source_aliyun, "https://mirrors.aliyun.com/golang"),
                ToolSource("official", R.string.source_official, "https://go.dev/dl"),
            )

        private val GRADLE =
            arrayOf(
                ToolSource("tencent", R.string.mirror_tencent, "https://mirrors.cloud.tencent.com/gradle"),
                ToolSource("huawei", R.string.source_huawei, "https://mirrors.huaweicloud.com/gradle"),
                ToolSource("official", R.string.source_official, "https://services.gradle.org/distributions"),
            )

        private val UV =
            arrayOf(
                ToolSource(
                    "ghproxy",
                    R.string.source_ghproxy,
                    "https://gh-proxy.com/https://github.com/astral-sh/uv/releases/download",
                ),
                ToolSource(
                    "ghproxy_backup",
                    R.string.source_ghproxy_backup,
                    "https://ghproxy.net/https://github.com/astral-sh/uv/releases/download",
                ),
                ToolSource(
                    "official",
                    R.string.source_official,
                    "https://github.com/astral-sh/uv/releases/download",
                ),
            )

        private val RUST =
            arrayOf(
                ToolSource("rsproxy", R.string.source_rsproxy, "https://rsproxy.cn/rustup-init.sh"),
                ToolSource("official", R.string.source_official, "https://sh.rustup.rs"),
            )

        private val ANDROID_SDK =
            arrayOf(
                ToolSource("tencent", R.string.mirror_tencent, "https://mirrors.cloud.tencent.com/AndroidSDK"),
                ToolSource("google", R.string.source_android_google, "https://dl.google.com/android/repository"),
            )

        /** 工具的下载源；返回空数组表示安装前不需要选源（apt/npm/内置脚本等）。 */
        @JvmStatic
        fun forTool(
            kind: Toolbox.Kind,
            id: String,
        ): Array<ToolSource> =
            when {
                kind == Toolbox.Kind.NODE -> NODE
                kind == Toolbox.Kind.GO -> GO
                kind == Toolbox.Kind.GRADLE -> GRADLE
                kind == Toolbox.Kind.UV -> UV
                kind == Toolbox.Kind.ANDROID_SDK -> ANDROID_SDK
                kind == Toolbox.Kind.CURL && id == "rust" -> RUST
                else -> emptyArray()
            }

        /**
         * 校验用户输入的自定义地址：只接受带主机名的 http/https 绝对地址。
         * 地址内容是否为目标产物由 guest 脚本按固定 SHA-256 与版本自检兜底。
         */
        @JvmStatic
        fun isHttpUrl(value: String): Boolean =
            try {
                val uri = java.net.URI(value)
                (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrEmpty()
            } catch (error: Exception) {
                false
            }
    }
}
