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

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalViewClient

internal fun terminalViewClient(c: TerminalController): TerminalViewClient =
    object : TerminalViewClient {
        override fun onScale(scale: Float): Float = c.applyTextScale(scale)

        override fun onSingleTapUp(e: MotionEvent) {
            c.showKeyboard()
        }

        override fun shouldBackButtonBeMappedToEscape(): Boolean = false

        override fun shouldEnforceCharBasedInput(): Boolean = true

        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

        override fun isTerminalViewSelected(): Boolean = true

        override fun copyModeChanged(copyMode: Boolean) {}

        override fun onKeyDown(
            keyCode: Int,
            e: KeyEvent,
            session: TerminalSession,
        ): Boolean {
            if (keyCode == KeyEvent.KEYCODE_ENTER && c.closeIfFinished(session)) return true
            return false
        }

        override fun onKeyUp(
            keyCode: Int,
            e: KeyEvent,
        ): Boolean = false

        override fun onLongPress(event: MotionEvent): Boolean = false

        // 与 Termux 一致：读取即消费，粘滞键只作用于下一次按键
        override fun readControlKey(): Boolean = c.readModifier(ModifierKey.CONTROL)

        override fun readAltKey(): Boolean = c.readModifier(ModifierKey.ALT)

        override fun readShiftKey(): Boolean = c.readModifier(ModifierKey.SHIFT)

        override fun readFnKey(): Boolean = false

        override fun onCodePoint(
            codePoint: Int,
            ctrlDown: Boolean,
            session: TerminalSession,
        ): Boolean = (codePoint == '\r'.code || codePoint == '\n'.code) && c.closeIfFinished(session)

        override fun onEmulatorSet() {
            // 模拟器随会话挂载/尺寸确定而创建：按当前界面深浅初始化终端色板。
            c.applyTerminalTheme()
        }

        override fun logError(
            tag: String,
            message: String,
        ) {
            Log.e(tag, message)
        }

        override fun logWarn(
            tag: String,
            message: String,
        ) {
            Log.w(tag, message)
        }

        override fun logInfo(
            tag: String,
            message: String,
        ) {
            Log.i(tag, message)
        }

        override fun logDebug(
            tag: String,
            message: String,
        ) {}

        override fun logVerbose(
            tag: String,
            message: String,
        ) {}

        override fun logStackTraceWithMessage(
            tag: String,
            message: String,
            e: Exception,
        ) {
            Log.e(tag, message, e)
        }

        override fun logStackTrace(
            tag: String,
            e: Exception,
        ) {
            Log.e(tag, "error", e)
        }
    }

internal fun terminalSessionClient(
    c: TerminalController,
    activity: Activity,
): TerminalSessionClient =
    object : SilentSessionClient() {
        override fun onTextChanged(session: TerminalSession) {
            c.onSessionTextChanged(session)
        }

        override fun onTitleChanged(session: TerminalSession) {
            c.onSessionTitleChanged(session)
        }

        override fun onSessionFinished(session: TerminalSession) {
            c.onSessionFinished(session)
        }

        override fun onCopyTextToClipboard(
            session: TerminalSession,
            text: String,
        ) {
            copyToTerminalClipboard(activity, text)
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            if (session == null) return
            pasteFromTerminalClipboard(activity, session)
        }

        override fun onColorsChanged(session: TerminalSession) {
            c.invalidateIfCurrent(session)
        }
    }

/** 将终端文本写入系统剪贴板（额外按键复制与文本选择复制共用）；空文本不覆盖剪贴板。 */
internal fun copyToTerminalClipboard(
    activity: Activity,
    text: String,
) {
    if (text.isEmpty()) return
    activity
        .getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("terminal", text))
}

/** 将系统剪贴板文本粘贴到终端会话（额外按键粘贴与 Termux 长按粘贴共用）。 */
internal fun pasteFromTerminalClipboard(
    activity: Activity,
    session: TerminalSession,
): Boolean {
    val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip ?: return false
    if (clip.itemCount == 0) return false
    val text =
        clip
            .getItemAt(0)
            .coerceToText(activity)
            ?.toString()
            .orEmpty()
    if (text.isEmpty()) return false
    val emulator = session.emulator ?: return false
    emulator.paste(text)
    return true
}
