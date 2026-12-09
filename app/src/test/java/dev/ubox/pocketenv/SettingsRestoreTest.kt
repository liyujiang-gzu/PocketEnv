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
package dev.ubox.pocketenv

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import dev.ubox.pocketenv.activity.SettingsActivity
import dev.ubox.pocketenv.runtime.TerminalService
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** 设置页备份恢复 copyAndRestore 去重后的行为：无效归档经 ViewModel 委托 Repository 失败时提示并关弹窗。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRestoreTest {
    @get:Rule val compose =
        androidx.compose.ui.test.junit4
            .createAndroidComposeRule<SettingsActivity>()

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
    fun 无效归档经copyAndRestore提示复制失败() {
        val activity = compose.activity
        // 无效 content uri：Repository.copyRestoreArchive 读不到流而抛异常，Activity catch 提示复制失败
        activity.copyAndRestore(Uri.parse("content://dev.ubox.pocketenv/nonexistent"), "a.tar.gz")
        compose.waitForIdle()

        val snack = activity.snacker.lastSnack()
        assertTrue("无效归档应提示复制失败，实际 snack：$snack", snack != null)
        val copyFailed = activity.getString(R.string.settings_restore_copy_failed, "")
        // 无效来源经 Repository 抛异常（Robolectric shadow 的 read 报错文案），Activity catch 提示 copy_failed 前缀
        assertTrue(
            "提示应为复制失败文案（前缀 $copyFailed），实际：${snack!!.message}",
            snack.message!!.startsWith(copyFailed),
        )
        assertNull("复制失败后弹窗应已关闭，实际：${activity.ui.dialog}", activity.ui.dialog)
    }
}
