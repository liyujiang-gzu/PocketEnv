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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import cn.qqtheme.pocketenv.shared.ui.ANSI_COLORS
import cn.qqtheme.pocketenv.shared.ui.ansiLogString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CLI 日志的 ANSI SGR 解析：颜色、加粗、复位与扩展参数跳过。 */
class AnsiTextTest {
    private val default = Color(0xFF123456)

    @Test
    fun `无转义序列时原样输出并使用默认色`() {
        val styled = ansiLogString("hello", default)
        assertEquals("hello", styled.text)
        assertEquals(
            default,
            styled.spanStyles
                .single()
                .item.color,
        )
    }

    @Test
    fun `解析前景色并在复位后恢复默认色`() {
        val styled = ansiLogString("a\u001B[31mb\u001B[0mc", default)
        assertEquals("abc", styled.text)
        val red = styled.spanStyles.first { it.start == 1 && it.end == 2 }
        assertEquals(ANSI_COLORS[1], red.item.color)
        val tail = styled.spanStyles.last()
        assertEquals(default, tail.item.color)
    }

    @Test
    fun `加粗生效且真彩色参数不会被误认成样式码`() {
        val styled = ansiLogString("\u001B[1;38;2;1;2;3mX\u001B[22mY", default)
        assertEquals("XY", styled.text)
        val bold = styled.spanStyles.first()
        assertEquals(FontWeight.Bold, bold.item.fontWeight)
        assertEquals(default, bold.item.color)
        assertNull(
            styled.spanStyles
                .last()
                .item.fontWeight,
        )
    }
}
