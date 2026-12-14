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
package cn.qqtheme.pocketenv.terminal.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CommandStore 纯逻辑：JSON 数组编解码与坏数据回退。 */
class CommandStoreTest {
    @Test
    fun `编码空列表`() {
        assertEquals("[]", CommandStore.encode(listOf()))
    }

    @Test
    fun `编码单条命令`() {
        assertEquals("[\"cd ~/work/PocketEnv\"]", CommandStore.encode(listOf("cd ~/work/PocketEnv")))
    }

    @Test
    fun `编码多条命令`() {
        assertEquals("[\"ls\",\"pwd\"]", CommandStore.encode(listOf("ls", "pwd")))
    }

    @Test
    fun `编码转义引号反斜杠换行`() {
        val encoded = CommandStore.encode(listOf("echo \"hi\"", "a\\\\b", "x\ny"))
        assertEquals("[\"echo \\\"hi\\\"\",\"a\\\\\\\\b\",\"x\\ny\"]", encoded)
    }

    @Test
    fun `编码解码往返保持命令`() {
        val commands = listOf("cd ~/work/PocketEnv", "echo \"quoted\"", "a\\b", "x\ny", "中文")
        assertEquals(commands, CommandStore.decode(CommandStore.encode(commands)))
    }

    @Test
    fun `解码 null 返回空`() {
        assertTrue(CommandStore.decode(null).isEmpty())
    }

    @Test
    fun `解码空字符串返回空`() {
        assertTrue(CommandStore.decode("").isEmpty())
        assertTrue(CommandStore.decode("  ").isEmpty())
    }

    @Test
    fun `解码坏 JSON 返回空`() {
        assertTrue(CommandStore.decode("[1,2]").isEmpty())
        assertTrue(CommandStore.decode("{\"a\":1}").isEmpty())
        assertTrue(CommandStore.decode("[\"unterminated").isEmpty())
        assertTrue(CommandStore.decode("[\\\"bad").isEmpty())
        // 前段合法、后段非法：不得返回部分结果，须整体回退为空
        assertTrue(CommandStore.decode("[\"a\", bad]").isEmpty())
        assertTrue(CommandStore.decode("[\"a\", 1]").isEmpty())
        assertTrue(CommandStore.decode("[\"a\", \"b\"").isEmpty())
    }

    @Test
    fun `解码转义还原`() {
        assertEquals(listOf("a\"b"), CommandStore.decode("[\"a\\\"b\"]"))
        assertEquals(listOf("a\\b"), CommandStore.decode("[\"a\\\\b\"]"))
        assertEquals(listOf("x\ny"), CommandStore.decode("[\"x\\ny\"]"))
    }

    @Test
    fun `编解码控制字符往返`() {
        // 退格/换页/回车/制表与小于 0x20 的 unicode 转义都要正确往返
        val cmd = "a\bb\u000Cc\rd\te\u0001f"
        assertEquals(listOf(cmd), CommandStore.decode(CommandStore.encode(listOf(cmd))))
    }

    @Test
    fun `解码 unicode 转义还原`() {
        assertEquals(listOf("a\u0001b"), CommandStore.decode("[\"a\\u0001b\"]"))
    }

    @Test
    fun `解码末尾悬空反斜杠返回空`() {
        assertTrue(CommandStore.decode("[\"a\\").isEmpty())
    }

    @Test
    fun `解码未知转义返回空`() {
        assertTrue(CommandStore.decode("[\"a\\x\"]").isEmpty())
    }

    @Test
    fun `解码斜杠转义还原`() {
        assertEquals(listOf("a/b"), CommandStore.decode("[\"a\\/b\"]"))
    }

    @Test
    fun `解码非法 unicode 转义返回空`() {
        assertTrue(CommandStore.decode("[\"a\\uZZZZ\"]").isEmpty())
    }
}
