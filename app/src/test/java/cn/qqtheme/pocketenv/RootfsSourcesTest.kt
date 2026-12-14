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

import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内置 rootfs 下载源的金规校验（Java→Kotlin 迁移删除后补回）。
 *
 * <p>源列表是「下载底座」：改动镜像 URL 或 SHA 会静默影响/危害所有下载。这里固定校验
 * 源数量、排序、同源同哈希与 URL 规约，防止重构时意外增删/改动源而不自知。
 */
class RootfsSourcesTest {
    @Test
    fun 内置源按序为国内镜像并官方兜底() {
        val expected =
            intArrayOf(
                R.string.source_qlu,
                R.string.source_nju,
                R.string.source_nyist,
                R.string.source_tuna,
                R.string.source_huawei,
                R.string.source_aliyun,
                R.string.source_official,
            )
        assertEquals("源数量不应随意增减", expected.size, RootfsDownloader.SOURCES.size)
        for (i in expected.indices) {
            assertEquals(
                "第 $i 个源的显示名资源应保持排序",
                expected[i],
                RootfsDownloader.SOURCES[i].nameRes,
            )
        }
    }

    @Test
    fun 所有内置源指向同一rootfs且哈希一致() {
        val sha = RootfsDownloader.SOURCES[0].sha256
        assertTrue("SHA 不应为空", sha.isNotBlank())
        for (source in RootfsDownloader.SOURCES) {
            assertTrue("URL 应为 https：${source.url}", source.url.startsWith("https://"))
            assertTrue(
                "URL 应指向固定 rootfs：${source.url}",
                source.url.endsWith("/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"),
            )
            assertEquals("所有源应指向同一 rootfs 同哈希", sha, source.sha256)
        }
    }
}
