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

/**
 * 终端配色：跟随应用解析深浅。
 *
 * termux 模拟器用索引 256/257/258 表示默认前景、默认背景与光标色，0..15 是 ANSI 色板。
 * [com.termux.view.TerminalRenderer] 跳过与默认背景同色的格子，整块画布实际由
 * [com.termux.view.TerminalView] 的 View 背景呈现，故 [background] 必须与索引 257 一致。
 */
internal object TerminalPalette {
    const val INDEX_FOREGROUND = 256
    const val INDEX_BACKGROUND = 257
    const val INDEX_CURSOR = 258

    /** 画布底色：暗夜纯黑，明亮纯白，与模拟器默认背景同值。 */
    val DARK_BACKGROUND = 0xFF000000.toInt()
    val LIGHT_BACKGROUND = 0xFFFFFFFF.toInt()

    /** GitHub Light：白底深灰正文，ANSI 16 色按浅底对比度选取。 */
    val LIGHT_FOREGROUND = 0xFF1F2328.toInt()
    val LIGHT_CURSOR = 0xFF0969DA.toInt()
    val LIGHT_ANSI =
        intArrayOf(
            0xFF24292F.toInt(), // 黑
            0xFFCF222E.toInt(), // 红
            0xFF116329.toInt(), // 绿
            0xFF4D2D00.toInt(), // 黄
            0xFF0969DA.toInt(), // 蓝
            0xFF8250DF.toInt(), // 品红
            0xFF1B7C83.toInt(), // 青
            0xFF6E7781.toInt(), // 白
            0xFF57606A.toInt(), // 亮黑
            0xFFA40E26.toInt(), // 亮红
            0xFF1A7F37.toInt(), // 亮绿
            0xFF633C01.toInt(), // 亮黄
            0xFF218BFF.toInt(), // 亮蓝
            0xFFA475F9.toInt(), // 亮品红
            0xFF3192AA.toInt(), // 亮青
            0xFF8C959F.toInt(), // 亮白
        )

    fun background(dark: Boolean): Int = if (dark) DARK_BACKGROUND else LIGHT_BACKGROUND

    /** 切回浅色方案或 termux 默认（黑底白字）方案；程序之后发 OSC 改色仍可覆盖。 */
    fun apply(
        colors: TerminalColors,
        dark: Boolean,
    ) {
        colors.reset()
        if (dark) return
        LIGHT_ANSI.forEachIndexed { index, color -> colors.mCurrentColors[index] = color }
        colors.mCurrentColors[INDEX_FOREGROUND] = LIGHT_FOREGROUND
        colors.mCurrentColors[INDEX_BACKGROUND] = LIGHT_BACKGROUND
        colors.mCurrentColors[INDEX_CURSOR] = LIGHT_CURSOR
    }
}
