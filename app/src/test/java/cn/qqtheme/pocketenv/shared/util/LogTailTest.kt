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

/** 日志尾部合并单测：错误信息已含输出时不重复追加。 */
class LogTailTest {
    @Test
    fun `错误信息已包含日志尾部时不重复追加`() {
        val message = "执行失败：exit 1\nremote: rejected\nfatal: Authentication failed"
        val tail = "remote: rejected\nfatal: Authentication failed"
        assertEquals(message, mergeLogTail(message, tail))
    }

    @Test
    fun `错误信息不含日志尾部时追加到末尾`() {
        assertEquals("执行失败：exit 1\n\nremote: rejected", mergeLogTail("执行失败：exit 1", "remote: rejected"))
    }

    @Test
    fun `日志尾部为空或仅空白时保持错误信息`() {
        assertEquals("执行失败", mergeLogTail("执行失败", ""))
        assertEquals("执行失败", mergeLogTail("执行失败\n", "  \n"))
    }
}
