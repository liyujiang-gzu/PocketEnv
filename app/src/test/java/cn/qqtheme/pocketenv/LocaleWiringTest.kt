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
import android.os.Looper
import androidx.activity.ComponentActivity
import cn.qqtheme.pocketenv.crash.ui.CrashActivity
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.LocaleOverride
import cn.qqtheme.pocketenv.shared.util.Prefs
import cn.qqtheme.pocketenv.system.host.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * 语言/主题镜像在真实 Activity attachBaseContext 的接线验证：
 * 覆盖 MainActivity 叠合与 CrashActivity 单语言覆盖，防止接线丢失而单测全绿。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocaleWiringTest {
    private val app = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<ActivityController<out ComponentActivity>>()

    @Before
    fun setUp() =
        runBlocking {
            SnackbarManager.clearQueue()
            SnackbarManager.dismissCurrent()
            TestRootfs.reset(app)
            Prefs(app).clear()
            clearMirrors()
            LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
            ConsentSection.setConsentGranted(app, true)
        }

    @After
    fun tearDown() {
        SnackbarManager.dismissCurrent()
        SnackbarManager.clearQueue()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        opened.forEach { runCatching { it.destroy() } }
        opened.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        clearMirrors()
        LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
        runBlocking { Prefs(app).putLanguage(AppLanguage.SYSTEM) }
    }

    private fun clearMirrors() {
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
    fun `MainActivity叠合应用主题与语言镜像`() =
        runBlocking {
            val prefs = Prefs(app)
            prefs.putThemeMode(ThemeMode.DARK)
            prefs.putLanguage(AppLanguage.EN)

            val controller = Robolectric.buildActivity(MainActivity::class.java)
            opened += controller
            val activity = controller.get()
            // 仅 create 即触发 attachBaseContext；不进 onResume，避免后台状态脚本干扰
            controller.create()

            assertEquals(
                "en",
                activity.resources.configuration.locales[0]
                    .language,
            )
            assertEquals("Follow system", activity.getString(R.string.settings_language_follow_system))
            assertEquals(
                Configuration.UI_MODE_NIGHT_YES,
                activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK,
            )
        }

    @Test
    fun `CrashActivity按语言镜像覆盖locale`() =
        runBlocking {
            Prefs(app).putLanguage(AppLanguage.EN)

            val controller = Robolectric.buildActivity(CrashActivity::class.java)
            opened += controller
            val activity = controller.get()
            controller.create()

            assertEquals(
                "en",
                activity.resources.configuration.locales[0]
                    .language,
            )
            assertEquals("Follow system", activity.getString(R.string.settings_language_follow_system))
        }
}
