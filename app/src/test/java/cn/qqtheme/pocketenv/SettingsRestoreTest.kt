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
import android.net.Uri
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.settings.ui.copyAndRestore
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.system.host.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** 设置页备份恢复 copyAndRestore：复制归档前立即进入忙态弹窗。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRestoreTest {
    @get:Rule val compose =
        androidx.compose.ui.test.junit4.v2
            .createAndroidComposeRule<MainActivity>()

    init {
        val context = RuntimeEnvironment.getApplication()
        val service = Intent(context, TerminalService::class.java)
        Shadows.shadowOf(context as Application).setComponentNameAndServiceForBindServiceForIntent(
            service,
            ComponentName(context, TerminalService::class.java),
            TerminalService().LocalBinder(),
        )
    }

    @Test
    fun 恢复命令使用guest路径并在成功后清理副本() {
        val repo = SettingsRepository(compose.activity.applicationContext)
        val guestPath = "/tmp/pocketenv-restore/a.tar.gz"
        val quoted = Shell.quote(guestPath)

        assertEquals(
            "ubox-restore $quoted && rm -f $quoted ${Shell.quote(guestPath + ".sha256")}",
            repo.restoreCommand(guestPath),
        )
    }

    @Test
    fun 复制归档时立即进入忙态弹窗() {
        val controller = compose.activity.settingsController
        // 触发恢复：先展示「准备恢复」忙态弹窗（复制与停止 SSH 在后台异步完成，不在本用例等待）
        controller.copyAndRestore(Uri.parse("content://cn.qqtheme.pocketenv/nonexistent"), "a.tar.gz")

        val dialog = controller.ui.dialog as DialogState.Output
        assertEquals("应进入准备恢复弹窗", compose.activity.getString(R.string.settings_restore_preparing), dialog.title)
        assertTrue("准备恢复期间应保持忙态", dialog.busy)
    }
}
