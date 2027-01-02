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
    fun `Given 国内源测速结果 When 排名 Then 按速度降序且失败排后保持原顺序`() {
        val rank = RootfsDownloader.rankMirrors(listOf(100L, null, 300L, 200L, null, 50L), 6)
        assertEquals("应按测速降序且失败源保持原顺序排后", listOf(2, 3, 0, 5, 1, 4), rank)
    }

    @Test
    fun `Given 全部测速失败 When 排名 Then 保持内置顺序`() {
        val rank = RootfsDownloader.rankMirrors(listOf(null, null, null, null, null, null), 6)
        assertEquals("全部失败时应保持内置顺序", listOf(0, 1, 2, 3, 4, 5), rank)
    }

    @Test
    fun `Given 首选源与测速顺序 When 生成尝试链 Then 其余源按序补齐且首选不重复`() {
        val sources = Array(4) { index -> RootfsDownloader.Source(0, "url$index", "sha$index") }
        val attempts =
            RootfsDownloader.attempts(
                preferredSource = 2,
                customUrl = null,
                customSha256 = null,
                sources = sources,
                mirrorOrder = listOf(2, 0, 3, 1),
            )
        assertEquals(
            "首选源应在前，其余源按测速顺序补齐且不重复",
            listOf("url2", "url0", "url3", "url1"),
            attempts.map { it.url },
        )
    }

    @Test
    fun `Given 自定义地址与测速顺序 When 生成尝试链 Then 自定义地址优先`() {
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
            "自定义地址应排在最前，其后按首选源与测速顺序补齐",
            listOf("https://example.com/custom.tar.gz", "url1", "url2", "url0"),
            attempts.map { it.url },
        )
    }
}
