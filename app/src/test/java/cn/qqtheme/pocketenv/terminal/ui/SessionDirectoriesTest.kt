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
import org.junit.Assert.assertNull
import org.junit.Test

/** SessionDirectories 单测：按会话记录/取回项目目录，空值不覆盖、移除后失效。 */
class SessionDirectoriesTest {
    private val dirs = SessionDirectories<String>()

    @Test
    fun `记录后按会话取回项目目录`() {
        dirs.remember("a", "/root/work/project-a")
        dirs.remember("b", "/root/work/project-b")

        assertEquals("/root/work/project-a", dirs.dirOf("a"))
        assertEquals("/root/work/project-b", dirs.dirOf("b"))
    }

    @Test
    fun `空目录不覆盖已有记录`() {
        dirs.remember("a", "/root/work/project-a")
        dirs.remember("a", null)
        dirs.remember("a", "  ")

        assertEquals("/root/work/project-a", dirs.dirOf("a"))
    }

    @Test
    fun `移除会话后不再返回目录`() {
        dirs.remember("a", "/root/work/project-a")
        dirs.forget("a")

        assertNull(dirs.dirOf("a"))
    }

    @Test
    fun `未记录的会话返回空`() {
        assertNull(dirs.dirOf("missing"))
        assertNull(dirs.dirOf(null))
    }
}
