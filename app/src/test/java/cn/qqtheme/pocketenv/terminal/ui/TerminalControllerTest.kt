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
import android.content.ClipData
import android.content.ClipboardManager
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
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.runtime.storage.DownloadsStore
import cn.qqtheme.pocketenv.runtime.storage.ExportedFile
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.shared.model.Projects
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
import org.junit.Assert.assertFalse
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
    fun `安装后构建会话结束时拉起安装器`() {
        val created = newSession(name = "run", title = "run")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(created.emulator).thenReturn(emulator)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        val apk =
            StorageBridge(activity()).guestToHost("/sdcard/Download/built.apk")!!.apply {
                parentFile?.mkdirs()
                writeText("apk")
            }
        Mockito.`when`(screen.transcriptText).thenReturn("building...\n${"UBOX_APK=/sdcard/Download/built.apk"}\n")
        val fixture = fixture(FakeTerminalApi { created })

        fixture.controller.onAttach(
            TerminalRoute(command = "make apk", name = "run", dir = "/work/app", installAfterBuild = true),
        )
        fixture.connect()
        val client = fixture.api.lastClient ?: error("未捕获会话客户端")
        client.onSessionFinished(created)

        val started = fixture.host.startedIntents.single()
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertTrue(started.data.toString().endsWith("built.apk"))
        fixture.controller.onDetach()
    }

    @Test
    fun `会话结束把导出标记交给下载目录`() {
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
        assertTrue("导出后删除本地副本", !backup.exists())
        fixture.controller.onDetach()
    }

    private class RecordingDownloads : DownloadsStore {
        val exported = mutableListOf<String>()
        var fail = false

        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? {
            if (fail) return null
            exported.add(source.name)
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
    fun `唤醒锁开关同步状态`() {
        val existing = newSession(name = "shell")
        val fixture = fixture(FakeTerminalApi().apply { sessions += existing })
        fixture.controller.onAttach(TerminalRoute(session = 0))
        fixture.connect()

        fixture.controller.onToggleWakeLock()
        assertTrue(fixture.api.wakeLockHeld)
        assertTrue(fixture.controller.ui.wakeLock)

        fixture.controller.onToggleWakeLock()
        assertFalse(fixture.api.wakeLockHeld)
        assertFalse(fixture.controller.ui.wakeLock)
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

    @Test
    fun `额外按键复制会把当前终端内容写入剪贴板`() {
        val screen = Mockito.mock(TerminalBuffer::class.java)
        Mockito.`when`(screen.transcriptText).thenReturn("line1\nline2\n\n")
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        Mockito.`when`(emulator.screen).thenReturn(screen)
        val created = newSession(title = "bash")
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })
        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()

        fixture.controller.onExtraKey("COPY")

        val clipboard = fixture.host.activity.getSystemService(ClipboardManager::class.java)
        assertEquals(
            "line1\nline2",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                ?.toString(),
        )
        fixture.controller.onDetach()
    }

    @Test
    fun `额外按键粘贴会把剪贴板文本交给终端模拟器`() {
        val emulator = Mockito.mock(TerminalEmulator::class.java)
        val created = newSession(title = "bash")
        Mockito.`when`(created.emulator).thenReturn(emulator)
        val fixture = fixture(FakeTerminalApi { created })
        fixture.host.activity
            .getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("terminal", "echo hi"))
        fixture.controller.onAttach(TerminalRoute())
        fixture.connect()

        fixture.controller.onExtraKey("PASTE")

        Mockito.verify(emulator).paste("echo hi")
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
    fun `明亮主题下会话挂载应用浅色终端色板`() {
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
    fun `暗夜主题下会话挂载保持termux默认色板`() {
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
        override val treeLauncher: ActivityResultLauncher<Intent> get() = error("未使用")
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

        override fun openSettings(
            tab: Int?,
            openGitConfig: Boolean,
        ) {}

        override fun navigateToTerminal(route: TerminalRoute) {}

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
        var wakeLockHeld = false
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

        override fun isWakeLockHeld(): Boolean = wakeLockHeld

        override fun setWakeLock(hold: Boolean) {
            wakeLockHeld = hold
        }
    }
}
