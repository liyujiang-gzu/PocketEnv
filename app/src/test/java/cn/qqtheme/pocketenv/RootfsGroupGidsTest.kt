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
package cn.qqtheme.pocketenv

import cn.qqtheme.pocketenv.runtime.container.Rootfs
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rootfs.groupGids 的回归测试。
 *
 * 曾因误用 Kotlin 的 `split(":", limit = -1)`（Java 写法）抛
 * `IllegalArgumentException: Limit must be non-negative, but was -1`，
 * 而 groupGids 位于每次会话启动都会调用的 addAndroidGroups 里，导致 Ubuntu 环境无法启动。
 */
class RootfsGroupGidsTest {
    @Test
    fun `提取已有组的 gid`() {
        val content = "root:x:0:\ndaemon:x:1:\nbin:x:2:\n"
        assertEquals(setOf("0", "1", "2"), Rootfs.groupGids(content))
    }

    @Test
    fun `末尾空成员字段的组仍能取到 gid`() {
        // mail 组无成员，行尾的冒号产生一个空字段；Kotlin 默认 limit=0 保留末尾空字段
        val content = "mail:x:8:\n"
        assertEquals(setOf("8"), Rootfs.groupGids(content))
    }

    @Test
    fun `格式不全的行被忽略`() {
        // 字段数不足三个（无 gid）的行取不到 gid，不参与去重
        val content = "broken\nroot\n\n"
        assertEquals(emptySet<String>(), Rootfs.groupGids(content))
    }

    @Test
    fun `空内容返回空集合`() {
        assertEquals(emptySet<String>(), Rootfs.groupGids(""))
    }
}
