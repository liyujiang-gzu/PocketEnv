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
    fun `Given 测速顺序含重复与越界下标 When 生成尝试链 Then 去重过滤且保留首选`() {
        val attempts =
            RootfsDownloader.attempts(
                preferredSource = 2,
                customUrl = null,
                customSha256 = null,
                mirrorOrder = listOf(1, 1, 4, 4, 99, -2),
            )
        val urls = attempts.map { it.url }
        assertEquals("同一镜像不应重复出现在兜底链里", urls.distinct().size, urls.size)
        assertEquals("尝试链应覆盖全部内置源", RootfsDownloader.SOURCES.size, urls.size)
        assertEquals("首选源应排在最前", RootfsDownloader.SOURCES[2].url, urls[0])
        assertEquals("其后应按测速顺序补齐", RootfsDownloader.SOURCES[1].url, urls[1])
        assertEquals("其后应按测速顺序补齐", RootfsDownloader.SOURCES[4].url, urls[2])
        assertTrue("未出现在测速顺序的源仍应兜底", urls.contains(RootfsDownloader.SOURCES[0].url))
    }
}
