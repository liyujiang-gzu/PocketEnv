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
import org.junit.Test

/** 镜像测速结果排序与下载尝试顺序：最快的国内源首选，其余按测速序兜底。 */
class RootfsSpeedTestTest {
    @Test
    fun `国内源按测速降序排名且失败排后保持原顺序`() {
        val rank = RootfsDownloader.rankMirrors(listOf(100L, null, 300L, 200L, null, 50L), 6)
        assertEquals(listOf(2, 3, 0, 5, 1, 4), rank)
    }

    @Test
    fun `全部测速失败时保持内置顺序`() {
        val rank = RootfsDownloader.rankMirrors(listOf(null, null, null, null, null, null), 6)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), rank)
    }

    @Test
    fun `attempts按测速顺序补齐其余源且首选不重复`() {
        val sources = Array(4) { index -> RootfsDownloader.Source(0, "url$index", "sha$index") }
        val attempts =
            RootfsDownloader.attempts(
                preferredSource = 2,
                customUrl = null,
                customSha256 = null,
                sources = sources,
                mirrorOrder = listOf(2, 0, 3, 1),
            )
        assertEquals(listOf("url2", "url0", "url3", "url1"), attempts.map { it.url })
    }

    @Test
    fun `自定义地址仍优先于测速顺序`() {
        val sources = Array(3) { index -> RootfsDownloader.Source(0, "url$index", "sha$index") }
        val attempts =
            RootfsDownloader.attempts(
                preferredSource = 1,
                customUrl = "https://example.com/custom.tar.gz",
                customSha256 = "abc",
                sources = sources,
                mirrorOrder = listOf(1, 2, 0),
            )
        assertEquals(
            listOf("https://example.com/custom.tar.gz", "url1", "url2", "url0"),
            attempts.map { it.url },
        )
    }
}
