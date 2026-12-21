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

import android.content.ClipData
import android.content.ClipboardManager
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalViewClient

internal fun terminalViewClient(c: TerminalController): TerminalViewClient =
    object : TerminalViewClient {
        override fun onScale(scale: Float): Float {
            if (scale < 0.9f || scale > 1.1f) {
                val step =
                    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, c.activity.resources.displayMetrics).toInt()
                val min = step * 6
                val max = step * 32
                c.textSize = maxOf(min, minOf(max, c.textSize + (if (scale > 1f) step else -step)))
                c.terminalView.setTextSize(c.textSize)
                return 1.0f
            }
            return scale
        }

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
        override fun readControlKey(): Boolean {
            val value = c.ctrlDown
            if (value) {
                c.ctrlDown = false
                c.refreshModifiers()
            }
            return value
        }

        override fun readAltKey(): Boolean {
            val value = c.altDown
            if (value) {
                c.altDown = false
                c.refreshModifiers()
            }
            return value
        }

        override fun readShiftKey(): Boolean {
            val value = c.shiftDown
            if (value) {
                c.shiftDown = false
                c.refreshModifiers()
            }
            return value
        }

        override fun readFnKey(): Boolean = false

        override fun onCodePoint(
            codePoint: Int,
            ctrlDown: Boolean,
            session: TerminalSession,
        ): Boolean = (codePoint == '\r'.code || codePoint == '\n'.code) && c.closeIfFinished(session)

        override fun onEmulatorSet() {}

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

internal fun terminalSessionClient(c: TerminalController): TerminalSessionClient =
    object : SilentSessionClient() {
        override fun onTextChanged(session: TerminalSession) {
            if (session == c.terminalView.currentSession) c.terminalView.onScreenUpdated()
        }

        override fun onTitleChanged(session: TerminalSession) {
            if (session == c.terminalView.currentSession) c.updateTitle()
        }

        override fun onSessionFinished(session: TerminalSession) {
            if (session == c.terminalView.currentSession) c.updateTitle()
            if (session == c.installAfterBuildSession) {
                c.installAfterBuildSession = null
                c.installBuiltApk(session.emulator?.screen?.getTranscriptText() ?: "")
            }
            c.refreshSessions()
        }

        override fun onCopyTextToClipboard(
            session: TerminalSession,
            text: String,
        ) {
            c.activity
                .getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("terminal", text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val clip = c.activity.getSystemService(ClipboardManager::class.java).primaryClip ?: return
            if (clip.itemCount == 0 || session == null) return
            val text = clip.getItemAt(0).coerceToText(c.activity)
            if (text != null && session.emulator != null) {
                session.emulator.paste(text.toString())
            }
        }

        override fun onColorsChanged(session: TerminalSession) {
            if (session == c.terminalView.currentSession) c.terminalView.invalidate()
        }
    }
