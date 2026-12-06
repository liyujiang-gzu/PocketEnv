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

/**
 * 设置页「智能 → Agent Skills」内置技能包：语言选择、安装命令与安装检测。
 *
 * <p>全部安装到通用目录 {@code ~/.agents/skills}，Codex / Gemini / Copilot 等
 * 读取该目录的 AI Agent 可直接发现；各安装器统一用映射到该目录的通用目标
 * （codex / agents），避免逐个 agent 重复拷贝。纯数据 + 纯函数，无 Android
 * 依赖，可单元测试。
 */
class SkillPacks private constructor() {
    /** id：稳定标识；marker：通用目录下用于判断已安装的技能目录名。 */
    class Pack(
        private val id: String,
        private val marker: String,
    ) {
        fun id(): String = id

        fun marker(): String = marker
    }

    companion object {
        private val SUPERPOWERS = Pack("superpowers", "brainstorming")
        private val SUPERPOWERS_ZH = Pack("superpowers_zh", "brainstorming")
        private val BROOKS = Pack("brooks", "brooks-review")
        private val IMPECCABLE = Pack("impeccable", "impeccable")
        private val JSCPD = Pack("jscpd", "jscpd")

        private val ALL = listOf(SUPERPOWERS, SUPERPOWERS_ZH, BROOKS, IMPECCABLE, JSCPD)

        /** 英文环境用原版 superpowers，中文环境用 superpowers-zh；其余三个语言无关。 */
        @JvmStatic
        fun forLocale(language: String?): List<Pack> {
            val zh = language != null && language.startsWith("zh")
            return listOf(if (zh) SUPERPOWERS_ZH else SUPERPOWERS, BROOKS, IMPECCABLE, JSCPD)
        }

        /**
         * 确保 Node.js 可用：技能包安装器统一走 {@code npx}，但设置页直接调用 npx 不会像
         * {@code ubox-install npm} 那样自动补装 Node。这里先探测 npx，缺失时安装；安装失败则
         * 因 {@code &&} 短路，不再执行后面的 npx，避免报一堆看不懂的错。
         */
        private const val NODE_GUARD =
            "command -v npx >/dev/null 2>&1 || { echo '==> 未检测到 Node.js，先安装'; ubox-install node; }"

        /** 安装命令：统一落到通用目录 {@code ~/.agents/skills}，执行前确保 Node.js 已安装。 */
        @JvmStatic
        fun installCommand(id: String): String = NODE_GUARD + " && " + npxCommand(id)

        private fun npxCommand(id: String): String =
            when (id) {
                "superpowers" ->
                    // 原版 superpowers 无单行 npx 安装器，走 skills CLI 装整套技能到通用目录
                    "npx --yes --loglevel info skills add obra/superpowers --skill '*' -g -a codex -y"
                "superpowers_zh" ->
                    // Codex 的全局目录就是 ~/.agents/skills（与其它开放 agent 共用）
                    "npx --yes --loglevel info superpowers-zh --global --tool codex"
                "brooks" -> "npx --yes --loglevel info brooks-lint install agents"
                "impeccable" -> "npx --yes --loglevel info impeccable install -y --providers=codex --scope=global"
                "jscpd" -> "npx --yes --loglevel info skills add kucherenko/jscpd --skill jscpd -g -a codex -y"
                else -> throw IllegalArgumentException("未知技能包: " + id)
            }

        /** 安装检测脚本：每行输出 {@code skill_<id>=1/0}，供设置页状态解析。 */
        @JvmStatic
        fun statusScript(): String {
            val script = StringBuilder()
            for (pack in ALL) {
                val dir = "\$HOME/.agents/skills/" + pack.marker()
                script
                    .append("[ -d \"")
                    .append(dir)
                    .append("\" ] && echo skill_")
                    .append(pack.id())
                    .append("=1 || echo skill_")
                    .append(pack.id())
                    .append("=0\n")
            }
            return script.toString()
        }
    }
}
