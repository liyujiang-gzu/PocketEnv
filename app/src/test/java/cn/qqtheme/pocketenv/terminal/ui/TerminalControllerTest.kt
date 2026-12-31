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
package cn.qqtheme.pocketenv.terminal.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.runtime.storage.DownloadsStore
import cn.qqtheme.pocketenv.runtime.storage.ExportedFile
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.LaunchAction
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.GitDrawerAction
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import com.termux.terminal.TerminalBuffer
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.InputStream

/** 终端 Controller 级编排：服务启动/绑定/解绑、连接后路由分支与安装产物触发。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TerminalControllerTest {
    private val activities = mutableListOf<androidx.activity.ComponentActivity>()

    @Before
    fun setUp() {
        activities.clear()
    }

    @After
    fun tearDown() {
        activities.forEach { it.finish() }
        activities.clear()
    }

    @Test
    fun `Git设置动作进入环境页并展开Git卡`() {
        val fixture = fixture(FakeTerminalApi { error("不应新建会话") })

        fixture.controller.onGitAction(GitDrawerAction.SETTINGS)

        assertEquals("应定位到环境页", 1, fixture.navigator.settingsTab)
        assertTrue("应展开 Git 配置卡", fixture.navigator.settingsGitConfig)
    }

    @Test
    fun `Pro入口经全局导航打开内置专业版页`() {
        val fixture = fixture(FakeTerminalApi { error("不应新建会话") })

        fixture.controller.onOpenPro()

        assertTrue("应请求打开内置专业版页", fixture.navigator.proOpened)
    }

    @Test
    fun `挂载启动并绑定服务，连接后新建默认会话，离开时解绑并切换空回调`() {
        val created = newSession(title = "bash")
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(TerminalRoute())

        assertEquals(1, fixture.host.startedServices)
        assertEquals(1, fixture.host.bindCount)
        assertSame(created, fixture.fixtureSessionAfterConnect())
        assertEquals(1, fixture.api.defaultCreates)
        assertNotNull(fixture.api.exitCallback)
        assertEquals(1, fixture.controller.ui.sessions.size)
        assertEquals(
            "1. bash",
            fixture.controller.ui.sessions
                .single()
                .label,
        )

        fixture.controller.onDetach()

        assertNull(fixture.api.exitCallback)
        assertEquals(1, fixture.api.detachedClients.size)
        assertEquals(1, fixture.host.unbindCount)
    }

    @Test
    fun `路由指定有效会话下标时直接附加现有会话而不新建`() {
        val existing = newSession(name = "shell")
        val fixture = fixture(FakeTerminalApi { error("不应新建会话") }.apply { sessions += existing })

        fixture.controller.onAttach(TerminalRoute(session = 0))
        fixture.connect()

        assertSame(existing, fixture.controller.terminalView.currentSession)
        assertEquals(0, fixture.api.defaultCreates)
        assertTrue(fixture.api.commandCreates.isEmpty())
    }

    @Test
    fun `路由新建会话优先于命令与指定下标`() {
        val existing = newSession(name = "shell")
        val created = newSession(title = "new")
        val fixture = fixture(FakeTerminalApi { created }.apply { sessions += existing })

        fixture.controller.onAttach(
            TerminalRoute(newSession = true, session = 0, command = "echo hi", name = "run", dir = "/work/app"),
        )
        fixture.connect()

        assertSame(created, fixture.controller.terminalView.currentSession)
        assertEquals(1, fixture.api.defaultCreates)
        assertTrue(fixture.api.commandCreates.isEmpty())
        fixture.controller.onDetach()
    }

    @Test
    fun `路由一次性命令复用同名运行中会话`() {
        val existing = newSession(name = "build", running = true)
        val fixture = fixture(FakeTerminalApi { error("同名运行中会话不应新建") }.apply { sessions += existing })

        fixture.controller.onAttach(TerminalRoute(command = "make", name = "build", dir = "/work/app"))
        fixture.connect()

        assertSame(existing, fixture.controller.terminalView.currentSession)
        assertTrue(fixture.api.commandCreates.isEmpty())
        fixture.controller.onDetach()
    }

    @Test
    fun `路由一次性命令同名会话未运行时新建命令会话`() {
        val existing = newSession(name = "build", running = false)
        val created = newSession(name = "build", title = "make")
        val fixture = fixture(FakeTerminalApi { created }.apply { sessions += existing })

        fixture.controller.onAttach(TerminalRoute(command = "make", name = "build", dir = "/work/app"))
        fixture.connect()

        assertSame(created, fixture.controller.terminalView.currentSession)
        assertEquals(listOf("build" to "make"), fixture.api.commandCreates)
        fixture.controller.onDetach()
    }

    @Test
    fun `同实例路由返回重绑时不重放一次性命令`() {
        val created = newSession(name = "build", title = "make")
        val fixture = fixture(FakeTerminalApi { created })
        val route = TerminalRoute(command = "make", name = "build", dir = "/work/app")

        fixture.controller.onAttach(route)
        fixture.connect()
        assertEquals(1, fixture.api.commandCreates.size)
        fixture.controller.onDetach()

        fixture.controller.onAttach(route)
        fixture.connect()

        assertEquals(1, fixture.api.commandCreates.size)
        assertSame(created, fixture.controller.terminalView.currentSession)
        assertEquals(2, fixture.host.bindCount)
        fixture.controller.onDetach()
    }

    @Test
    fun `安装后构建会话结束时弹窗确认，确认后才拉起安装器`() {
        val created = newSession(name = "run", title = "run")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        StorageBridge(activity()).guestToHost("/sdcard/Download/backups/built.apk")!!.apply {
            parentFile?.mkdirs()
            writeText("apk")
        }
        Mockito.`when`(screen.transcriptText).thenReturn("building...\n${"UBOX_APK=/sdcard/Download/backups/built.apk"}\n")
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(
            TerminalRoute(command = "make apk", name = "run", dir = "/work/app", action = LaunchAction.INSTALL_APK),
        )
        fixture.connect()
        val client = fixture.api.lastClient ?: error("未捕获会话客户端")
        client.onSessionFinished(created)

        assertTrue("安装前应先弹确认框", fixture.controller.ui.dialog is DialogState.Confirm)
        assertTrue("未确认前不应拉起安装器", fixture.host.startedIntents.isEmpty())
        val dialog = fixture.controller.ui.dialog as DialogState.Confirm
        assertTrue("弹窗应展示 APK 路径", dialog.message.contains("/sdcard/Download/backups/built.apk"))
        assertTrue("弹窗应展示 APK 大小", dialog.message.contains("3 B"))

        fixture.controller.onDialogEvent(DialogEvent.ConfirmPressed)
        await { fixture.host.startedIntents.size == 1 }
        val started = fixture.host.startedIntents.single()
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertTrue(started.data.toString().endsWith("built.apk"))
        fixture.controller.onDetach()
    }

    @Test
    fun `安装后构建确认弹窗取消时不拉起安装器`() {
        val created = newSession(name = "run", title = "run")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        StorageBridge(activity()).guestToHost("/sdcard/Download/backups/cancel.apk")!!.apply {
            parentFile?.mkdirs()
            writeText("apk")
        }
        Mockito.`when`(screen.transcriptText).thenReturn("${Projects.APK_MARKER}/sdcard/Download/backups/cancel.apk\n")
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(
            TerminalRoute(command = "make apk", name = "run", dir = "/work/app", action = LaunchAction.INSTALL_APK),
        )
        fixture.connect()
        fixture.api.lastClient!!.onSessionFinished(created)
        fixture.controller.onDialogEvent(DialogEvent.Dismiss)

        assertNull("取消后应关闭弹窗", fixture.controller.ui.dialog)
        assertTrue("取消后不应拉起安装器", fixture.host.startedIntents.isEmpty())
        fixture.controller.onDetach()
    }

    @Test
    fun `会话输出链接时静默后弹窗提示，确认后用内置浏览器打开`() {
        val created = newSession(name = "dsh", title = "dsh web")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        emulator.mColumns = 40
        emulator.mRows = 24
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("")
        val fixture = fixture(FakeTerminalApi { created })
        fixture.controller.linkIdleMillis = 0

        fixture.controller.onAttach(TerminalRoute(command = "dsh web", name = "dsh", dir = "/root/work/dsh"))
        fixture.connect()
        val client = fixture.api.lastClient ?: error("未捕获会话客户端")
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("Web UI: http://127.0.0.1:3080")
        client.onTextChanged(created)

        await { fixture.controller.ui.dialog != null }
        val dialog = fixture.controller.ui.dialog as DialogState.Confirm
        assertTrue("弹窗应展示链接", dialog.message.contains("http://127.0.0.1:3080"))
        assertEquals("取消前不应打开内置浏览器", null, fixture.navigator.openedWebPage)

        fixture.controller.onDialogEvent(DialogEvent.ConfirmPressed)
        await { fixture.navigator.openedWebPage != null }
        assertTrue("内置浏览器打开提取到的链接", fixture.navigator.openedWebPage!!.contains("127.0.0.1:3080"))
        assertEquals(
            fixture.host.activity.getString(R.string.terminal_link_browser_title),
            fixture.navigator.openedWebPageTitle,
        )
        fixture.controller.onDetach()
    }

    @Test
    fun `同一URL只弹一次，新URL再弹`() {
        val created = newSession(name = "dsh", title = "dsh web")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        emulator.mColumns = 40
        emulator.mRows = 24
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("http://127.0.0.1:3080")
        val fixture = fixture(FakeTerminalApi { created })
        fixture.controller.linkIdleMillis = 0

        fixture.controller.onAttach(TerminalRoute(command = "dsh web", name = "dsh", dir = "/root/work/dsh"))
        fixture.connect()
        val client = fixture.api.lastClient ?: error("未捕获会话客户端")
        client.onTextChanged(created)
        await { fixture.controller.ui.dialog != null }
        fixture.controller.onDialogEvent(DialogEvent.Dismiss)

        // 同一 URL 反复输出：不重复弹窗
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("http://127.0.0.1:3080\nhmr update")
        client.onTextChanged(created)
        fixture.controller.scanSessionLink(created)
        assertNull("同一 URL 不重复弹窗", fixture.controller.ui.dialog)

        // 普通外链不弹窗
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("docs at https://example.com/guide")
        client.onTextChanged(created)
        fixture.controller.scanSessionLink(created)
        assertNull("普通外链不弹窗", fixture.controller.ui.dialog)

        // 新认证 URL 再弹
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("login at https://example.com/auth/login")
        client.onTextChanged(created)
        await { fixture.controller.ui.dialog != null }
        assertTrue((fixture.controller.ui.dialog as DialogState.Confirm).message.contains("https://example.com/auth/login"))
        fixture.controller.onDetach()
    }

    @Test
    fun `会话间检测记录隔离且emulator缺失不崩溃`() {
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        emulator.mColumns = 40
        emulator.mRows = 24
        Mockito.`when`(emulator.screen).thenReturn(screen)
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("http://127.0.0.1:3080")
        val first = newSession()
        Mockito.`when`(first.emulator).thenReturn(emulator)
        val second = newSession() // emulator 为 null
        val fixture = fixture(FakeTerminalApi { first })
        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()

        fixture.controller.scanSessionLink(first)
        assertTrue((fixture.controller.ui.dialog as DialogState.Confirm).message.contains("http://127.0.0.1:3080"))
        fixture.controller.onDialogEvent(DialogEvent.Dismiss)

        fixture.controller.scanSessionLink(second) // 不崩溃、不弹窗
        assertNull("无 emulator 时不弹窗", fixture.controller.ui.dialog)
        fixture.controller.scanSessionLink(first) // first 已弹过同 URL
        assertNull("已弹 URL 不重复", fixture.controller.ui.dialog)
        fixture.controller.onDetach()
    }

    @Test
    fun `会话结束时不重复弹已提示过的链接`() {
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        emulator.mColumns = 40
        emulator.mRows = 24
        Mockito.`when`(emulator.screen).thenReturn(screen)
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("http://127.0.0.1:3080")
        val created = newSession()
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })
        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()

        fixture.controller.scanSessionLink(created)
        assertTrue((fixture.controller.ui.dialog as DialogState.Confirm).message.contains("http://127.0.0.1:3080"))
        fixture.controller.onDialogEvent(DialogEvent.Dismiss)

        fixture.controller.onSessionFinished(created)
        assertNull("会话结束不重复弹已提示链接", fixture.controller.ui.dialog)
        fixture.controller.onDetach()
    }

    @Test
    fun `离开终端页再回来同一链接不重复弹窗`() {
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        emulator.mColumns = 40
        emulator.mRows = 24
        Mockito.`when`(emulator.screen).thenReturn(screen)
        Mockito.`when`(screen.getSelectedText(0, 0, 39, 23)).thenReturn("http://127.0.0.1:3080")
        val created = newSession()
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })
        fixture.controller.linkIdleMillis = 0

        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()
        val client = fixture.api.lastClient ?: error("未捕获会话客户端")
        client.onTextChanged(created)
        await { fixture.controller.ui.dialog != null }
        fixture.controller.onDialogEvent(DialogEvent.Dismiss)

        fixture.controller.onDetach()
        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()
        fixture.controller.scanSessionLink(created)
        assertNull("往返后同一链接不重弹", fixture.controller.ui.dialog)
        fixture.controller.onDetach()
    }

    @Test
    fun `Vite发布构建生成dist后弹窗确认，选择格式后复用导出脚本打包到SD卡`() {
        SnackbarManager.clearQueue()
        val created = newSession(name = "web · 发布", title = "npm run build")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        val exportSession = newSession(name = "web · 打包", title = "export")
        val exportEmulator = Mockito.mock(TerminalEmulator::class.java)
        val exportScreen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(exportSession.emulator).thenReturn(exportEmulator)
        Mockito.`when`(exportEmulator.screen).thenReturn(exportScreen)
        val queue = ArrayDeque(listOf(created, exportSession))
        val fixture = fixture(FakeTerminalApi { queue.removeFirst() })
        val downloads = RecordingDownloads()
        val storage = StorageBridge(activity(), downloads)
        storage.prepareGuestDirs()
        val archive =
            storage.guestToHost("/sdcard/Download/web.tar.gz")!!.apply {
                parentFile?.mkdirs()
                writeText("archive")
            }
        fixture.controller.storage = storage

        fixture.controller.onAttach(
            TerminalRoute(
                command = "npm run build",
                name = "web · 发布",
                dir = "/root/work/web",
                action = LaunchAction.EXPORT_DIST,
            ),
        )
        fixture.connect()
        Mockito.`when`(screen.transcriptText).thenReturn("built\n${Projects.DIST_MARKER}/root/work/web/dist\n")
        fixture.api.lastClient!!.onSessionFinished(created)

        val confirm = fixture.controller.ui.dialog as DialogState.Confirm
        assertEquals(
            fixture.host.activity.getString(R.string.terminal_dist_export_confirm),
            confirm.confirmLabel,
        )
        fixture.controller.onDialogEvent(DialogEvent.ConfirmPressed)
        val choose = fixture.controller.ui.dialog as DialogState.Choose
        assertEquals(
            listOf(
                fixture.host.activity.getString(R.string.project_export_tar),
                fixture.host.activity.getString(R.string.project_export_zip),
            ),
            choose.options,
        )
        fixture.controller.onDialogEvent(DialogEvent.Picked(0))

        await { fixture.api.commandCreates.size == 2 }
        val (name, command) = fixture.api.commandCreates.last()
        assertEquals(fixture.host.activity.getString(R.string.terminal_dist_export_session, "web"), name)
        assertEquals(Projects.viteDistExportScript("/root/work/web", false), command)

        Mockito
            .`when`(exportScreen.transcriptText)
            .thenReturn("${Projects.EXPORT_MARKER}/sdcard/Download/web.tar.gz\n")
        fixture.api.lastClient!!.onSessionFinished(exportSession)

        await { downloads.exported.size == 1 }
        assertEquals("web.tar.gz" to StorageBridge.DOWNLOAD_RELATIVE_PATH, downloads.exported.single())
        // 导出在 IO 线程异步执行：等 Snackbar 成功信号（发布与删副本均完成后才发）再断言删除，避免调度竞态
        await { SnackbarManager.lastMessage?.type == SnackbarType.SUCCESS }
        assertTrue("导出到 SD 卡后删除应用内副本", !archive.exists())
        assertTrue(
            "提示应展示 SD 卡下载目录",
            SnackbarManager.lastMessage?.message?.contains(Projects.DOWNLOAD_DIR) == true,
        )
        fixture.controller.onDetach()
    }

    @Test
    fun `Vite发布构建未输出dist标记时不弹导出确认`() {
        val created = newSession(name = "web · 发布", title = "npm run build")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        Mockito.`when`(screen.transcriptText).thenReturn("构建失败：npm run build 退出码 1\n")
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(
            TerminalRoute(
                command = "npm run build",
                name = "web · 发布",
                dir = "/root/work/web",
                action = LaunchAction.EXPORT_DIST,
            ),
        )
        fixture.connect()
        fixture.api.lastClient!!.onSessionFinished(created)

        assertNull("构建失败不应弹导出确认", fixture.controller.ui.dialog)
        assertTrue(fixture.api.commandCreates.size == 1)
        fixture.controller.onDetach()
    }

    @Test
    fun `会话结束把导出标记发布到公共备份目录并提示路径`() {
        SnackbarManager.clearQueue()
        val created = newSession(name = "backup", title = "backup")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        val fixture = fixture(FakeTerminalApi { created })
        val downloads = RecordingDownloads()
        val storage = StorageBridge(activity(), downloads)
        storage.prepareGuestDirs()
        val backup = storage.guestToHost("/sdcard/Download/backups/ubuntu-delta-1.tar.gz")!!.apply { writeText("backup") }
        Mockito.`when`(screen.transcriptText).thenReturn("done\n${Projects.EXPORT_MARKER}/sdcard/Download/backups/ubuntu-delta-1.tar.gz\n")
        fixture.controller.storage = storage

        fixture.controller.onAttach(TerminalRoute(command = "ubox-backup", name = "backup", dir = "/root"))
        fixture.connect()
        fixture.api.lastClient!!.onSessionFinished(created)

        await { downloads.exported.size == 1 }
        assertEquals(StorageBridge.BACKUP_RELATIVE_PATH, downloads.exported.single().second)
        await { SnackbarManager.lastMessage?.type == SnackbarType.SUCCESS }
        assertTrue("导出后删除本地副本", !backup.exists())
        assertTrue(
            "提示应展示公共备份目录",
            SnackbarManager.lastMessage?.message?.contains(Projects.EXPORT_DIR) == true,
        )
        fixture.controller.onDetach()
    }

    private class RecordingDownloads : DownloadsStore {
        val exported = mutableListOf<Pair<String, String>>()
        var fail = false

        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? {
            if (fail) return null
            exported.add(source.name to relativePath)
            return Uri.parse("content://downloads/${source.name}")
        }

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = emptyList()

        override fun open(uri: Uri): InputStream? = null

        override fun delete(uri: Uri): Boolean = true
    }

    @Test
    fun `导出失败时提示错误并保留本地副本`() {
        SnackbarManager.clearQueue()
        val created = newSession(name = "backup", title = "backup")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        val fixture = fixture(FakeTerminalApi { created })
        val downloads = RecordingDownloads().apply { fail = true }
        val storage = StorageBridge(activity(), downloads)
        storage.prepareGuestDirs()
        val backup = storage.guestToHost("/sdcard/Download/backups/ubuntu-delta-2.tar.gz")!!.apply { writeText("backup") }
        Mockito.`when`(screen.transcriptText).thenReturn("${Projects.EXPORT_MARKER}/sdcard/Download/backups/ubuntu-delta-2.tar.gz\n")
        fixture.controller.storage = storage

        fixture.controller.onAttach(TerminalRoute(command = "ubox-backup", name = "backup", dir = "/root"))
        fixture.connect()
        fixture.api.lastClient!!.onSessionFinished(created)

        await { SnackbarManager.lastMessage?.type == SnackbarType.ERROR }
        assertTrue("导出失败应保留本地副本", backup.exists())
        fixture.controller.onDetach()
    }

    @Test
    fun `连接断开清空会话列表`() {
        val existing = newSession(name = "shell")
        val fixture = fixture(FakeTerminalApi().apply { sessions += existing })

        fixture.controller.onAttach(TerminalRoute(session = 0))
        fixture.connect()
        assertEquals(1, fixture.controller.ui.sessions.size)

        fixture.host.disconnect()

        assertTrue(
            fixture.controller.ui.sessions
                .isEmpty(),
        )
        fixture.controller.onDetach()
    }

    @Test
    fun `回车关闭最后一个已退出会话时返回项目台且不新建会话`() {
        val finished = newSession(name = "shell", running = false)
        val fixture = fixture(FakeTerminalApi { error("不应新建会话") }.apply { sessions += finished })
        fixture.controller.onAttach(TerminalRoute(session = 0))
        fixture.connect()
        assertSame(finished, fixture.controller.terminalView.currentSession)

        val handled = fixture.controller.closeIfFinished(finished)

        assertTrue(handled)
        assertEquals(1, fixture.navigator.backCount)
        assertEquals(0, fixture.api.defaultCreates)
        assertTrue(fixture.api.sessions.isEmpty())
        fixture.controller.onDetach()
    }

    @Test
    fun `重复回车关闭同一已退出会话只回退一次`() {
        val finished = newSession(name = "shell", running = false)
        val fixture = fixture(FakeTerminalApi { error("不应新建会话") }.apply { sessions += finished })
        fixture.controller.onAttach(TerminalRoute(session = 0))
        fixture.connect()

        assertTrue(fixture.controller.closeIfFinished(finished))
        assertTrue(fixture.controller.closeIfFinished(finished))

        assertEquals(1, fixture.navigator.backCount)
        fixture.controller.onDetach()
    }

    @Test
    fun `手动结束最后一个会话时返回项目台且不新建会话`() {
        val finished = newSession(name = "shell", running = false)
        val fixture = fixture(FakeTerminalApi { error("不应新建会话") }.apply { sessions += finished })
        fixture.controller.onAttach(TerminalRoute(session = 0))
        fixture.connect()
        assertSame(finished, fixture.controller.terminalView.currentSession)

        fixture.controller.onStopSession(0)

        assertEquals(1, fixture.navigator.backCount)
        assertEquals(0, fixture.api.defaultCreates)
        assertTrue(fixture.api.sessions.isEmpty())
        fixture.controller.onDetach()
    }

    private fun fixture(api: FakeTerminalApi): Fixture {
        val activity = activity()
        val host = FakeHost(activity).apply { sessionApi = api }
        val navigator = FakeNavigator()
        val viewModel = TerminalViewModel(activity.application)
        val controller = TerminalController(host, navigator, viewModel) { "/root/work" }
        return Fixture(host, api, controller, navigator)
    }

    @Test
    @Config(qualifiers = "notnight")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `浅色主题下会话挂载应用浅色终端色板`() {
        val emulator = realEmulator()
        val created = newSession(title = "bash")
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()
        layout(fixture.controller.terminalView)

        assertEquals(
            TerminalPalette.LIGHT_BACKGROUND,
            emulator.mColors.mCurrentColors[TerminalPalette.INDEX_BACKGROUND],
        )
        assertEquals(
            TerminalPalette.LIGHT_FOREGROUND,
            emulator.mColors.mCurrentColors[TerminalPalette.INDEX_FOREGROUND],
        )
        fixture.controller.onDetach()
    }

    @Test
    @Config(qualifiers = "night")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `深色主题下会话挂载保持termux默认色板`() {
        val emulator = realEmulator()
        val created = newSession(title = "bash")
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()
        layout(fixture.controller.terminalView)

        assertEquals(
            TerminalPalette.DARK_BACKGROUND,
            emulator.mColors.mCurrentColors[TerminalPalette.INDEX_BACKGROUND],
        )
        assertEquals(
            TerminalColors().mCurrentColors[TerminalPalette.INDEX_FOREGROUND],
            emulator.mColors.mCurrentColors[TerminalPalette.INDEX_FOREGROUND],
        )
        fixture.controller.onDetach()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `主题切换不改变终端滚动位置`() {
        val emulator = realEmulator()
        val created = newSession(title = "bash")
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })
        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()
        layout(fixture.controller.terminalView)
        fixture.controller.terminalView.setTopRow(-5)

        fixture.controller.onTerminalThemeChanged(false)

        assertEquals(-5, fixture.controller.terminalView.topRow)
        fixture.controller.onDetach()
    }

    private fun activity(): ComponentActivity =
        Robolectric
            .buildActivity(ComponentActivity::class.java)
            .setup()
            .get()
            .also { activities += it }

    private fun realEmulator(): TerminalEmulator =
        TerminalEmulator(
            Mockito.mock(TerminalOutput::class.java),
            1,
            1,
            null,
            Mockito.mock(TerminalSessionClient::class.java),
        )

    /** 给 TerminalView 真实尺寸后触发 updateSize：模拟器就绪会回调 onEmulatorSet。 */
    private fun layout(view: TerminalView) {
        view.layout(0, 0, 800, 600)
        view.updateSize()
    }

    private fun newSession(
        name: String? = null,
        running: Boolean = true,
        title: String = "bash",
    ): TerminalSession {
        val session = Mockito.mock(TerminalSession::class.java)
        session.mSessionName = name
        Mockito.`when`(session.isRunning()).thenReturn(running)
        Mockito.`when`(session.title).thenReturn(title)
        return session
    }

    private class Fixture(
        val host: FakeHost,
        val api: FakeTerminalApi,
        val controller: TerminalController,
        val navigator: FakeNavigator,
    ) {
        fun connect() {
            host.connect()
        }

        fun fixtureSessionAfterConnect(): TerminalSession {
            connect()
            return controller.terminalView.currentSession ?: error("连接后未附加会话")
        }
    }

    private class FakeHost(
        private val delegate: ComponentActivity,
    ) : AppHost,
        LifecycleOwner by delegate,
        ViewModelStoreOwner by delegate {
        override val activity: Activity get() = delegate
        override val context: Context get() = delegate
        override val restartTarget: Class<out Activity> get() = ComponentActivity::class.java
        override val backupLauncher: ActivityResultLauncher<Intent> get() = error("未使用")
        override val importLauncher: ActivityResultLauncher<Intent> get() = error("未使用")
        var sessionApi: TerminalSessionApi? = null
        var startedServices = 0
        var bindCount = 0
        var unbindCount = 0
        val startedIntents = mutableListOf<Intent>()
        private var onConnected: ((SshApi, TerminalSessionApi) -> Unit)? = null
        private var onDisconnected: (() -> Unit)? = null
        private val sshApi = Mockito.mock(SshApi::class.java)

        fun connect() {
            onConnected?.invoke(sshApi, sessionApi ?: error("未提供服务接口"))
        }

        fun disconnect() {
            onDisconnected?.invoke()
        }

        override fun startTerminalService() {
            startedServices++
        }

        override fun bindTerminalService(
            connection: ServiceConnection,
            flags: Int,
        ): Boolean {
            bindCount++
            return true
        }

        override fun unbindTerminalService(connection: ServiceConnection) {
            unbindCount++
        }

        override val terminalSessionApi: TerminalSessionApi? get() = sessionApi

        override fun terminalServiceConnection(
            onConnected: (SshApi, TerminalSessionApi) -> Unit,
            onDisconnected: () -> Unit,
        ): ServiceConnection {
            this.onConnected = onConnected
            this.onDisconnected = onDisconnected
            return object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName,
                    binder: IBinder,
                ) {
                    connect()
                }

                override fun onServiceDisconnected(name: ComponentName) {
                    disconnect()
                }
            }
        }

        override fun startActivity(intent: Intent) {
            startedIntents += intent
        }

        override fun finish() {}

        override fun finishAndRemoveTask() {}

        override fun recreate() {}
    }

    private class FakeNavigator : Navigator {
        var backCount = 0
        var settingsTab: Int? = null
        var settingsGitConfig = false
        var proOpened = false
        var openedWebPage: String? = null
        var openedWebPageTitle: String? = null

        override fun openSettings(
            tab: Int?,
            openGitConfig: Boolean,
        ) {
            settingsTab = tab
            settingsGitConfig = openGitConfig
        }

        override fun navigateToTerminal(route: TerminalRoute) {}

        override fun openProfessional() {
            proOpened = true
        }

        override fun openDesktop() = Unit

        override fun openWebPage(
            url: String,
            title: String,
        ) {
            openedWebPage = url
            openedWebPageTitle = title
        }

        override fun openEditor(
            guestPath: String,
            title: String,
        ) {}

        override fun navigateToProjectReset() {}

        override fun back() {
            backCount++
        }

        override fun open(
            name: String?,
            command: String?,
        ) {}
    }

    private class FakeTerminalApi(
        private val factory: (String?) -> TerminalSession = { error("不应新建会话") },
    ) : TerminalSessionApi {
        val sessions = mutableListOf<TerminalSession>()
        val detachedClients = mutableListOf<TerminalSessionClient>()
        val commandCreates = mutableListOf<Pair<String?, String?>>()
        var exitCallback: Runnable? = null
        var defaultCreates = 0
        var lastClient: TerminalSessionClient? = null

        override fun isSshRunning(): Boolean = false

        override fun exit() {}

        override fun setOnExit(onExit: Runnable?) {
            exitCallback = onExit
        }

        override fun sessions(): List<TerminalSession> = sessions.toList()

        override fun removeSession(session: TerminalSession) {
            sessions.remove(session)
        }

        override fun createSession(client: TerminalSessionClient): TerminalSession {
            defaultCreates++
            lastClient = client
            return factory(null).also { sessions += it }
        }

        override fun createSession(
            client: TerminalSessionClient,
            name: String?,
            guestCommand: String?,
        ): TerminalSession {
            commandCreates += name to guestCommand
            lastClient = client
            return factory(name).also { sessions += it }
        }

        override fun detachClient(fallback: TerminalSessionClient) {
            detachedClients += fallback
        }

        override fun setKeepAwake(enabled: Boolean) {}
    }
}
