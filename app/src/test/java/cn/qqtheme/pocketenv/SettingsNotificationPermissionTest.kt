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

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.shared.ui.components.TestTags
import cn.qqtheme.pocketenv.system.host.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** 设置页系统通知栏权限开关：未授权点击请求授予，已授权点击跳系统通知设置页。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsNotificationPermissionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    init {
        val context = RuntimeEnvironment.getApplication()
        val service = Intent(context, TerminalService::class.java)
        Shadows.shadowOf(context as Application).setComponentNameAndServiceForBindServiceForIntent(
            service,
            ComponentName(context, TerminalService::class.java),
            TerminalService().LocalBinder(),
        )
    }

    /** 导航到设置目的地后点击通知权限行。 */
    private fun clickNotificationRow() {
        compose.activity.navigator.openSettings(0)
        compose.waitForIdle()
        compose
            .onNodeWithTag(TestTags.settingsRow("notification"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
    }

    @Test
    fun 未授权时点击请求POST_NOTIFICATIONS() {
        // 默认未授权（未 grant），点击应发出权限请求
        clickNotificationRow()

        val request = Shadows.shadowOf(compose.activity).getLastRequestedPermission()
        assertNotNull("未授权点击应发出 POST_NOTIFICATIONS 请求，实际未发出", request)
        assertEquals(
            arrayOf(android.Manifest.permission.POST_NOTIFICATIONS).toList(),
            request!!.requestedPermissions.toList(),
        )
    }

    @Test
    fun 已授权时点击跳系统通知设置页() {
        // 授予通知权限，模拟已授权场景
        val app = RuntimeEnvironment.getApplication() as Application
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        compose.waitForIdle()

        clickNotificationRow()

        // 已授权不再发权限请求，改为跳系统通知设置页
        assertNull("已授权点击不应再发权限请求", Shadows.shadowOf(compose.activity).getLastRequestedPermission())
        val nextIntent = Shadows.shadowOf(compose.activity).nextStartedActivity
        assertEquals("应跳系统通知设置页", Settings.ACTION_APP_NOTIFICATION_SETTINGS, nextIntent?.action)
        assertEquals("系统页 intent 应带本应用包名", compose.activity.packageName, nextIntent?.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }
}
