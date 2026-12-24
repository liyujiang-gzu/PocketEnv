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

import com.termux.terminal.TerminalColors
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** 终端配色契约：浅色方案覆盖默认前景/背景/光标与 ANSI 色板，暗夜方案回到 termux 默认。 */
class TerminalPaletteTest {
    @Test
    fun 浅色方案写入默认前景背景光标与ANSI色板() {
        val colors = TerminalColors()

        TerminalPalette.apply(colors, dark = false)

        assertEquals(TerminalPalette.LIGHT_FOREGROUND, colors.mCurrentColors[TerminalPalette.INDEX_FOREGROUND])
        assertEquals(TerminalPalette.LIGHT_BACKGROUND, colors.mCurrentColors[TerminalPalette.INDEX_BACKGROUND])
        assertEquals(TerminalPalette.LIGHT_CURSOR, colors.mCurrentColors[TerminalPalette.INDEX_CURSOR])
        TerminalPalette.LIGHT_ANSI.forEachIndexed { index, color ->
            assertEquals("ANSI 色 $index", color, colors.mCurrentColors[index])
        }
    }

    @Test
    fun 暗夜方案恢复termux默认色板() {
        val colors = TerminalColors()
        TerminalPalette.apply(colors, dark = false)

        TerminalPalette.apply(colors, dark = true)

        assertArrayEquals(TerminalColors().mCurrentColors, colors.mCurrentColors)
        assertEquals(TerminalPalette.DARK_BACKGROUND, colors.mCurrentColors[TerminalPalette.INDEX_BACKGROUND])
    }

    @Test
    fun 画布底色与模拟器默认背景一致() {
        assertEquals(TerminalPalette.LIGHT_BACKGROUND, TerminalPalette.background(dark = false))
        assertEquals(TerminalPalette.DARK_BACKGROUND, TerminalPalette.background(dark = true))
    }
}
