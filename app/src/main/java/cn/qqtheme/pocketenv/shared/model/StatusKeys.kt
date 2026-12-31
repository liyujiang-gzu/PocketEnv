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
 * 设置页状态脚本的键名：生产者（[ToolboxStatus.statusScript]、[Toolbox.SSH_STATUS_CHECKS]、
 * [CjkFonts.statusScript]、[SkillPacks.statusScript]）与消费者（设置页解析）共用同一来源，
 * 改键名只需改这里，避免两侧字面量漂移后 UI 静默显示为空。
 */
object StatusKeys {
    /** 软件源地址（`mirror=...` 行）。 */
    const val MIRROR = "mirror"

    /** 内核信息（`kernel <uname -srm>` 行，空格分隔）。 */
    const val KERNEL = "kernel"

    /** 发行版信息（`distro <NAME VERSION>` 行，空格分隔）。 */
    const val DISTRO = "distro"

    /** npm 源（`npmreg <url>` 行，空格分隔，URL 含 `=`）。 */
    const val NPMREG = "npmreg"

    /** Node.js 默认版本（`nodedefault <version>` 行）。 */
    const val NODE_DEFAULT = "nodedefault"

    /** Node.js 当前生效版本（`nodeactive v<version>` 行）。 */
    const val NODE_ACTIVE = "nodeactive"

    /** Python 默认版本（`pythondefault <version>` 行）。 */
    const val PYTHON_DEFAULT = "pythondefault"

    /** Python 当前生效版本（`pythonactive Python <version>` 行）。 */
    const val PYTHON_ACTIVE = "pythonactive"

    /** PyPI 源（`pypi <url>` 行，空格分隔）。 */
    const val PYPI = "pypi"

    /** Go 代理（`goproxy <url>` 行，空格分隔）。 */
    const val GOPROXY = "goproxy"

    /** SSH 公钥数量（`sshkeys=<n>` 行）。 */
    const val SSHKEYS = "sshkeys"

    /** 技能包状态前缀（`skill_<id>=1/0`）。 */
    const val SKILL_PREFIX = "skill_"

    /** 中日韩字体状态前缀（`font_<id>=1/0`）。 */
    const val FONT_PREFIX = "font_"

    /** Playwright 浏览器状态前缀（`pw_<browser>=1/0`）。 */
    const val PW_PREFIX = "pw_"
}
