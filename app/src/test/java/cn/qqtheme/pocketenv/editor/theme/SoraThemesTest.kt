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
package cn.qqtheme.pocketenv.editor.theme

import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 配色收敛与 Monarch 主题映射回归。
 *
 * <p>sora-editor 的 Monarch 主题经 [io.github.rosemoe.sora.langs.monarch.MonarchColorScheme]
 * 从 VS Code 主题 JSON 解析，这里锁住「8 套配色都能构造、旧名回退按界面深浅」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoraThemesTest {
    @Before
    fun initThemes() {
        SoraThemes.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `八套配色都能构造非空 MonarchColorScheme`() {
        EditorColorSchema.entries.forEach { schema ->
            val scheme = SoraThemes.colorSchemeFor(schema)
            assertNotNull("缺主题：$schema", scheme)
        }
    }

    @Test
    fun `旧主题名回退按界面深浅`() {
        assertEquals(EditorColorSchema.DEFAULT, EditorColorSchema.fromThemeName("Nemo Dark", dark = true))
        assertEquals(EditorColorSchema.DEFAULT_LIGHT, EditorColorSchema.fromThemeName("Candy", dark = false))
    }

    @Test
    fun `同名旧主题别名迁移`() {
        assertEquals(EditorColorSchema.DRACULA, EditorColorSchema.fromThemeName("Dracula", dark = true))
    }
}
