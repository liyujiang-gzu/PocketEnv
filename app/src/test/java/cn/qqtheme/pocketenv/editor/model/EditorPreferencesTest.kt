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
package cn.qqtheme.pocketenv.editor.model

import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 编辑器偏好：默认值、往返读写与脏数据收敛。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorPreferencesTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = Prefs(app)

    @Before
    fun clear() {
        runBlocking { prefs.clear() }
    }

    @Test
    fun 未保存过时返回默认值() {
        assertEquals(EditorPreferences(), runBlocking { EditorPreferences.load(app) })
    }

    @Test
    fun 保存后可原样读回() {
        val saved =
            EditorPreferences(
                fontSize = 18,
                tabSize = 2,
                useTabs = true,
                showLineNumbers = false,
                showIndentGuides = false,
                enableAutocomplete = false,
            )
        runBlocking { EditorPreferences.save(app, saved) }
        assertEquals(saved, runBlocking { EditorPreferences.load(app) })
    }

    @Test
    fun 越界值收敛到合法区间() {
        val dirty = EditorPreferences(fontSize = 99, tabSize = 1).normalized()
        assertEquals(50, dirty.fontSize)
        assertEquals(2, dirty.tabSize)
    }

    @Test
    fun 设置与偏好互相映射() {
        val settings = EditorPreferences(fontSize = 16, tabSize = 3, useTabs = true).toSettings()
        assertEquals(16, settings.fontSizeState.value)
        assertEquals(3, settings.tabSizeState.value)
        assertEquals(true, settings.useTabsState.value)
        assertTrue(settings.showIndentGuidesState.value)
    }
}
