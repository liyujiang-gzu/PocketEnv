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
import android.os.Looper
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.system.host.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsentFlowTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val opened = mutableListOf<ActivityController<MainActivity>>()

    @Before
    fun cleanConsent() {
        // 全局投递端是进程单例：逐用例清场，避免上一条用例的提示在本用例的覆盖层里回放。
        SnackbarManager.clearQueue()
        runBlocking { ConsentSection.setConsentGranted(context, false) }
        TestRootfs.reset(context)
    }

    @After
    fun tearDown() {
        // 活动内的 SnackbarOverlay 会挂在全局通道上等消息；销毁活动才能取消它的收集器，
        // 否则残留收集器会抢走后续用例的提示。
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

    private fun project() = buildActivity().get().projectController

    @Test
    fun 同意未决时git提示不得覆盖同意弹窗() {
        TestRootfs.fakeInstalled(context)
        val controller = project()

        // rootfs 已装走 hub 路径，同意弹窗挂在 ui.dialog 上
        assertTrue(controller.ui.dialog is DialogState.Consent)

        // git 缺失提示不得覆盖未决的同意弹窗
        controller.showGitMissingDialog()
        assertTrue("git 提示不得覆盖同意弹窗，实际：${controller.ui.dialog}", controller.ui.dialog is DialogState.Consent)
    }

    @Test
    fun 首次启动弹同意弹窗() {
        val controller = project()

        val dialog = controller.installUi.dialog
        assertTrue("应弹出同意弹窗，实际：$dialog", dialog is DialogState.Consent)
    }

    @Test
    fun 同意后不再弹() {
        val first = project()
        first.onDialogEvent(DialogEvent.ConsentConfirmed(listOf("privacy", "agreement")))
        // 同意写入走 viewModelScope，主线程 looper 需空闲后才会落盘
        org.robolectric.Shadows
            .shadowOf(android.os.Looper.getMainLooper())
            .idle()

        val second = project()
        assertTrue(second.installUi.dialog !is DialogState.Consent)
    }

    @Test
    fun 点暂不使用会退出() {
        val activity = buildActivity().get()
        val controller = activity.projectController

        controller.onDialogEvent(DialogEvent.Dismiss)

        assertTrue(activity.isFinishing)
        // 拒绝不等于授权，也不应关闭弹窗（由页面退出收场）
        assertTrue("拒绝不应写入同意状态", ConsentSection.needsConsent())
        assertTrue("拒绝不应关闭弹窗", controller.installUi.dialog is DialogState.Consent)
    }
}
