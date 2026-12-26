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

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.termux.view.TerminalView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 终端输入宿主：普通文本多行输入类型与组词隔离。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalInputBoxTest {
    private fun newBox(): TerminalInputBox {
        val app = RuntimeEnvironment.getApplication()
        return TerminalInputBox(app, TerminalView(app, null))
    }

    @Test
    fun `输入连接使用普通文本多行类型且保留禁止全屏编辑`() {
        val box = newBox()
        val attrs = EditorInfo()

        val connection = box.onCreateInputConnection(attrs)

        assertNotNull(connection)
        assertEquals(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            attrs.inputType,
        )
        assertEquals(EditorInfo.IME_FLAG_NO_FULLSCREEN, attrs.imeOptions)
        assertFalse(box.terminalView.isFocusable)
    }

    @Test
    fun `预编辑文本不立即写入并可通过 getTextBeforeCursor 查询`() {
        val box = newBox()
        val connection = box.onCreateInputConnection(EditorInfo())!!

        connection.setComposingText("ni", 1)
        assertEquals("ni", connection.getTextBeforeCursor(10, 0).toString())
        assertEquals("i", connection.getTextBeforeCursor(1, 0).toString())

        connection.commitText("你", 1)
        assertEquals("", connection.getTextBeforeCursor(10, 0).toString())
    }

    @Test
    fun `组词中退格只影响预编辑文本`() {
        val box = newBox()
        val connection = box.onCreateInputConnection(EditorInfo())!!

        connection.setComposingText("nihao", 1)
        connection.deleteSurroundingText(1, 0)

        assertEquals("niha", connection.getTextBeforeCursor(10, 0).toString())
    }
}
