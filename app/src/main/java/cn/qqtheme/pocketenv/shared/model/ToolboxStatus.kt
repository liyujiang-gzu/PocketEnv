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
 * 设置页状态检测脚本的组装与输出解析，供 [Toolbox] 调用。
 */
internal object ToolboxStatus {
    /** 组装整段状态检测脚本：软件源当前值 + 全部工具 + SSH 状态。 */
    fun statusScript(): String {
        val script = StringBuilder()
        script.append(
            "grep -m1 '^URIs:' /etc/apt/sources.list.d/ubuntu.sources 2>/dev/null" +
                " | sed 's/^URIs: */" + StatusKeys.MIRROR + "=/'\n",
        )
        // 内核与发行版信息（只读展示）：uname -srm；发行版取 os-release 的 NAME + VERSION
        script.append("echo " + StatusKeys.KERNEL + " \$(uname -srm)\n")
        script.append("echo " + StatusKeys.DISTRO + " \$(. /etc/os-release 2>/dev/null && echo \"\$NAME \$VERSION\")\n")
        // npm 源用空格分隔（URL 里含 = ，不能走下面按 = 切分的那套解析）
        script.append(
            "echo " + StatusKeys.NPMREG + " \$(npm config get registry 2>/dev/null" +
                " || sed -n 's/^registry=//p' \$HOME/.npmrc 2>/dev/null | tail -1)\n",
        )
        // Node.js 默认版本：优先读显式配置，否则取当前生效的 node 版本
        script.append("echo " + StatusKeys.NODE_DEFAULT + " \$(cat /opt/node/default-version 2>/dev/null)\n")
        script.append("echo " + StatusKeys.NODE_ACTIVE + " \$(node -v 2>/dev/null)\n")
        // Python 默认版本与当前生效版本（python3 --version）
        script.append("echo " + StatusKeys.PYTHON_DEFAULT + " \$(cat /opt/python/default-version 2>/dev/null)\n")
        script.append("echo " + StatusKeys.PYTHON_ACTIVE + " \$(python3 --version 2>/dev/null)\n")
        // PyPI 源读 pip.conf 的 index-url（uv.toml 与之同步，展示以 pip 为准），同样空格分隔
        script.append(
            "echo " + StatusKeys.PYPI + " \$(grep -m1 '^index-url' \$HOME/.config/pip/pip.conf 2>/dev/null" +
                " | sed 's/^index-url[[:space:]]*=[[:space:]]*//')\n",
        )
        // GO 源读 GOPROXY（切换脚本写入 /etc/profile.d/goproxy.sh），空格分隔避免 URL 里的 =
        script.append(
            "echo " + StatusKeys.GOPROXY + " \$(grep -m1 '^export GOPROXY' /etc/profile.d/goproxy.sh 2>/dev/null" +
                " | sed -e 's/^export GOPROXY=//' -e 's/,direct\$//' -e 's/\"//g')\n",
        )
        for (section in Toolbox.ALL_SECTIONS) {
            for (tool in section.tools()) {
                script.append(tool.statusCheck()).append('\n')
            }
        }
        // SSH 状态块末尾无换行，先补齐再拼后续检测，避免两条命令粘连成语法错误
        script.append(Toolbox.SSH_STATUS_CHECKS).append('\n')
        // FFmpeg 安装状态：视频编辑连接器配置弹窗据此显示勾或下载图标
        script.append("command -v ffmpeg >/dev/null 2>&1 && echo ffmpeg=1 || echo ffmpeg=0\n")
        // Playwright 无头浏览器安装状态：~/.cache/ms-playwright 下 <browser>-* 目录存在即已安装；
        // Chromium 使用 --only-shell 时只落 chromium_headless_shell-*，需与完整版 chromium-* 一并识别
        for (browser in PLAYWRIGHT_BROWSERS) {
            val prefixes =
                if (browser == "chromium") {
                    listOf("chromium-", "chromium_headless_shell-")
                } else {
                    listOf("$browser-")
                }
            val checks =
                prefixes.joinToString(" || ") {
                    "ls -d \"" + PLAYWRIGHT_CACHE_DIR + "/$it\"* >/dev/null 2>&1"
                }
            script.append(
                "if $checks;" +
                    " then echo " + StatusKeys.PW_PREFIX + "$browser=1; else echo " + StatusKeys.PW_PREFIX + "$browser=0; fi\n",
            )
        }
        return script.toString()
    }

    /** 按行解析状态脚本输出（仅 key=value 行），工具 id → 是否已安装。 */
    fun parseInstalled(output: String): Map<String, Boolean> {
        val result = HashMap<String, Boolean>()
        for (line in output.split("\n")) {
            val split = line.indexOf('=')
            if (split <= 0) continue
            val key = line.substring(0, split)
            val value = line.substring(split + 1).trim()
            result[key] = value == "1"
        }
        return result
    }
}
