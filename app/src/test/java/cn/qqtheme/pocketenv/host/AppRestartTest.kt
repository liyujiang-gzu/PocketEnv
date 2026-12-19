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
package cn.qqtheme.pocketenv.host

import android.app.Activity
import android.content.Intent
import cn.qqtheme.pocketenv.system.host.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** AppRestart 重启意图与重启收尾的构建契约。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppRestartTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun 重启意图指向目标页并新建清空任务() {
        val intent = AppRestart.restartIntent(context, MainActivity::class.java)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    @Test
    fun 跨类型重启应收尾旧任务栈并拉起目标页() {
        // 裸 Activity 强制 target != activity.javaClass，命中「跨类型」分支（终端页→项目页的等价场景）。
        // 真实的主页 MainActivity 继承 ComponentActivity 且拉起 Compose 内容与服务绑定，作 seam 过重；
        // 这里只验证 relaunch 的跨类型收尾语义，与 ProjectRestartTest 的同类型分支互为补充。
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        // 无同进程服务实例时的常态（弹窗打开期间 service 可能已被 unbind）
        AppRestart.restart(activity, null, MainActivity::class.java)

        val started = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals("重启应拉起目标页，实际：$started", MainActivity::class.java.name, started?.component?.className)
        assertTrue(
            "重启意图应带清空任务标记",
            started?.flags?.and(Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0,
        )
        // 跨类型收尾：finishAffinity()+finish() 之后 Activity 处于 finishing，但进程未被杀
        assertTrue("跨类型重启应收尾当前 Activity", activity.isFinishing)
    }
}
