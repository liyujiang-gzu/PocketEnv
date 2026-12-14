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
package cn.qqtheme.pocketenv.shared.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/** Io 流读写工具：传输计数、多段缓冲、空流边界、UTF-8 解码。 */
class IoTest {
    @Test
    fun `空流传输返回 0 且不写入`() {
        val out = ByteArrayOutputStream()
        assertEquals(0L, Io.transferTo(ByteArrayInputStream(ByteArray(0)), out))
        assertEquals(0, out.size())
    }

    @Test
    fun `传输复制全部字节含多段缓冲`() {
        // 超过内部 64KiB 缓冲，强制走多段循环
        val data = ByteArray(200_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        assertEquals(data.size.toLong(), Io.transferTo(ByteArrayInputStream(data), out))
        assertArrayEquals(data, out.toByteArray())
    }

    @Test
    fun `readAllBytes 读取完整内容`() {
        val data = "hello 中文".toByteArray(StandardCharsets.UTF_8)
        assertArrayEquals(data, Io.readAllBytes(ByteArrayInputStream(data)))
    }

    @Test
    fun `readAllBytes 空流返回空数组`() {
        assertArrayEquals(ByteArray(0), Io.readAllBytes(ByteArrayInputStream(ByteArray(0))))
    }

    @Test
    fun `UTF8 解码中文`() {
        assertEquals("中文", Io.decodeUtf8("中文".toByteArray(StandardCharsets.UTF_8)))
    }
}
