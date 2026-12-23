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
package cn.qqtheme.pocketenv.project.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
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
import java.io.File

/** 项目台重置环境的端到端行为：停服务、删除 rootfs、重启 MainActivity 回安装向导。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectControllerResetTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `重置环境删除rootfs并重启宿主回安装向导`() {
        val activityController = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = activityController.get()
        // 预置已安装的 rootfs 目录
        val rootfsDir = File(File(activity.filesDir, "ubox"), "rootfs")
        rootfsDir.mkdirs()
        File(rootfsDir, "bin").mkdirs()
        File(rootfsDir, "marker").writeText("1")
        val host = FakeProjectHost(activity)
        val controller =
            ProjectController(host, FakeNavigator(), ProjectViewModel(app), OnboardingViewModel(app))

        controller.resetEnvironment()

        // peek 轮询等待（nextStartedActivity 是 pop 语义，await 里直接取会消费掉）
        await { Shadows.shadowOf(activity).peekNextStartedActivity() != null }
        assertTrue("重置应删除整个 rootfs 目录", !rootfsDir.exists())
        // 必须重启 MainActivity 而非 recreate：同进程内存态不清理会导致环境变化不生效
        assertEquals("重置应重启宿主而非 recreate", 0, host.recreateCount)
        // 不携带 tab：rootfs 已删，重启后由根路由按未安装状态渲染安装向导
        val intent = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(-1, intent?.getIntExtra(MainActivity.EXTRA_TAB, -1))
        assertTrue(
            "重启意图应清空旧任务，同进程内存态才会全部重建",
            intent?.flags?.and(Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0,
        )
        activityController.destroy()
    }

    private class FakeProjectHost(
        private val delegate: ComponentActivity,
    ) : AppHost,
        LifecycleOwner by delegate,
        ViewModelStoreOwner by delegate {
        var recreateCount = 0

        override val activity: Activity get() = delegate

        override val context: Context get() = delegate

        override val restartTarget: Class<out Activity> get() = ComponentActivity::class.java

        override val backupLauncher: ActivityResultLauncher<Intent> get() = error("测试未使用备份启动器")

        override fun startTerminalService() = Unit

        override fun bindTerminalService(
            connection: ServiceConnection,
            flags: Int,
        ): Boolean = false

        override fun unbindTerminalService(connection: ServiceConnection) = Unit

        override val terminalSessionApi: cn.qqtheme.pocketenv.api.TerminalSessionApi? get() = null

        override fun terminalServiceConnection(
            onConnected: (cn.qqtheme.pocketenv.api.SshApi, cn.qqtheme.pocketenv.api.TerminalSessionApi) -> Unit,
            onDisconnected: () -> Unit,
        ): ServiceConnection =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName?,
                    service: android.os.IBinder?,
                ) = Unit

                override fun onServiceDisconnected(name: ComponentName?) = Unit
            }

        override fun startActivity(intent: Intent) = Unit

        override fun finish() = Unit

        override fun finishAndRemoveTask() = Unit

        override fun recreate() {
            recreateCount++
        }
    }

    private class FakeNavigator : Navigator {
        override fun openSettings(
            tab: Int,
            openGitConfig: Boolean,
        ) = Unit

        override fun navigateToTerminal(route: TerminalRoute) = Unit

        override fun openEditor(
            guestPath: String,
            title: String,
        ) = Unit

        override fun navigateToProjectReset() = Unit

        override fun back() = Unit

        override fun open(
            name: String?,
            command: String?,
        ) = Unit
    }
}
