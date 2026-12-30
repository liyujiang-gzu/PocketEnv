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

/**
 * 直装工具的下载源。
 *
 * <p>[url] 可以是目录基地址，也可以是完整文件地址。Node.js / Python 选中后只使用该源，
 * 下载或固定 SHA-256 校验失败即中止，不切换其它兜底源；其余直装工具会把选中的源
 * 插到内置回退列表最前面，失败时自动换下一个源。
 * 自定义地址走同一通道，因此这里不区分内置源与自定义源。
 * 文案渲染（label）在 UI 层（`ui.MirrorUi`）经 Context 取资源。
 */
class ToolSource(
    @JvmField val id: String,
    /** 标签的 string 资源 key，由 UI 层映射到资源 id。 */
    @JvmField val labelKey: String,
    @JvmField val url: String,
) {
    companion object {
        private val NODE =
            arrayOf(
                ToolSource("npmmirror", "mirror_npm_alibaba", "https://npmmirror.com/mirrors/node"),
                ToolSource("tuna", "mirror_tuna", "https://mirrors.tuna.tsinghua.edu.cn/nodejs-release"),
                ToolSource("ustc", "mirror_ustc", "https://mirrors.ustc.edu.cn/node"),
                ToolSource("aliyun", "mirror_aliyun", "https://mirrors.aliyun.com/nodejs-release"),
                ToolSource("tencent", "mirror_tencent", "https://mirrors.cloud.tencent.com/nodejs-release"),
                ToolSource("official", "source_official", "https://nodejs.org/dist"),
            )

        private val PYTHON =
            arrayOf(
                ToolSource(
                    "ustc",
                    "mirror_ustc",
                    "https://mirrors.ustc.edu.cn/github-release/astral-sh/python-build-standalone/20261215",
                ),
                ToolSource(
                    "nju",
                    "mirror_nju",
                    "https://mirrors.nju.edu.cn/github-release/astral-sh/python-build-standalone/20261215",
                ),
                ToolSource(
                    "official",
                    "source_official",
                    "https://github.com/astral-sh/python-build-standalone/releases/download/20261215",
                ),
            )

        private val GO =
            arrayOf(
                ToolSource("go_cn", "source_go_cn", "https://golang.google.cn/dl"),
                ToolSource("aliyun", "source_aliyun", "https://mirrors.aliyun.com/golang"),
                ToolSource("official", "source_official", "https://go.dev/dl"),
            )

        private val GRADLE =
            arrayOf(
                ToolSource("tencent", "mirror_tencent", "https://mirrors.cloud.tencent.com/gradle"),
                ToolSource("huawei", "source_huawei", "https://mirrors.huaweicloud.com/gradle"),
                ToolSource("official", "source_official", "https://services.gradle.org/distributions"),
            )

        private val RUST =
            arrayOf(
                ToolSource("rsproxy", "source_rsproxy", "https://rsproxy.cn/rustup-init.sh"),
                ToolSource("official", "source_official", "https://sh.rustup.rs"),
            )

        /**
         * Playwright 浏览器二进制下载源（配置菜单用）。
         * 安装不下载浏览器，故不进 [forTool]；official 的 url 为空表示不注入
         * PLAYWRIGHT_DOWNLOAD_HOST、直连官方 CDN。
         */
        @JvmField
        val PLAYWRIGHT_MIRRORS =
            arrayOf(
                ToolSource("npmmirror", "mirror_npm_alibaba", "https://cdn.npmmirror.com/binaries/playwright"),
                ToolSource("official", "source_official", ""),
            )

        private val ANDROID_SDK =
            arrayOf(
                ToolSource("tencent", "mirror_tencent", "https://mirrors.cloud.tencent.com/AndroidSDK"),
                ToolSource("google", "source_android_google", "https://dl.google.com/android/repository"),
            )

        /** 工具的下载源；返回空数组表示安装前不需要选源（apt/npm/内置脚本等）。 */
        @JvmStatic
        fun forTool(
            kind: Toolbox.Kind,
            id: String,
        ): Array<ToolSource> =
            when {
                kind == Toolbox.Kind.NODE -> NODE
                kind == Toolbox.Kind.PYTHON -> PYTHON
                kind == Toolbox.Kind.GO -> GO
                kind == Toolbox.Kind.GRADLE -> GRADLE
                kind == Toolbox.Kind.ANDROID_SDK -> ANDROID_SDK
                kind == Toolbox.Kind.ANDROID_NDK -> ANDROID_SDK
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
