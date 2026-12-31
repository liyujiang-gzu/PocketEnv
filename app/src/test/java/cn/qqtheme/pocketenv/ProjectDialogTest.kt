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

import android.os.Looper
import cn.qqtheme.pocketenv.project.ui.ProjectViewModel
import cn.qqtheme.pocketenv.project.ui.showNewAndroidNameDialog
import cn.qqtheme.pocketenv.project.ui.showNewVue3NameDialog
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * 项目页三个弹窗下沉到 ViewModel 后的编排语义：
 * 新建 Vue 3 项目名输入、执行输出弹窗、工作区路径输入。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectDialogTest {
    private val app = RuntimeEnvironment.getApplication()

    // DataStore 文件在本类各方法间共享，逐方法清理以保证默认工作区断言稳定。
    @Before
    fun clearPrefs() {
        // 全局投递端是进程单例：逐方法重置，避免提示跨用例泄漏。
        SnackbarManager.clearQueue()
        runBlocking {
            Prefs(app).clear()
            ConsentSection.setConsentGranted(app, false)
        }
    }

    @Test
    fun `启动DSH等待弹窗实时显示日志并在成功后关闭`() {
        val viewModel = ProjectViewModel(app)
        viewModel.beginDshLaunch()
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_dsh_launch), dialog.title)
        assertTrue("启动中应显示进度并禁止关闭", dialog.busy)
        assertTrue("启动日志应按等宽日志展示", dialog.monospace)

        viewModel.appendDshLog("starting dsh web")
        assertTrue((viewModel.ui.dialog as DialogState.Output).text.contains("starting dsh web"))

        viewModel.finishDshLaunch()
        assertNull("拿到地址后应关闭等待弹窗", viewModel.ui.dialog)
    }

    @Test
    fun `启动DSH失败时等待弹窗展示错误与日志`() {
        val viewModel = ProjectViewModel(app)
        viewModel.beginDshLaunch()
        viewModel.appendDshLog("dsh: command not found")

        viewModel.failDshLaunch("退出码 127")
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertFalse("失败后应允许关闭弹窗", dialog.busy)
        assertTrue("应展示失败原因", dialog.text.contains(app.getString(R.string.project_dsh_start_failed, "退出码 127")))
        assertTrue("应保留启动日志", dialog.text.contains("dsh: command not found"))
    }

    @Test
    fun `启动DSH进程提前退出时等待弹窗展示退出提示与日志`() {
        val viewModel = ProjectViewModel(app)
        viewModel.beginDshLaunch()
        viewModel.appendDshLog("boot line")

        viewModel.endDshLaunch()
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertFalse("退出后应允许关闭弹窗", dialog.busy)
        assertTrue(dialog.text.contains(app.getString(R.string.project_dsh_exited)))
        assertTrue(dialog.text.contains("boot line"))
    }

    @Test
    fun `名称不合法时提示且不回调`() {
        val viewModel = ProjectViewModel(app)
        var created: String? = null
        viewModel.showNewVue3NameDialog { created = it }
        val dialog = viewModel.ui.dialog as DialogState.Input

        viewModel.onDialogEvent(DialogEvent.InputSubmitted("bad/name"))

        assertEquals(app.getString(R.string.project_name_invalid), SnackbarManager.lastMessage?.message)
        assertNull("名称不合法不应创建项目，实际：$created", created)
        assertTrue("名称不合法应保留弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog is DialogState.Input)
    }

    @Test
    fun `名称合法时关弹窗并回调修剪后的名字`() {
        val viewModel = ProjectViewModel(app)
        var created: String? = null
        viewModel.showNewVue3NameDialog { created = it }
        val dialog = viewModel.ui.dialog as DialogState.Input

        viewModel.onDialogEvent(DialogEvent.InputSubmitted("  demo-app  "))

        assertEquals("demo-app", created)
        assertNull("名称合法应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
    }

    @Test
    fun `Android 名称合法时关弹窗并回调`() {
        val viewModel = ProjectViewModel(app)
        var created: String? = null
        viewModel.showNewAndroidNameDialog { created = it }

        assertEquals(
            app.getString(R.string.project_new_android_title),
            (viewModel.ui.dialog as DialogState.Input).title,
        )
        viewModel.onDialogEvent(DialogEvent.InputSubmitted("demo-android"))

        assertEquals("demo-android", created)
        assertNull("名称合法应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
    }

    @Test
    fun `结束会话确认弹窗确认后按下标回调并关弹窗`() {
        val viewModel = ProjectViewModel(app)
        val confirmed = AtomicInteger(-1)
        viewModel.confirmStopSession(0, "1. bash") { confirmed.set(it) }
        val dialog = viewModel.ui.dialog as DialogState.Confirm

        assertEquals(app.getString(R.string.terminal_stop_running_title), dialog.title)
        assertEquals(app.getString(R.string.terminal_stop_running_message, "1. bash"), dialog.message)
        assertTrue("结束会话为破坏性操作，确认按钮应为危险色", dialog.danger)
        assertFalse("危险色已覆盖警告语义，不应同时标记警告", dialog.warning)

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

        assertEquals(0, confirmed.get())
        assertNull("确认后应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
    }

    @Test
    fun `结束会话确认弹窗取消不回调`() {
        val viewModel = ProjectViewModel(app)
        val confirmed = AtomicInteger(-1)
        viewModel.confirmStopSession(2, "3. node") { confirmed.set(it) }

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        assertEquals(-1, confirmed.get())
        assertNull("取消后应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
    }

    @Test
    fun `工作区弹窗预填已保存的路径`() {
        val viewModel = ProjectViewModel(app)
        runBlocking {
            Prefs(app).putString(Prefs(app).workspace, "~/custom")
            viewModel.loadWorkspace()
        }

        viewModel.showWorkspaceDialog()

        assertEquals("~/custom", (viewModel.ui.dialog as DialogState.Input).initial)
    }

    @Test
    fun `工作区空白时保留弹窗且不保存`() {
        val viewModel = ProjectViewModel(app)
        viewModel.showWorkspaceDialog()
        val dialog = viewModel.ui.dialog as DialogState.Input

        viewModel.onDialogEvent(DialogEvent.InputSubmitted("   "))

        assertNull("空白工作区不应写入，实际：${viewModel.workspace}", viewModel.workspace)
        assertTrue("空白工作区应保留弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog is DialogState.Input)
    }

    @Test
    fun `工作区非空时关弹窗并同步到状态`() {
        val viewModel = ProjectViewModel(app)
        viewModel.showWorkspaceDialog()
        val dialog = viewModel.ui.dialog as DialogState.Input

        viewModel.onDialogEvent(DialogEvent.InputSubmitted("  ~/work  "))

        await { viewModel.workspace != null }
        // 等异步落盘完成，避免本用例的写晚于下一条用例 @Before 的清理。
        await { runBlocking { Prefs(app).string(Prefs(app).workspace) } == "~/work" }
        assertNull("确认后应关闭弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
        assertEquals("~/work", viewModel.workspace)
        assertEquals("~/work", viewModel.ui.workspace)
    }

    @Test
    fun `执行中弹窗忙且不可关闭`() {
        val viewModel = ProjectViewModel(app)
        val calls = AtomicInteger()
        val release = CountDownLatch(1)
        // 任务在后台线程阻塞，确保断言时弹窗仍处于执行中（任务过快完成会先写入结果）
        viewModel.runCommandDialog(
            "执行测试",
            {
                release.await(5, TimeUnit.SECONDS)
                "ok"
            },
            { _ -> calls.incrementAndGet() },
        )

        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals("执行测试", dialog.title)
        assertEquals(app.getString(R.string.project_running), dialog.text)
        assertTrue("任务执行中弹窗应拦截关闭", dialog.busy)

        release.countDown()
        await { calls.get() > 0 }
    }

    @Test
    fun `可终止弹窗暴露终止标记且点击终止不崩溃`() {
        val viewModel = ProjectViewModel(app)
        val release = CountDownLatch(1)
        viewModel.runCommandDialog(
            "构建测试",
            {
                release.await(5, TimeUnit.SECONDS)
                "ok"
            },
            null,
            stoppable = true,
        )

        val running = viewModel.ui.dialog as DialogState.Output
        assertTrue("可终止弹窗应带 stoppable 标记", running.stoppable)
        // 无在途进程时点击终止应安全返回，弹窗仍保持执行中
        viewModel.onDialogEvent(DialogEvent.StopPressed)
        assertSame("无在途进程时不应替换弹窗", running, viewModel.ui.dialog)

        release.countDown()
        await { (viewModel.ui.dialog as? DialogState.Output)?.busy == false }
    }

    @Test
    fun `默认弹窗不带终止标记`() {
        val viewModel = ProjectViewModel(app)
        val release = CountDownLatch(1)
        viewModel.runCommandDialog(
            "普通测试",
            {
                release.await(5, TimeUnit.SECONDS)
                "ok"
            },
            null,
        )

        val running = viewModel.ui.dialog as DialogState.Output
        assertFalse("默认弹窗不应可终止", running.stoppable)

        release.countDown()
        await { (viewModel.ui.dialog as? DialogState.Output)?.busy == false }
    }

    @Test
    fun `任务完成后展示输出并回调`() {
        val viewModel = ProjectViewModel(app)
        val calls = AtomicInteger()
        val succeeded = AtomicReference<Boolean?>()
        viewModel.runCommandDialog(
            "执行测试",
            { "hello" },
            { ok ->
                calls.incrementAndGet()
                succeeded.set(ok)
            },
        )

        await { calls.get() > 0 }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("onDone 应恰好执行一次", 1, calls.get())
        assertEquals("成功完成应回调 succeeded=true", true, succeeded.get())

        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals("执行测试", dialog.title)
        assertEquals("hello", dialog.text)
        assertFalse("完成后弹窗应可关闭", dialog.busy)
    }

    @Test
    fun `命令等待弹窗实时展示流式日志且结束后保留全文`() {
        val viewModel = ProjectViewModel(app)
        val calls = AtomicInteger()
        val release = CountDownLatch(1)
        viewModel.runCommandDialog(
            "执行测试",
            { onLine ->
                onLine.accept("Cloning into 'app'...")
                // 保持任务执行中，便于断言弹窗已实时写入日志
                release.await(5, TimeUnit.SECONDS)
                "Cloning into 'app'...\ndone\n"
            },
            { _ -> calls.incrementAndGet() },
        )

        await { (viewModel.ui.dialog as? DialogState.Output)?.text?.contains("Cloning into") == true }
        val running = viewModel.ui.dialog as DialogState.Output
        assertTrue("执行中弹窗应拦截关闭", running.busy)
        assertTrue("命令输出应按 CLI 日志展示", running.monospace)

        release.countDown()
        await { calls.get() > 0 }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val done = viewModel.ui.dialog as DialogState.Output
        assertFalse("完成后弹窗应可关闭", done.busy)
        assertEquals("Cloning into 'app'...\ndone\n", done.text)
    }

    @Test
    fun `任务空输出时展示完成文案`() {
        val viewModel = ProjectViewModel(app)
        val calls = AtomicInteger()
        viewModel.runCommandDialog("执行测试", { "" }, { _ -> calls.incrementAndGet() })

        await { calls.get() > 0 }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("onDone 应恰好执行一次", 1, calls.get())

        assertEquals(app.getString(R.string.project_done), (viewModel.ui.dialog as DialogState.Output).text)
    }

    @Test
    fun `任务失败时展示错误并回调`() {
        val viewModel = ProjectViewModel(app)
        val calls = AtomicInteger()
        val succeeded = AtomicReference<Boolean?>()
        viewModel.runCommandDialog(
            "执行测试",
            { throw IllegalStateException("boom") },
            { ok ->
                calls.incrementAndGet()
                succeeded.set(ok)
            },
        )

        await { calls.get() > 0 }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("onDone 应恰好执行一次", 1, calls.get())
        assertEquals("失败也应回调且 succeeded=false", false, succeeded.get())

        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals(app.getString(R.string.project_run_failed, "boom"), dialog.text)
        assertFalse("失败后弹窗应可关闭", dialog.busy)
    }

    @Test
    fun `任务失败信息已含实时日志时不重复追加`() {
        val viewModel = ProjectViewModel(app)
        val calls = AtomicInteger()
        viewModel.runCommandDialog(
            "执行测试",
            { onLine ->
                onLine.accept("remote: rejected")
                throw IllegalStateException("exit 1\nremote: rejected")
            },
            { calls.incrementAndGet() },
        )

        await { calls.get() > 0 }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val dialog = viewModel.ui.dialog as DialogState.Output
        assertEquals(
            app.getString(R.string.project_run_failed, "exit 1\nremote: rejected"),
            dialog.text,
        )
        assertEquals("日志只出现一次", 1, Regex("remote: rejected").findAll(dialog.text).count())
    }

    @Test
    fun `hub 路径同意后关闭 ui 弹窗且不污染安装弹窗`() {
        val viewModel = ProjectViewModel(app)
        viewModel.showConsent(hub = true, Runnable {})

        assertTrue(viewModel.ui.dialog is DialogState.Consent)
        assertNull(viewModel.installUi.dialog)

        viewModel.onDialogEvent(DialogEvent.ConsentConfirmed(listOf("privacy", "agreement")))

        assertNull("同意后应关闭 hub 弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
        assertNull("不应污染安装弹窗，实际：${viewModel.installUi.dialog}", viewModel.installUi.dialog)
        assertFalse("同意后不应再需要弹窗", ConsentSection.needsConsent())
    }

    @Test
    fun `首启路径同意后关闭安装弹窗`() {
        val viewModel = ProjectViewModel(app)
        viewModel.showConsent(hub = false, Runnable {})

        assertTrue(viewModel.installUi.dialog is DialogState.Consent)
        assertNull(viewModel.ui.dialog)

        viewModel.onDialogEvent(DialogEvent.ConsentConfirmed(listOf("privacy", "agreement")))

        assertNull("同意后应关闭安装弹窗，实际：${viewModel.installUi.dialog}", viewModel.installUi.dialog)
        assertNull("不应污染 hub 弹窗，实际：${viewModel.ui.dialog}", viewModel.ui.dialog)
    }

    @Test
    fun `拒绝不写同意状态且保留弹窗`() {
        val viewModel = ProjectViewModel(app)
        var declined = false
        viewModel.showConsent(hub = false, Runnable { declined = true })

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        assertTrue("拒绝回调应触发", declined)
        assertTrue("拒绝不应授权，实际：${ConsentSection.consentGranted()}", ConsentSection.needsConsent())
        assertTrue("拒绝不应关闭弹窗，实际：${viewModel.installUi.dialog}", viewModel.installUi.dialog is DialogState.Consent)
    }
}
