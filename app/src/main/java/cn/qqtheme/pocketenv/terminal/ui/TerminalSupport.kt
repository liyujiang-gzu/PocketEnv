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

import android.content.Context
import android.view.KeyEvent
import cn.qqtheme.pocketenv.R

/**
 * 终端页纯函数工具：会话标题与额外按键的键码映射。
 *
 * <p>自 `TerminalActivity` 抽出，供 `TerminalController` 与 JVM 单测共用，
 * 不依赖 Activity 实例。
 */
object TerminalSupport {
    /**
     * 无标题文字显示「会话N」，有标题文字显示「N. 名称 · 标题」（名称为安装任务的自定义名）。
     */
    @JvmStatic
    fun sessionLabel(
        context: Context,
        number: Int,
        name: String?,
        title: String?,
    ): String {
        val custom = name ?: ""
        val hint = title ?: ""
        if (custom.isEmpty()) {
            return if (hint.isEmpty()) {
                context.getString(R.string.terminal_session_unnamed, number)
            } else {
                context.getString(R.string.terminal_session_numbered, number, hint)
            }
        }
        val label = context.getString(R.string.terminal_session_numbered, number, custom)
        return if (hint.isEmpty()) label else label + " · " + hint
    }

    /**
     * 额外按键标签 → Android keyCode，仅含「直接发送按键」的项。
     *
     * 标签必须与 `TerminalScreen` 的 ROW1/ROW2 完全一致（尤其箭头 ←↓↑→ 无空格），
     * 否则点击会落入 default 被静默忽略。修饰键 SHIFT/CTRL/ALT 与 SIGINT 及 `/` 不在此组。
     * 返回 -1 表示不是直接发送按键的标签。
     */
    @JvmStatic
    fun extraKeyKeyCode(label: String): Int =
        when (label) {
            "ESC" -> KeyEvent.KEYCODE_ESCAPE
            "TAB" -> KeyEvent.KEYCODE_TAB
            "ENTER" -> KeyEvent.KEYCODE_ENTER
            "BKSP" -> KeyEvent.KEYCODE_DEL
            "DEL" -> KeyEvent.KEYCODE_FORWARD_DEL
            "←" -> KeyEvent.KEYCODE_DPAD_LEFT
            "↓" -> KeyEvent.KEYCODE_DPAD_DOWN
            "↑" -> KeyEvent.KEYCODE_DPAD_UP
            "→" -> KeyEvent.KEYCODE_DPAD_RIGHT
            "HOME" -> KeyEvent.KEYCODE_MOVE_HOME
            "END" -> KeyEvent.KEYCODE_MOVE_END
            else -> -1
        }

    /**
     * 返回终端目的地重新附加的会话下标：优先沿用离开前的当前会话（[previousIndex] 有效），
     * 它已被移除时回退到最后一个；没有会话返回 -1。用于从设置/编辑器等二级页返回时保持当前会话。
     */
    @JvmStatic
    fun restoreSessionIndex(
        count: Int,
        previousIndex: Int,
    ): Int =
        when {
            count <= 0 -> -1
            previousIndex in 0 until count -> previousIndex
            else -> count - 1
        }
}
