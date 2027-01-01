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
package cn.qqtheme.pocketenv.runtime.container

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** attempts() 对测速顺序做去重与越界过滤，不重复尝试同一镜像。 */
class RootfsAttemptsOrderTest {
    @Test
    fun 测速顺序重复与越界下标会被去重过滤() {
        val attempts =
            RootfsDownloader.attempts(
                preferredSource = 2,
                customUrl = null,
                customSha256 = null,
                mirrorOrder = listOf(1, 1, 4, 4, 99, -2),
            )
        val urls = attempts.map { it.url }
        assertEquals("同一镜像不应重复出现在兜底链里", urls.distinct().size, urls.size)
        assertEquals(RootfsDownloader.SOURCES.size, urls.size)
        // 首选在前，其后按测速顺序
        assertEquals(RootfsDownloader.SOURCES[2].url, urls[0])
        assertEquals(RootfsDownloader.SOURCES[1].url, urls[1])
        assertEquals(RootfsDownloader.SOURCES[4].url, urls[2])
        assertTrue(urls.contains(RootfsDownloader.SOURCES[0].url))
    }
}
