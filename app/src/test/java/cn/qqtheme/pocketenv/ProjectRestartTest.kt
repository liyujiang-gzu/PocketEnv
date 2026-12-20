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
import android.content.Intent
import android.os.Looper
import cn.qqtheme.pocketenv.runtime.service.TerminalService
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.system.host.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** 项目台「重启环境」菜单：服务实例缺失时也允许重启（彻底重启应用不依赖前台服务）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectRestartTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<ActivityController<MainActivity>>()

    @Before
    fun clean() {
        // 全局投递端是进程单例：逐用例清场，避免跨用例回放过期提示。
        SnackbarManager.clearQueue()
        runBlocking { ConsentSection.setConsentGranted(context, true) }
        TestRootfs.reset(context)
    }

    @After
    fun tearDown() {
        // 销毁活动以取消 SnackbarOverlay 的收集器，避免残留收集器抢走后续用例的提示。
        SnackbarManager.dismissCurrent()
        SnackbarManager.clearQueue()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        opened.forEach { it.destroy() }
        opened.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun buildActivity(): ActivityController<MainActivity> =
        Robolectric
            .buildActivity(MainActivity::class.java)
            .setup()
            .also { opened += it }

    @Test
    fun 服务未运行时重启菜单仍应弹出确认弹窗() {
        TestRootfs.fakeInstalled(context)
        // 前置：项目页未绑定前台服务时的常态（无活动终端会话）
        assertNull(TerminalService.instance())

        val controller = buildActivity().get().projectController
        controller.onRestartEnvironment()

        assertTrue(
            "服务未运行时重启应弹确认弹窗，实际：${controller.ui.dialog}",
            controller.ui.dialog is DialogState.Confirm,
        )
    }

    @Test
    fun 项目页确认重启应拉起全新项目页并清空旧任务() {
        TestRootfs.fakeInstalled(context)
        val activity = buildActivity().get()
        val controller = activity.projectController

        controller.onRestartEnvironment()
        controller.onDialogEvent(DialogEvent.ConfirmPressed)

        val started = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(
            "项目页重启应拉起 MainActivity，实际：$started",
            MainActivity::class.java.name,
            started?.component?.className,
        )
        assertTrue(
            "项目页重启意图应清空旧任务，避免复用 singleTask 实例",
            started?.flags?.and(Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0,
        )
        // 同类型（MainActivity→MainActivity）走 CLEAR_TASK 重建，不再 finishAffinity 双杀
        assertFalse("项目页重启不应再 finish 当前页（CLEAR_TASK 已重建）", activity.isFinishing)
    }
}
