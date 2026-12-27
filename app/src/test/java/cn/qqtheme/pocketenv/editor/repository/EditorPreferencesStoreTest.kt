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
package cn.qqtheme.pocketenv.editor.repository

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import cn.qqtheme.pocketenv.editor.model.EditorColorSchema
import cn.qqtheme.pocketenv.editor.model.EditorPreferences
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 编辑器偏好落盘：默认值、往返读写与越界收敛。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorPreferencesStoreTest {
    private val app = RuntimeEnvironment.getApplication()
    private val repository = EditorRepository(app)

    @Before
    fun clear() {
        runBlocking { Prefs(app).clear() }
    }

    @Test
    fun 未保存过时读回默认值() {
        assertEquals(EditorPreferences(), runBlocking { repository.loadPreferences() })
    }

    @Test
    fun 保存后可原样读回() {
        val saved =
            EditorPreferences(
                fontSize = 18,
                tabSize = 2,
                showLineNumbers = false,
                enableAutocomplete = false,
                colorSchema = EditorColorSchema.MONOKAI,
            )
        assertTrue(saveAndWait(saved))
        assertEquals(saved, runBlocking { repository.loadPreferences() })
    }

    @Test
    fun 只写过部分键时其余项取默认值() {
        // 存储键是契约：旧版本或手工改过的偏好可能只有字号，其余键缺失
        runBlocking { Prefs(app).update { it[intPreferencesKey("editor_font_size")] = 18 } }

        val loaded = runBlocking { repository.loadPreferences() }
        assertEquals(18, loaded.fontSize)
        assertEquals(EditorPreferences.DEFAULT_TAB_SIZE, loaded.tabSize)
        assertTrue(loaded.showLineNumbers)
        assertTrue(loaded.enableAutocomplete)
    }

    @Test
    fun 未保存过时配色按界面深浅取默认值() {
        // 界面呈浅色用 VS Code Light，深色用 VS Code Dark；用户没选过才由深浅决定
        assertEquals(EditorColorSchema.VS_CODE_LIGHT, runBlocking { repository.loadPreferences(dark = false) }.colorSchema)
        assertEquals(EditorColorSchema.VS_CODE_DARK, runBlocking { repository.loadPreferences(dark = true) }.colorSchema)
    }

    @Test
    fun 已选配色与界面深浅不匹配时回退对应默认() {
        assertTrue(saveAndWait(EditorPreferences(colorSchema = EditorColorSchema.MONOKAI)))

        // 深色配色存进浅色界面读回时回退浅色默认；深浅一致时原样保留
        assertEquals(EditorColorSchema.VS_CODE_LIGHT, runBlocking { repository.loadPreferences(dark = false) }.colorSchema)
        assertEquals(EditorColorSchema.MONOKAI, runBlocking { repository.loadPreferences(dark = true) }.colorSchema)
    }

    @Test
    fun 未知主题名读回时回退默认值() {
        runBlocking { Prefs(app).update { it[stringPreferencesKey("editor_color_schema")] = "Not A Theme" } }

        assertEquals(EditorColorSchema.VS_CODE_DARK, runBlocking { repository.loadPreferences() }.colorSchema)
    }

    @Test
    fun 越界值写入前收敛() {
        // 双指缩放后的字号 60、Tab 12 都超出收敛区间，落盘前必须收敛到 50/8
        assertTrue(saveAndWait(EditorPreferences(fontSize = 60, tabSize = 12)))
        val loaded = runBlocking { repository.loadPreferences() }
        assertEquals(50, loaded.fontSize)
        assertEquals(8, loaded.tabSize)
    }

    /** 偏好写入走进程级后台作用域，等回调再断言，避免与 DataStore 落盘竞速。 */
    private fun saveAndWait(preferences: EditorPreferences): Boolean {
        val latch = CountDownLatch(1)
        var saved = false
        repository.savePreferences(preferences) { result ->
            saved = result
            latch.countDown()
        }
        assertTrue("偏好写入超时", latch.await(5, TimeUnit.SECONDS))
        return saved
    }
}
