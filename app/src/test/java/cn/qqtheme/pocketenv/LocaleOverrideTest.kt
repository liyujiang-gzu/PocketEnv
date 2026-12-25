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
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.util.LocaleOverride
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 界面语言偏好镜像与 locale 覆盖：attachBaseContext 同步读、运行时更新 Application 资源。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocaleOverrideTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        clearMirror()
        LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
    }

    @After
    fun tearDown() {
        clearMirror()
        LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
    }

    private fun clearMirror() {
        app
            .getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        app
            .getSharedPreferences(ThemeMode.MIRROR_SP, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `跟随系统与非法值解析为 SYSTEM`() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromName(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromName("garbage"))
        assertEquals(AppLanguage.EN, AppLanguage.fromName(AppLanguage.EN.name))
        assertEquals(AppLanguage.ZH, AppLanguage.fromName(AppLanguage.ZH.name))
    }

    @Test
    fun `putLanguage 持久化并同步镜像`() =
        runBlocking {
            val prefs = Prefs(app)
            prefs.putLanguage(AppLanguage.EN)

            assertEquals(AppLanguage.EN, prefs.language())
            val sp = app.getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
            assertEquals(AppLanguage.EN.name, sp.getString(AppLanguage.MIRROR_KEY, null))

            prefs.putLanguage(AppLanguage.ZH)
            assertEquals(AppLanguage.ZH, prefs.language())
            assertEquals(AppLanguage.ZH.name, sp.getString(AppLanguage.MIRROR_KEY, null))
        }

    @Test
    fun `显式语言覆盖BaseContext的locale`() =
        runBlocking {
            val prefs = Prefs(app)
            prefs.putLanguage(AppLanguage.EN)
            val english = LocaleOverride.newBaseContext(app)
            assertEquals(
                "en",
                english.resources.configuration.locales[0]
                    .language,
            )
            assertEquals("Follow system", english.getString(R.string.settings_language_follow_system))

            prefs.putLanguage(AppLanguage.ZH)
            val chinese = LocaleOverride.newBaseContext(app)
            assertEquals(
                "zh",
                chinese.resources.configuration.locales[0]
                    .language,
            )
            assertEquals("跟随系统", chinese.getString(R.string.settings_language_follow_system))
        }

    @Test
    fun `跟随系统时保持系统locale`() =
        runBlocking {
            Prefs(app).putLanguage(AppLanguage.SYSTEM)
            val result = LocaleOverride.newBaseContext(app)

            assertEquals(
                app.resources.configuration.locales[0],
                result.resources.configuration.locales[0],
            )
            assertEquals(
                app.getString(R.string.settings_language_follow_system),
                result.getString(R.string.settings_language_follow_system),
            )
        }

    @Test
    fun `persistLanguage 同步镜像并后台落盘`() =
        runBlocking {
            val prefs = Prefs(app)
            prefs.persistLanguage(AppLanguage.EN)

            val sp = app.getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
            assertEquals(AppLanguage.EN.name, sp.getString(AppLanguage.MIRROR_KEY, null))
            await { runBlocking { prefs.language() } == AppLanguage.EN }
        }

    @Test
    fun `运行时切换更新Application资源`() {
        LocaleOverride.applyToApplication(app, AppLanguage.EN)
        assertEquals(
            "en",
            app.resources.configuration.locales[0]
                .language,
        )
        assertEquals("Follow system", app.getString(R.string.settings_language_follow_system))

        LocaleOverride.applyToApplication(app, AppLanguage.ZH)
        assertEquals(
            "zh",
            app.resources.configuration.locales[0]
                .language,
        )
        assertEquals("跟随系统", app.getString(R.string.settings_language_follow_system))

        LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
        assertEquals(
            android.content.res.Resources
                .getSystem()
                .configuration.locales[0]
                .language,
            app.resources.configuration.locales[0]
                .language,
        )
    }
}
