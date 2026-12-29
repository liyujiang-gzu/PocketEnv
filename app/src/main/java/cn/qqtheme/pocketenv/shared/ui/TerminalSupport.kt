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
package cn.qqtheme.pocketenv.shared.ui

import android.content.Context
import android.view.KeyEvent
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.state.DialogState

/**
 * 终端会话展示纯函数工具：会话标题、额外按键键码与返回会话下标。
 *
 * <p>供终端页、项目台会话列表与 JVM 单测共用，不依赖具体 Controller/Activity。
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
     * 结束运行中会话的确认弹窗：终端页与项目台共用同一份文案与警告语义，
     * 避免两页各自构造后逐渐分叉。
     */
    @JvmStatic
    fun stopSessionConfirmDialog(
        context: Context,
        sessionLabel: String,
    ): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_stop_running_title),
            context.getString(R.string.terminal_stop_running_message, sessionLabel),
            context.getString(R.string.terminal_stop),
            danger = false,
            dismissLabel = context.getString(R.string.dialog_cancel),
            warning = true,
        )

    /** 构建完成后安装 APK 的确认弹窗：展示产物路径与大小，确认后才拉起安装器。 */
    @JvmStatic
    fun apkInstallConfirmDialog(
        context: Context,
        path: String,
        size: String,
    ): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_apk_install_title),
            context.getString(R.string.terminal_apk_install_message, path, size),
            context.getString(R.string.terminal_apk_install_confirm),
            dismissLabel = context.getString(R.string.dialog_cancel),
        )

    /** 开发服务器就绪后的访问确认弹窗：展示访问地址，确认后用内置浏览器打开。 */
    @JvmStatic
    fun devServerConfirmDialog(
        context: Context,
        url: String,
    ): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_dev_server_title),
            context.getString(R.string.terminal_dev_server_message, url),
            context.getString(R.string.terminal_dev_server_confirm),
            dismissLabel = context.getString(R.string.dialog_cancel),
        )

    /** Vite 发布构建生成 dist 后的确认弹窗：确认后才打包并导出 SD 卡。 */
    @JvmStatic
    fun distExportConfirmDialog(context: Context): DialogState.Confirm =
        DialogState.Confirm(
            context.getString(R.string.terminal_dist_export_title),
            context.getString(R.string.terminal_dist_export_message),
            context.getString(R.string.terminal_dist_export_confirm),
            dismissLabel = context.getString(R.string.dialog_cancel),
        )

    /** Vite dist 导出格式选择：复用项目导出的 tar.gz / zip 文案与选择弹窗。 */
    @JvmStatic
    fun distExportFormatDialog(context: Context): DialogState.Choose =
        DialogState.Choose(
            context.getString(R.string.project_export_format),
            listOf(
                context.getString(R.string.project_export_tar),
                context.getString(R.string.project_export_zip),
            ),
            0,
            context.getString(R.string.terminal_dist_export_confirm),
        )

    /**
     * 额外按键标签 → Android keyCode，仅含「直接发送按键」的项。
     *
     * 标签必须与 `TerminalScreen` 的 ROW1/ROW2 完全一致（尤其符号 ⏎⌫⌦ 与箭头 ←↓↑→，
     * 均为单字符、无空格），否则点击会落入 default 被静默忽略。
     * 修饰键 SHIFT/CTRL/ALT 与 SIGINT 及直接输入字符 `/`、`-` 不在此组。
     * 返回 -1 表示不是直接发送按键的标签。
     */
    @JvmStatic
    fun extraKeyKeyCode(label: String): Int =
        when (label) {
            "ESC" -> KeyEvent.KEYCODE_ESCAPE
            "TAB" -> KeyEvent.KEYCODE_TAB
            "⏎" -> KeyEvent.KEYCODE_ENTER
            "⌫" -> KeyEvent.KEYCODE_DEL
            "⌦" -> KeyEvent.KEYCODE_FORWARD_DEL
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
