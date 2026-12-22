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

import android.content.Context
import android.content.res.Configuration
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.ThemeOverride
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 闪屏主题偏好镜像：attachBaseContext 经 SharedPreferences 覆盖 uiMode，
 * 让 values-night / drawable-night 资源按应用内选择（而非系统深浅）解析。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeOverrideTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `显式暗夜覆盖为夜模式`() {
        assertEquals(
            Configuration.UI_MODE_NIGHT_YES,
            ThemeOverride.nightMaskFor(ThemeMode.DARK.name),
        )
    }

    @Test
    fun `显式明亮覆盖为日模式`() {
        assertEquals(
            Configuration.UI_MODE_NIGHT_NO,
            ThemeOverride.nightMaskFor(ThemeMode.LIGHT.name),
        )
    }

    @Test
    fun `跟随系统或缺失时不覆盖`() {
        assertNull(ThemeOverride.nightMaskFor(ThemeMode.SYSTEM.name))
        assertNull(ThemeOverride.nightMaskFor(null))
        assertNull(ThemeOverride.nightMaskFor("garbage"))
    }

    @Test
    fun `putThemeMode 同步镜像到 SharedPreferences`() =
        runBlocking {
            val prefs = Prefs(app)
            prefs.putThemeMode(ThemeMode.DARK)

            val sp = app.getSharedPreferences(ThemeMode.MIRROR_SP, Context.MODE_PRIVATE)
            assertEquals(ThemeMode.DARK.name, sp.getString(ThemeMode.MIRROR_KEY, null))
        }

    @Test
    fun `新BaseContext按镜像偏好覆盖uiMode`() {
        val prefs = Prefs(app)
        runBlocking { prefs.putThemeMode(ThemeMode.DARK) }

        val overridden = ThemeOverride.newBaseContext(app)
        val night =
            (overridden.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
        assertTrue("覆盖后应为夜模式，实际=$night", night == Configuration.UI_MODE_NIGHT_YES)
        // 只改夜间位：uiMode 其余字段（如 UI_MODE_TYPE_*）必须原样保留
        val highMask = Configuration.UI_MODE_NIGHT_MASK.inv()
        assertEquals(
            "夜间位之外的字段不应被改动",
            app.resources.configuration.uiMode and highMask,
            overridden.resources.configuration.uiMode and highMask,
        )
    }

    @Test
    fun `跟随系统时BaseContext不覆盖`() =
        runBlocking {
            val prefs = Prefs(app)
            prefs.putThemeMode(ThemeMode.SYSTEM)

            val overridden = ThemeOverride.newBaseContext(app)
            assertEquals(
                app.resources.configuration.uiMode,
                overridden.resources.configuration.uiMode,
            )
        }
}
