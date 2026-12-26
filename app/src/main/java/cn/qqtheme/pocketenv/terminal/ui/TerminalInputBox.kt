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
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import com.termux.view.TerminalView

/**
 * 终端输入宿主：包裹 [TerminalView] 并承接系统输入法连接。
 *
 * <p>上游 [TerminalView] 是 final 类且默认把输入类型设为密码样式
 * （`TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`，且不带 `TYPE_CLASS_TEXT`），多数中文输入法遇到
 * 这种类型会强制英文键盘；其内置输入连接也不支持 `setComposingText`。这里让外层容器持有
 * 焦点并返回普通文本多行输入类型 + 组词隔离的连接，终端视图本身不再获取焦点。
 */
class TerminalInputBox(
    context: Context,
    val terminalView: TerminalView,
    var shiftProvider: () -> Boolean = { false },
) : FrameLayout(context) {
    /** 供布局工具识别的单参构造：内部包裹一个空白终端视图。 */
    constructor(context: Context) : this(context, TerminalView(context, null))

    init {
        // 复用的 TerminalView 可能仍挂在旧容器上，先摘下来再挂入当前输入宿主。
        (terminalView.parent as? ViewGroup)?.removeView(terminalView)
        isFocusable = true
        isFocusableInTouchMode = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        terminalView.isFocusable = false
        terminalView.isFocusableInTouchMode = false
        addView(
            terminalView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && !hasFocus()) requestFocus()
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (terminalView.dispatchKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        // 普通文本 + 多行：让中文输入法允许切换中文并正常组词；保留禁止全屏编辑。
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN
        outAttrs.initialSelStart = 0
        outAttrs.initialSelEnd = 0
        return TerminalImeConnection(this)
    }

    /** 输入法提交文本：按码点写入终端会话（复用粘滞 Ctrl/Alt 与回车关会话逻辑）。 */
    fun sendImeCodePoint(codePoint: Int) {
        val shifted = if (shiftProvider()) Character.toUpperCase(codePoint) else codePoint
        terminalView.inputCodePoint(shifted, false, false)
    }

    /** 输入法提供的按键事件（退格、方向、回车等）转发给终端视图。 */
    fun sendImeKeyCode(keyCode: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        terminalView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        terminalView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    /** 转发输入法按键事件到终端视图（不经本容器再次分发，避免重复处理）。 */
    fun dispatchImeKeyEvent(event: KeyEvent): Boolean = terminalView.dispatchKeyEvent(event)
}

/**
 * 终端输入连接：预编辑文本只保存在本地 [TerminalImeComposer]，确认后才输出到终端。
 */
internal class TerminalImeConnection(
    private val box: TerminalInputBox,
) : BaseInputConnection(box, false) {
    private val composer = TerminalImeComposer()

    override fun setComposingText(
        text: CharSequence?,
        newCursorPosition: Int,
    ): Boolean {
        composer.setComposing(text ?: "")
        return true
    }

    override fun setComposingRegion(
        start: Int,
        end: Int,
    ): Boolean = true

    override fun finishComposingText(): Boolean {
        composer.finish().forEach(box::sendImeCodePoint)
        return true
    }

    override fun commitText(
        text: CharSequence?,
        newCursorPosition: Int,
    ): Boolean {
        composer.commit(text ?: "").forEach(box::sendImeCodePoint)
        return true
    }

    override fun deleteSurroundingText(
        beforeLength: Int,
        afterLength: Int,
    ): Boolean {
        val consumed = composer.deleteBeforeChars(beforeLength)
        val remainingBefore = (beforeLength - consumed).coerceAtLeast(0)
        repeat(remainingBefore) { box.sendImeKeyCode(KeyEvent.KEYCODE_DEL) }
        repeat(afterLength.coerceAtLeast(0)) { box.sendImeKeyCode(KeyEvent.KEYCODE_FORWARD_DEL) }
        return true
    }

    override fun deleteSurroundingTextInCodePoints(
        beforeLength: Int,
        afterLength: Int,
    ): Boolean {
        val consumed = composer.deleteBeforeCodePoints(beforeLength)
        val remainingBefore = (beforeLength - consumed).coerceAtLeast(0)
        repeat(remainingBefore) { box.sendImeKeyCode(KeyEvent.KEYCODE_DEL) }
        repeat(afterLength.coerceAtLeast(0)) { box.sendImeKeyCode(KeyEvent.KEYCODE_FORWARD_DEL) }
        return true
    }

    override fun sendKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        return box.dispatchImeKeyEvent(event)
    }

    override fun performEditorAction(editorAction: Int): Boolean {
        when (editorAction) {
            EditorInfo.IME_ACTION_DONE,
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_NEXT,
            EditorInfo.IME_ACTION_PREVIOUS,
            -> box.sendImeCodePoint('\r'.code)
            else -> return false
        }
        return true
    }

    override fun getTextBeforeCursor(
        length: Int,
        flags: Int,
    ): CharSequence {
        val text = composer.composingText
        if (text.isEmpty()) return ""
        if (length in 1 until text.length) return text.substring(text.length - length)
        return text
    }

    override fun getTextAfterCursor(
        length: Int,
        flags: Int,
    ): CharSequence = ""

    override fun getSelectedText(flags: Int): CharSequence? = null

    override fun getCursorCapsMode(reqModes: Int): Int = 0

    override fun setSelection(
        start: Int,
        end: Int,
    ): Boolean = true

    override fun closeConnection() {
        composer.clear()
        super.closeConnection()
    }
}
