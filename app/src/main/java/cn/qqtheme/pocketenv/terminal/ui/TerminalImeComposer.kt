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
package cn.qqtheme.pocketenv.terminal.ui

/**
 * 软键盘输入法的组词状态机（纯 Kotlin，无 Android 依赖，便于单测）。
 *
 * <p>中文输入法在候选确认前会通过 `setComposingText` 不断更新预编辑文本，确认时再
 * `commitText`。这里把预编辑文本与终端输出隔离：确认前不向终端写任何内容，退格只删
 * 预编辑文本；确认/结束时再把最终文本转成码点序列交给终端。
 */
internal class TerminalImeComposer {
    private val composing = StringBuilder()

    /** 当前输入法预编辑（组词）文本。 */
    val composingText: String get() = composing.toString()

    val hasComposing: Boolean get() = composing.isNotEmpty()

    /** 更新预编辑文本（不写终端）。 */
    fun setComposing(text: CharSequence) {
        composing.clear()
        composing.append(text)
    }

    /**
     * 确认候选：清空预编辑文本，返回要写入终端的码点序列（换行归一化为回车）。
     *
     * <p>按 InputConnection 契约，commitText 会替换当前预编辑区：非空 [text] 直接替代
     * 预编辑内容，空 [text] 表示取消组词，两者都不再输出旧预编辑文本。
     */
    fun commit(text: CharSequence): List<Int> {
        composing.clear()
        return toTerminalCodePoints(text)
    }

    /** 结束组词：仍有预编辑文本时将其作为提交返回，否则返回空列表。 */
    fun finish(): List<Int> {
        if (composing.isEmpty()) return emptyList()
        val remaining = composing.toString()
        composing.clear()
        return toTerminalCodePoints(remaining)
    }

    /**
     * 按 UTF-16 字符数删除预编辑文本末尾（对应 deleteSurroundingText）。
     *
     * @return 实际删除的 UTF-16 字符数；不足时返回全部可删数量，调用方用
     * `beforeLength - 返回值` 决定还需向终端发送多少次退格。
     */
    fun deleteBeforeChars(count: Int): Int {
        if (count <= 0 || composing.isEmpty()) return 0
        val removed = minOf(count, composing.length)
        composing.setLength(composing.length - removed)
        return removed
    }

    /**
     * 按码点数删除预编辑文本末尾（对应 deleteSurroundingTextInCodePoints）。
     *
     * @return 实际删除的码点数（emoji 代理对按 1 个码点计）。
     */
    fun deleteBeforeCodePoints(count: Int): Int {
        if (count <= 0 || composing.isEmpty()) return 0
        var removed = 0
        repeat(count) {
            if (composing.isEmpty()) return removed
            val end = composing.length
            val codePoint = composing.codePointBefore(end)
            composing.delete(end - Character.charCount(codePoint), end)
            removed++
        }
        return removed
    }

    fun clear() {
        composing.clear()
    }

    /** 按 code point 拆分文本（正确处理中文与 emoji 代理对），并把换行统一成回车。 */
    fun toTerminalCodePoints(text: CharSequence): List<Int> {
        if (text.isEmpty()) return emptyList()
        val result = ArrayList<Int>(text.length)
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            result.add(if (codePoint == '\n'.code) '\r'.code else codePoint)
            index += Character.charCount(codePoint)
        }
        return result
    }
}
