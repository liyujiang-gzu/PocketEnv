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
package cn.qqtheme.pocketenv.terminal.repository

import android.content.Context
import cn.qqtheme.pocketenv.shared.util.Prefs

/**
 * 抽屉「命令与会话」里常用命令的持久化存储。
 *
 * <p>以 JSON 数组字符串存入 DataStore（Preferences 版）；编解码用纯 Kotlin 实现
 * （不依赖 android.jar 的 org.json，便于 JVM 单元测试），坏数据一律回退为空列表。
 *
 * <p>DataStore 异步：[load]/[save] 为 suspend，调用方改协程。
 */
class CommandStore(
    context: Context,
) {
    private val prefs = Prefs(context)

    suspend fun load(): List<String> = decode(prefs.string(prefs.commandJson))

    suspend fun save(commands: List<String>) {
        prefs.putString(prefs.commandJson, encode(commands))
    }

    /** 清空持久化数据（测试隔离用）。 */
    suspend fun clear() {
        prefs.clear()
    }

    companion object {
        // 包级可见：测试需引用编码格式常量
        const val PREF = "command_store"
        const val KEY = "commands"

        /** 命令列表 -> JSON 数组字符串（每条命令做 JSON 字符串转义）。 */
        @JvmStatic
        fun encode(commands: List<String>): String {
            val sb = StringBuilder("[")
            for (i in commands.indices) {
                if (i > 0) sb.append(',')
                sb.append(quote(commands[i]))
            }
            return sb.append(']').toString()
        }

        /** JSON 数组字符串 -> 命令列表；null/空/坏数据返回空列表。 */
        @JvmStatic
        fun decode(json: String?): List<String> {
            val out = ArrayList<String>()
            if (json.isNullOrBlank()) return out
            val s = json.trim()
            if (s.length < 2 || s[0] != '[' || s[s.length - 1] != ']') return out
            val inner = s.substring(1, s.length - 1)
            if (inner.isBlank()) return out
            var i = 0
            while (i < inner.length) {
                while (i < inner.length && Character.isWhitespace(inner[i])) i++
                if (i >= inner.length) break
                if (inner[i] != '"') return ArrayList() // 只接受字符串数组
                i++
                val item = StringBuilder()
                var closed = false
                while (i < inner.length) {
                    val c = inner[i]
                    if (c == '\\') {
                        if (i + 1 >= inner.length) return ArrayList()
                        val e = inner[i + 1]
                        when (e) {
                            '"' -> item.append('"')
                            '\\' -> item.append('\\')
                            '/' -> item.append('/')
                            'b' -> item.append('\b')
                            'f' -> item.append('\u000C')
                            'n' -> item.append('\n')
                            'r' -> item.append('\r')
                            't' -> item.append('\t')
                            'u' -> {
                                if (i + 5 >= inner.length) return ArrayList()
                                item.append(
                                    try {
                                        Integer.parseInt(inner.substring(i + 2, i + 6), 16).toChar()
                                    } catch (error: NumberFormatException) {
                                        return ArrayList()
                                    },
                                )
                                i += 4 // 外层再 +2，跳过 unicode 转义共 6 位
                            }
                            else -> return ArrayList()
                        }
                        i += 2
                    } else if (c == '"') {
                        closed = true
                        i++
                        break
                    } else {
                        item.append(c)
                        i++
                    }
                }
                if (!closed) return ArrayList()
                out.add(item.toString())
                while (i < inner.length && Character.isWhitespace(inner[i])) i++
                if (i >= inner.length) break
                if (inner[i] != ',') return ArrayList()
                i++
            }
            return out
        }

        /** JSON 字符串字面量（含首尾引号）。 */
        private fun quote(s: String): String {
            val sb = StringBuilder("\"")
            for (c in s) {
                when (c) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else ->
                        if (c.code < 0x20) {
                            sb.append(String.format("\\u%04x", c.code))
                        } else {
                            sb.append(c)
                        }
                }
            }
            return sb.append('"').toString()
        }
    }
}
