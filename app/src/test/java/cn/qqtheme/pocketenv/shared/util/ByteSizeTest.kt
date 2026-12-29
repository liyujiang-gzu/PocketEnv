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

import org.junit.Assert.assertEquals
import org.junit.Test

/** 字节大小展示格式单测。 */
class ByteSizeTest {
    @Test
    fun `字节大小按单位格式化`() {
        assertEquals("0 B", ByteSize.format(0))
        assertEquals("3 B", ByteSize.format(3))
        assertEquals("2 KB", ByteSize.format(2 * 1024))
        assertEquals("1.5 MB", ByteSize.format((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.0 GB", ByteSize.format(2L * 1024 * 1024 * 1024))
    }
}
