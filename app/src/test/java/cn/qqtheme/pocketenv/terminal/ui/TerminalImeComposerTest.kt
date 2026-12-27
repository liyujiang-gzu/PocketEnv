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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 输入法组词状态机（纯 JVM，无需 Robolectric）：预编辑隔离、提交、退格与换行归一化。 */
class TerminalImeComposerTest {
    @Test
    fun `拼音组词不产生终端输出，确认候选只提交最终文本`() {
        val composer = TerminalImeComposer()

        composer.setComposing("n")
        composer.setComposing("ni")
        composer.setComposing("nihao")
        assertTrue(composer.hasComposing)
        assertEquals("nihao", composer.composingText)

        val committed = composer.commit("你好")

        assertEquals(listOf('你'.code, '好'.code), committed)
        assertFalse(composer.hasComposing)
        assertEquals("", composer.composingText)
    }

    @Test
    fun `结束组词提交剩余预编辑文本，空组词返回空列表`() {
        val composer = TerminalImeComposer()
        composer.setComposing("abc")
        assertEquals(listOf('a'.code, 'b'.code, 'c'.code), composer.finish())
        assertTrue(composer.finish().isEmpty())
    }

    @Test
    fun `组词中退格只删除预编辑文本，并返回实际消耗数量`() {
        val composer = TerminalImeComposer()
        composer.setComposing("nihao")

        assertEquals(1, composer.deleteBeforeChars(1))
        assertEquals("niha", composer.composingText)
        assertEquals(4, composer.deleteBeforeChars(10))
        assertEquals("", composer.composingText)
        assertFalse(composer.hasComposing)
        assertEquals(0, composer.deleteBeforeChars(0))
    }

    @Test
    fun `提交换行归一化为回车`() {
        val composer = TerminalImeComposer()
        assertEquals(listOf('a'.code, '\r'.code, 'b'.code), composer.commit("a\nb"))
    }

    @Test
    fun `emoji 代理对按单个码点提交且退格不拆断`() {
        val composer = TerminalImeComposer()
        val emoji = "\uD83D\uDE00"
        assertEquals(listOf(emoji.codePointAt(0)), composer.commit(emoji))

        composer.setComposing(emoji)
        assertEquals(1, composer.deleteBeforeCodePoints(1))
        assertEquals("", composer.composingText)

        composer.setComposing(emoji)
        assertEquals(1, composer.deleteBeforeChars(1))
        assertEquals(1, composer.composingText.length)
    }

    @Test
    fun `英文普通输入提交并按码点输出`() {
        val composer = TerminalImeComposer()
        composer.setComposing("hel")
        assertEquals(listOf('h'.code, 'e'.code, 'l'.code, 'l'.code, 'o'.code, ' '.code), composer.commit("hello "))
    }
}
