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

import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 更新元信息：版本比较与字段读取。 */
class UpdateMetaTest {
    private fun meta(versionCode: Int): UpdateMeta =
        UpdateMeta(
            versionCode,
            "1.0.0",
            "说明",
            "https://gitee.com/example/releases",
            "https://github.com/example/releases",
        )

    @Test
    fun `远端更高时判定有新版本`() {
        assertTrue(meta(2026200).isNewer(2026100))
    }

    @Test
    fun `版本相同时判定无新版本`() {
        assertFalse(meta(2026100).isNewer(2026100))
    }

    @Test
    fun `远端更低时判定无新版本`() {
        assertFalse(meta(2026000).isNewer(2026100))
    }

    @Test
    fun `字段能被原样读取`() {
        val m = meta(2026200)
        assertEquals(2026200, m.versionCode())
        assertEquals("1.0.0", m.versionName())
        assertEquals("说明", m.releaseNotes())
        assertEquals("https://gitee.com/example/releases", m.releaseUrlGitee())
        assertEquals("https://github.com/example/releases", m.releaseUrlGithub())
    }
}
