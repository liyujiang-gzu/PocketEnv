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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.ceil

/**
 * 浅色终端可行性：把模拟器色板切成浅色后，默认背景格不再重绘、露出 View 背景，
 * 默认文字与 ANSI 颜色仍按色板绘制。Robolectric 原生图形才能真实光栅化。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalLightRenderTest {
    @Test
    fun 浅色方案下终端白底深字且保留ANSI红色() {
        val bitmap = render(dark = false)

        assertEquals(TerminalPalette.LIGHT_BACKGROUND, bitmap.getPixel(bitmap.width - 1, bitmap.height - 1))
        assertTrue("默认文字应为深色", darkPixels(bitmap) > 0)
        assertTrue("ANSI 红色应保留", redPixels(bitmap) > 0)
        save(bitmap, "terminal-light.png")
    }

    @Test
    fun 暗夜方案下终端保持黑底浅字() {
        val bitmap = render(dark = true)

        assertEquals(TerminalPalette.DARK_BACKGROUND, bitmap.getPixel(bitmap.width - 1, bitmap.height - 1))
        assertTrue("默认文字应为浅色", lightPixels(bitmap) > 0)
        save(bitmap, "terminal-dark.png")
    }

    private fun render(dark: Boolean): Bitmap {
        val emulator =
            TerminalEmulator(
                mock(TerminalOutput::class.java),
                COLUMNS,
                ROWS,
                null,
                mock(TerminalSessionClient::class.java),
            )
        append(emulator, "pocketenv light")
        append(emulator, "\r\n")
        append(emulator, "\u001b[31mred\u001b[0m")
        TerminalPalette.apply(emulator.mColors, dark)

        val renderer = TerminalRenderer(TEXT_SIZE_PX, Typeface.MONOSPACE)
        val cellWidth = ceil(renderer.fontWidth).toInt()
        val bitmap =
            Bitmap.createBitmap(
                COLUMNS * cellWidth,
                ROWS * renderer.fontLineSpacing,
                Bitmap.Config.ARGB_8888,
            )
        val canvas = Canvas(bitmap)
        // View 背景与模拟器默认背景同色，默认背景格才会无缝露出
        canvas.drawColor(TerminalPalette.background(dark))
        renderer.render(emulator, canvas, 0, 0, -1, 0, -1)
        return bitmap
    }

    private fun append(
        emulator: TerminalEmulator,
        text: String,
    ) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        emulator.append(bytes, bytes.size)
    }

    private fun darkPixels(bitmap: Bitmap): Int = countPixels(bitmap) { luminance(it) < DARK_LUMINANCE_MAX }

    private fun lightPixels(bitmap: Bitmap): Int = countPixels(bitmap) { luminance(it) > LIGHT_LUMINANCE_MIN }

    private fun redPixels(bitmap: Bitmap): Int =
        countPixels(bitmap) { color ->
            val red = color shr 16 and 0xFF
            val green = color shr 8 and 0xFF
            val blue = color and 0xFF
            red > RED_MIN_RED && green < RED_MAX_GREEN_BLUE && blue < RED_MAX_GREEN_BLUE
        }

    private fun countPixels(
        bitmap: Bitmap,
        predicate: (Int) -> Boolean,
    ): Int {
        var count = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (predicate(bitmap.getPixel(x, y))) count++
            }
        }
        return count
    }

    private fun luminance(color: Int): Int {
        val r = color shr 16 and 0xFF
        val g = color shr 8 and 0xFF
        val b = color and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    private fun save(
        bitmap: Bitmap,
        name: String,
    ) {
        val out = File("build/poc/$name")
        out.parentFile?.mkdirs()
        out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        const val COLUMNS = 40
        const val ROWS = 6
        const val TEXT_SIZE_PX = 24

        /** 像素判定阈值：默认正文深色、暗夜正文浅色，ANSI 红需明显偏红。 */
        const val DARK_LUMINANCE_MAX = 128
        const val LIGHT_LUMINANCE_MIN = 200
        const val RED_MIN_RED = 150
        const val RED_MAX_GREEN_BLUE = 120
    }
}
