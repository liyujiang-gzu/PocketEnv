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

/** shell 参数拼接的统一工具，避免各处自行转义导致策略漂移。 */
object Shell {
    /** 用 POSIX 单引号包裹参数，内部的 `'` 转义为 `'\''`。 */
    @JvmStatic
    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /**
     * 把命令片段拆成 argv：支持单/双引号与反斜杠转义，供配置文件型 MCP 宿主使用。
     * 输入是已生成的 shell 命令，因此需与 [quote] 的转义规则配套。
     */
    @JvmStatic
    fun words(command: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var escaped = false
        var hasToken = false
        for (ch in command) {
            if (escaped) {
                current.append(ch)
                escaped = false
                hasToken = true
                continue
            }
            if (quote != null) {
                if (ch == quote) {
                    quote = null
                } else if (quote == '"' && ch == '\\') {
                    escaped = true
                } else {
                    current.append(ch)
                }
                hasToken = true
                continue
            }
            when {
                ch == '\\' -> {
                    escaped = true
                    hasToken = true
                }
                ch == '\'' || ch == '"' -> {
                    quote = ch
                    hasToken = true
                }
                ch.isWhitespace() -> {
                    if (hasToken) {
                        result.add(current.toString())
                        current.clear()
                        hasToken = false
                    }
                }
                else -> {
                    current.append(ch)
                    hasToken = true
                }
            }
        }
        if (hasToken) result.add(current.toString())
        return result
    }
}
