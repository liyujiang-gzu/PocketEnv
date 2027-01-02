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
package cn.qqtheme.pocketenv.settings.ui

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.TestRootfs
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.host.AppHost
import cn.qqtheme.pocketenv.host.Navigator
import cn.qqtheme.pocketenv.host.TerminalRoute
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.runtime.provider.SafAccess
import cn.qqtheme.pocketenv.runtime.storage.DownloadsStore
import cn.qqtheme.pocketenv.runtime.storage.ExportedFile
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.settings.repository.RestoreCopy
import cn.qqtheme.pocketenv.settings.repository.RootfsDownloadResult
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.shared.model.AppLanguage
import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.Shell
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import cn.qqtheme.pocketenv.shared.util.LocaleOverride
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** 设置页控制器直接行为：生命周期绑定、备份恢复编排、权限跳转与状态回读。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsControllerTest {
    private val app = RuntimeEnvironment.getApplication()
    private lateinit var activityController: ActivityController<ComponentActivity>
    private lateinit var activity: ComponentActivity
    private lateinit var host: FakeHost
    private lateinit var navigator: FakeNavigator
    private lateinit var viewModel: SettingsViewModel
    private lateinit var repository: FakeSettingsRepository
    private lateinit var controller: SettingsController

    @Before
    fun setUp() {
        SnackbarManager.clearQueue()
        SnackbarManager.dismissCurrent()
        runBlocking {
            SafAccess.setGranted(app, false)
            Prefs(app).clear()
        }
        app
            .getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
        StorageBridge(app).restoreDir.deleteRecursively()
        activityController = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity = activityController.get()
        host = FakeHost(activity)
        navigator = FakeNavigator()
        viewModel = SettingsViewModel(app)
        repository = FakeSettingsRepository(app)
        viewModel.repository = repository
        controller = SettingsController(host, navigator, viewModel)
    }

    @After
    fun tearDown() {
        SnackbarManager.dismissCurrent()
        SnackbarManager.clearQueue()
        StorageBridge(app).restoreDir.deleteRecursively()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        runCatching { activityController.destroy() }
    }

    @Test
    fun `安装中日韩字体跳转终端执行apt`() =
        runBlocking {
            controller.onInstallFont(CjkFonts.find("lxgw_wenkai")!!)

            await { navigator.routes.isNotEmpty() }
            val route = navigator.routes.single()
            assertEquals("ubox-install apt fonts-lxgw-wenkai", route.command)
            val fontName = app.getString(R.string.font_lxgw_wenkai)
            assertTrue("标题应带字体名", route.name.orEmpty().contains(fontName))
        }

    @Test
    fun `发行版更新类动作直接跳终端执行`() {
        controller.onDistroAction(DistroActions.UPDATE_INDEX)
        controller.onDistroAction(DistroActions.CLEAN_ORPHANS)

        assertEquals(
            listOf(
                DistroActions.UPDATE_INDEX_COMMAND,
                DistroActions.CLEAN_ORPHANS_COMMAND,
            ),
            navigator.routes.map { it.command },
        )
    }

    @Test
    fun `已安装工具重装走更新命令`() {
        controller.onReinstallTool(Toolbox.require("opencode"))
        controller.onReinstallTool(Toolbox.require("pi"))
        controller.onReinstallTool(Toolbox.require("claude"))

        assertEquals(
            listOf(
                "opencode upgrade",
                "pi update",
                Toolbox.require("claude").installCommand(),
            ),
            navigator.routes.map { it.command },
        )
    }

    @Test
    fun `Node父卡配置弹出两项表单`() {
        controller.onConfigureTool("node")
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(2, form.fields.size)
    }

    @Test
    fun `Python父卡配置弹出两项表单`() {
        controller.onConfigureTool("python")
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(2, form.fields.size)
    }

    @Test
    fun `gen-image 启动器缺失时安装按已保存配置重写启动器`() =
        runBlocking {
            Prefs(app).putGenImageConfig(GenImageConfig("https://x", "k", "m"))
            viewModel.ui.installed = mapOf("node" to true, "gen-image" to false)

            controller.onInstallTool(Toolbox.find("gen-image")!!)

            await { navigator.routes.isNotEmpty() }
            val command =
                navigator.routes
                    .single()
                    .command
                    .orEmpty()
            assertTrue("应重写启动器", command.contains("cat > " + Toolbox.genImageLauncherPath()))
            assertTrue("应带已保存的配置", command.contains("GEN_IMAGE_BASE_URL='https://x'"))
            assertFalse("安装不应改动智能体注册", command.contains("mcp add"))
        }

    @Test
    fun `gen-image 未配置时安装回到配置入口`() =
        runBlocking {
            viewModel.ui.installed = mapOf("node" to true, "gen-image" to false)

            controller.onInstallTool(Toolbox.find("gen-image")!!)

            await { viewModel.ui.dialog is DialogState.Form }
            assertTrue("配置缺失时应先弹配置表单", navigator.routes.isEmpty())
        }

    @Test
    fun `进入设置页恢复Playwright上次下载组合`() =
        runBlocking {
            Prefs(app).putPlaywrightBrowserChoice("firefox_npmmirror")

            controller.onAttach()

            await { viewModel.ui.playwrightBrowserChoice == "firefox_npmmirror" }

            // 清理避免污染同 DataStore 的后续用例
            Prefs(app).putPlaywrightBrowserChoice("")
        }

    @Test
    fun `恢复时列出公共备份目录的增量备份及元数据`() =
        runBlocking {
            val oldUri = Uri.parse("content://downloads/old")
            val newUri = Uri.parse("content://downloads/new")
            val checksumUri = Uri.parse("content://downloads/new.sha256")
            val oldTime =
                java.time.LocalDateTime
                    .of(2026, 1, 1, 12, 0, 0)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            val downloads =
                FakeDownloads(
                    listOf(
                        ExportedFile("ubuntu-delta-20260101-120000.tar.gz", oldUri, 100, oldTime),
                        ExportedFile("ubuntu-delta-20260102-120000.tar.gz", newUri, 200, oldTime),
                        ExportedFile("ubuntu-delta-20260102-120000.tar.gz.sha256", checksumUri, 70, oldTime),
                        ExportedFile("rootfs.tar.gz", Uri.parse("content://downloads/rootfs"), 300, oldTime),
                    ),
                    contents = mapOf(checksumUri to "hash-new  ubuntu-delta-20260102-120000.tar.gz\n"),
                )
            controller.storage = StorageBridge(app, downloads)

            controller.onRestore()

            await { viewModel.ui.dialog is DialogState.RestoreBackups }
            val dialog = viewModel.ui.dialog as DialogState.RestoreBackups
            assertEquals(app.getString(R.string.settings_restore_pick_system), dialog.pickerLabel)
            assertEquals(
                listOf("ubuntu-delta-20260102-120000.tar.gz", "ubuntu-delta-20260101-120000.tar.gz"),
                dialog.items.map { it.name },
            )
            assertTrue("应展示 hash", dialog.items[0].hash.contains("hash-new"))
            assertTrue("缺失校验应显示未提供", dialog.items[1].hash.contains(app.getString(R.string.settings_restore_copy_sha_missing)))
            assertTrue("应展示时间", dialog.items[0].time.contains("2026-01-02 12:00"))
            assertTrue("应展示大小", dialog.items[0].size.contains("200"))

            // 首项为系统文件选择器，备份项下标从 1 开始
            viewModel.onDialogEvent(DialogEvent.RestoreBackupPicked(2))

            await { viewModel.ui.dialog is DialogState.Confirm }
            assertTrue(
                "确认文案应含所选备份",
                (viewModel.ui.dialog as DialogState.Confirm).message.contains("ubuntu-delta-20260101-120000.tar.gz"),
            )
        }

    @Test
    fun `取消无备份提示不重置`() =
        runBlocking {
            repository.incrementalBackup = false
            var resetCalled = false
            controller.onResetEnvironment = { resetCalled = true }

            controller.onReset()

            await { viewModel.ui.dialog is DialogState.Confirm }
            viewModel.onDialogEvent(DialogEvent.Dismiss)
            assertFalse("取消不应重置", resetCalled)
            assertNull(viewModel.ui.dialog)
        }

    @Test
    fun `取消rootfs下载提示不重置`() =
        runBlocking {
            repository.incrementalBackup = true
            repository.rootfsArchive = false
            var resetCalled = false
            controller.onResetEnvironment = { resetCalled = true }

            controller.onReset()

            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_no_rootfs_title) }
            viewModel.onDialogEvent(DialogEvent.Dismiss)
            assertFalse("取消下载不应重置", resetCalled)
            assertEquals(0, repository.downloadCalls)
        }

    @Test
    fun `下载成功但导出失败时提示警告`() =
        runBlocking {
            repository.incrementalBackup = false
            repository.rootfsArchive = false
            repository.downloadExported = false
            SnackbarManager.clearQueue()
            controller.onResetEnvironment = { }

            controller.onReset()
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_no_backup_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_no_rootfs_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

            await { SnackbarManager.lastMessage?.message == app.getString(R.string.settings_reset_download_warn) }
        }

    @Test
    fun `缺少增量备份时提示可忽略继续`() =
        runBlocking {
            repository.incrementalBackup = false
            repository.rootfsArchive = true
            var resetCalled = false
            controller.onResetEnvironment = { resetCalled = true }

            controller.onReset()

            await { viewModel.ui.dialog is DialogState.Confirm }
            val first = viewModel.ui.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.settings_reset_no_backup_title), first.title)
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_row_reset) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_risk_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertTrue(resetCalled)
        }

    @Test
    fun `缺少rootfs归档时先下载再确认`() =
        runBlocking {
            repository.incrementalBackup = true
            repository.rootfsArchive = false
            var resetCalled = false
            controller.onResetEnvironment = { resetCalled = true }

            controller.onReset()

            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_no_rootfs_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)

            await { repository.downloadCalls == 1 }
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_row_reset) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_risk_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertTrue(resetCalled)
        }

    @Test
    fun `备份与归档齐全时直接进入确认`() =
        runBlocking {
            repository.incrementalBackup = true
            repository.rootfsArchive = true
            var resetCalled = false
            controller.onResetEnvironment = { resetCalled = true }

            controller.onReset()

            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_row_reset) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_risk_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertTrue(resetCalled)
        }

    @Test
    fun `重置经两次确认后触发宿主重置动作`() =
        runBlocking {
            var resetCalled = false
            controller.onResetEnvironment = { resetCalled = true }

            // 第一层确认
            controller.onReset()
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_row_reset) }

            // 取消不触发
            viewModel.onDialogEvent(DialogEvent.Dismiss)
            assertFalse("取消不应触发重置", resetCalled)
            assertNull(viewModel.ui.dialog)

            // 二次确认后才触发
            controller.onReset()
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_row_reset) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_risk_title) }
            assertFalse("风险确认前不应触发重置", resetCalled)
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertTrue("二次确认后应触发宿主重置动作", resetCalled)
            assertNull(viewModel.ui.dialog)
        }

    @Test
    fun `选择三态持久化主题`() {
        controller.onSelectTheme(ThemeMode.DARK)
        await { runBlocking { Prefs(app).themeMode() } == ThemeMode.DARK }
        assertEquals(ThemeMode.DARK, viewModel.ui.themeMode)

        controller.onSelectTheme(ThemeMode.LIGHT)
        await { runBlocking { Prefs(app).themeMode() } == ThemeMode.LIGHT }
        assertEquals(ThemeMode.LIGHT, viewModel.ui.themeMode)

        controller.onSelectTheme(ThemeMode.SYSTEM)
        await { runBlocking { Prefs(app).themeMode() } == ThemeMode.SYSTEM }
        assertEquals(ThemeMode.SYSTEM, viewModel.ui.themeMode)
    }

    @Test
    fun `启动加载持久化主题`() {
        runBlocking { Prefs(app).putThemeMode(ThemeMode.DARK) }
        val fresh = SettingsViewModel(app)
        await { fresh.ui.themeMode == ThemeMode.DARK }
    }

    @Test
    fun `选择界面语言弹重启确认并持久化镜像`() =
        runBlocking {
            try {
                controller.onSelectLanguage(AppLanguage.EN)

                assertEquals(AppLanguage.EN, viewModel.ui.language)
                assertEquals("选择语言不应立即重建页面", 0, host.recreateCount)
                val dialog = viewModel.ui.dialog
                assertTrue("选择语言应弹重启确认框，实际：$dialog", dialog is DialogState.Confirm)
                assertEquals(
                    app.getString(R.string.settings_language_restart_title),
                    (dialog as DialogState.Confirm).title,
                )
                val sp = app.getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
                assertEquals(AppLanguage.EN.name, sp.getString(AppLanguage.MIRROR_KEY, null))
                await { runBlocking { Prefs(app).language() } == AppLanguage.EN }

                // 确认后应用语言并复用项目页重启：拉起目标页、清空旧任务
                controller.onDialogEvent(DialogEvent.ConfirmPressed)
                assertNull("确认后应关闭弹窗", viewModel.ui.dialog)
                assertEquals(
                    "确认后应把语言应用到 Application 资源",
                    "en",
                    app.resources.configuration.locales[0]
                        .language,
                )
                val started = Shadows.shadowOf(activity).nextStartedActivity
                assertEquals(
                    "确认后应拉起重启目标页，实际：$started",
                    ComponentActivity::class.java.name,
                    started?.component?.className,
                )
                assertTrue(
                    "重启意图应清空旧任务",
                    started?.flags?.and(Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0,
                )

                // 重复选择当前语言不再弹窗
                controller.onSelectLanguage(AppLanguage.EN)
                assertNull("重复选择当前语言不应弹窗", viewModel.ui.dialog)
                assertEquals(0, host.recreateCount)
            } finally {
                runBlocking { Prefs(app).putLanguage(AppLanguage.SYSTEM) }
                LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
            }
        }

    @Test
    fun `镜像缺失时从DataStore恢复语言并回填镜像`() =
        runBlocking {
            try {
                Prefs(app).putLanguage(AppLanguage.EN)
                app
                    .getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
                LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)

                val fresh = SettingsViewModel(app)
                await { fresh.ui.language == AppLanguage.EN }
                assertEquals(
                    "en",
                    app.resources.configuration.locales[0]
                        .language,
                )
                val sp = app.getSharedPreferences(AppLanguage.MIRROR_SP, Context.MODE_PRIVATE)
                assertEquals(AppLanguage.EN.name, sp.getString(AppLanguage.MIRROR_KEY, null))
            } finally {
                runBlocking { Prefs(app).putLanguage(AppLanguage.SYSTEM) }
                LocaleOverride.applyToApplication(app, AppLanguage.SYSTEM)
            }
        }

    @Test
    fun `恢复主题不覆盖用户已选模式`() =
        runBlocking {
            // 竞态守卫回归钉：init 慢加载不得覆盖用户在加载窗口内已做的选择。
            Prefs(app).putThemeMode(ThemeMode.DARK)
            val fresh = SettingsViewModel(app)
            fresh.ui.themeMode = ThemeMode.LIGHT
            fresh.restorePersistedTheme()
            assertEquals(ThemeMode.LIGHT, fresh.ui.themeMode)
            assertTrue(fresh.ui.themeLoaded)
        }

    @Test
    fun `主题加载完成后置位加载标记`() {
        // splash 钳制依据：标记翻转即主题已落定，MainActivity 据此放行 splash。
        val fresh = SettingsViewModel(app)
        await { fresh.ui.themeLoaded }
        assertEquals(ThemeMode.SYSTEM, fresh.ui.themeMode)
    }

    @Test
    fun `onAttach 绑定服务并初始化状态，连接后同步 SSH 运行态，onDetach 解绑并折叠分区`() {
        viewModel.expandGitSection()

        controller.onAttach()

        assertEquals(1, host.bindCount)
        assertEquals(app.getString(R.string.settings_reading), viewModel.ui.kernel)
        assertEquals(app.getString(R.string.settings_reading), viewModel.ui.distro)
        assertEquals(app.getString(R.string.settings_reading), viewModel.ui.mirror)
        assertTrue(viewModel.ui.appVersion.isNotEmpty())
        assertTrue(viewModel.ui.copyright.isNotEmpty())
        assertNotNull(host.boundConnection)

        host.connect(FakeSshApi(running = true))
        assertTrue("连接后应刷新 SSH 运行态", viewModel.ui.sshRunning)

        controller.onDetach()

        assertEquals(1, host.unbindCount)
        assertSame(host.boundConnection, host.unboundConnection)
        assertFalse("离开设置页应折叠 Git 卡", viewModel.ui.gitSectionExpanded)
    }

    @Test
    fun `handleBackupPicked 拒绝非备份扩展名并提示`() {
        controller.handleBackupPicked(backupUri("not-a-backup.zip"))

        assertNull("非法备份文件不应弹出恢复确认", viewModel.ui.dialog)
        assertEquals(app.getString(R.string.settings_backup_pick_hint), SnackbarManager.lastMessage?.message)
        assertEquals(SnackbarType.INFO, SnackbarManager.lastMessage?.type)
    }

    @Test
    fun `handleBackupPicked 净化备份文件名并展示恢复确认`() {
        controller.handleBackupPicked(backupUri("../evil.tar.gz"))

        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.settings_restore_title), dialog.title)
        assertEquals(app.getString(R.string.settings_restore_message, ".._evil.tar.gz"), dialog.message)
    }

    @Test
    fun `SSH 未运行时恢复直接进入终端且不调用 stopSsh`() {
        val ssh = FakeSshApi(running = false, events = navigator.events)
        host.connect(ssh)
        val name = "restore-not-running.tar.gz"
        val uri = stubArchive("content://cn.qqtheme.pocketenv.test/not-running")

        controller.copyAndRestore(uri, name)

        await { navigator.routes.isNotEmpty() }
        assertEquals(0, ssh.stopCalls)
        assertEquals(listOf("navigate"), navigator.events)
        val guestPath = StorageBridge.RESTORE_GUEST_DIR + "/" + name
        assertEquals(repository.restoreCommand(guestPath), navigator.routes.single().command)
    }

    @Test
    fun `SSH 运行时恢复先停止 SSH 再进入终端`() {
        val ssh = FakeSshApi(running = true, events = navigator.events)
        host.connect(ssh)
        val name = "restore-running.tar.gz"
        val uri = stubArchive("content://cn.qqtheme.pocketenv.test/running")

        controller.copyAndRestore(uri, name)

        await { navigator.routes.isNotEmpty() }
        assertEquals(1, ssh.stopCalls)
        assertEquals(listOf("stopSsh", "navigate"), navigator.events)
        val guestPath = StorageBridge.RESTORE_GUEST_DIR + "/" + name
        assertEquals(repository.restoreCommand(guestPath), navigator.routes.single().command)
    }

    @Test
    fun `SSH 停止失败时仍继续进入恢复终端`() {
        val ssh = FakeSshApi(running = true, stopError = IOException("stop failed"), events = navigator.events)
        host.connect(ssh)
        val name = "restore-stop-error.tar.gz"
        val uri = stubArchive("content://cn.qqtheme.pocketenv.test/stop-error")

        controller.copyAndRestore(uri, name)

        await { navigator.routes.isNotEmpty() }
        assertEquals(1, ssh.stopCalls)
        assertEquals(listOf("stopSsh", "navigate"), navigator.events)
    }

    @Test
    fun `进入设置页检测到待恢复副本时按时间倒序展示信息`() =
        runBlocking {
            val dir = StorageBridge(app).restoreDir.apply { mkdirs() }
            val old = File(dir, "old.tar.gz").apply { writeText("old") }
            val latest = File(dir, "new.tgz").apply { writeText("newer") }
            File(dir, "new.tgz.sha256").writeText("abc123  new.tgz\n")
            old.setLastModified(1_000L)
            latest.setLastModified(2_000L)

            controller.onAttach()

            await { viewModel.ui.dialog is DialogState.RestoreCopies }
            val dialog = viewModel.ui.dialog as DialogState.RestoreCopies
            assertEquals(listOf("new.tgz", "old.tar.gz"), dialog.items.map { it.name })
            assertEquals("abc123", dialog.items[0].sha256)
            assertTrue("应展示大小", dialog.items[0].size.isNotEmpty())
            assertTrue("应展示修改时间", dialog.items[0].modifiedAt.isNotEmpty())
            assertTrue("缺失校验值由渲染层显示未提供", dialog.items[1].sha256.isEmpty())
        }

    @Test
    fun `进入设置页无待恢复副本时不弹窗`() =
        runBlocking {
            controller.onAttach()

            await { repository.listCalls > 0 }
            assertNull(viewModel.ui.dialog)
        }

    @Test
    fun `待恢复副本读取失败时不阻断设置页`() =
        runBlocking {
            repository.listError = IOException("denied")
            controller.onAttach()

            await { repository.listCalls > 0 }
            assertNull(viewModel.ui.dialog)
        }

    @Test
    fun `重新恢复先弹确认框确认后停SSH并跳终端执行带清理恢复命令`() =
        runBlocking {
            val name = "ubuntu-delta.tar.gz"
            val archive =
                File(StorageBridge(app).restoreDir.apply { mkdirs() }, name).apply {
                    writeText("backup")
                }
            val ssh = FakeSshApi(running = true, events = navigator.events)
            host.connect(ssh)

            controller.onAttach()
            await { viewModel.ui.dialog is DialogState.RestoreCopies }
            controller.onDialogEvent(DialogEvent.RestoreCopyRestoreClicked(name))
            val confirm = viewModel.ui.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.settings_restore_title), confirm.title)
            assertEquals(app.getString(R.string.settings_restore_message, name), confirm.message)
            assertEquals("确认前不应停止 SSH", 0, ssh.stopCalls)

            controller.onDialogEvent(DialogEvent.ConfirmPressed)

            await { navigator.routes.isNotEmpty() }
            assertEquals(1, ssh.stopCalls)
            assertEquals(listOf("stopSsh", "navigate"), navigator.events)
            val guestPath = StorageBridge.RESTORE_GUEST_DIR + "/" + name
            val quoted = Shell.quote(guestPath)
            assertEquals(
                "ubox-restore $quoted && rm -f $quoted ${Shell.quote(guestPath + ".sha256")}",
                navigator.routes.single().command,
            )
            assertTrue("宿主副本保留到 guest 命令成功清理", archive.isFile)
        }

    @Test
    fun `删除副本二次确认后删除归档与旁文件并刷新剩余列表`() =
        runBlocking {
            val dir = StorageBridge(app).restoreDir.apply { mkdirs() }
            val old = File(dir, "old.tar.gz").apply { writeText("old") }
            val sidecar = File(dir, "old.tar.gz.sha256").apply { writeText("hash") }
            val latest = File(dir, "new.tgz").apply { writeText("new") }
            old.setLastModified(1_000L)
            latest.setLastModified(2_000L)

            controller.onAttach()
            await { viewModel.ui.dialog is DialogState.RestoreCopies }

            controller.onDialogEvent(DialogEvent.RestoreCopyDeleteClicked(old.name))
            val confirm = viewModel.ui.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.settings_restore_copy_delete_title), confirm.title)
            assertTrue("删除确认需危险色", confirm.danger)
            assertTrue("确认前不得删除归档或旁文件", old.exists() && sidecar.exists())

            controller.onDialogEvent(DialogEvent.ConfirmPressed)

            await { (viewModel.ui.dialog as? DialogState.RestoreCopies)?.items?.map { it.name } == listOf("new.tgz") }
            assertFalse(old.exists())
            assertFalse(sidecar.exists())
            assertTrue(latest.exists())

            controller.onDialogEvent(DialogEvent.RestoreCopyDeleteClicked(latest.name))
            controller.onDialogEvent(DialogEvent.ConfirmPressed)

            await { repository.deleteCalls >= 2 && !latest.exists() && viewModel.ui.dialog == null }
            assertNull(viewModel.ui.dialog)
        }

    @Test
    fun `删除副本失败时保留文件并提示错误`() =
        runBlocking {
            val dir = StorageBridge(app).restoreDir.apply { mkdirs() }
            val archive = File(dir, "keep.tar.gz").apply { writeText("archive") }
            repository.deleteOverride = false

            controller.onAttach()
            await { viewModel.ui.dialog is DialogState.RestoreCopies }
            controller.onDialogEvent(DialogEvent.RestoreCopyDeleteClicked(archive.name))
            controller.onDialogEvent(DialogEvent.ConfirmPressed)

            await { SnackbarManager.lastMessage?.type == SnackbarType.ERROR }
            assertTrue("删除失败必须保留文件", archive.exists())
            assertTrue("删除失败后仍展示待恢复列表", viewModel.ui.dialog is DialogState.RestoreCopies)
        }

    @Test
    fun `切换 Ubuntu 访问授权写入状态并回读持久化结果`() {
        controller.onUbuntu()

        assertTrue(viewModel.ui.ubuntu)
        assertTrue("切换后内存缓存应同步置位", SafAccess.granted())
        awaitPersistedSaf(expected = true)

        controller.onUbuntu()

        assertFalse(viewModel.ui.ubuntu)
        assertFalse("再次切换后内存缓存应同步清除", SafAccess.granted())
        awaitPersistedSaf(expected = false)
    }

    @Test
    fun `onResume 回读权限与授权开关并触发状态刷新`() {
        TestRootfs.fakeInstalled(app)
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val power = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        Shadows.shadowOf(power).setIgnoringBatteryOptimizations(app.packageName, true)
        runBlocking { SafAccess.setGranted(app, true) }
        controller.onResume()

        assertTrue(viewModel.ui.notification)
        assertTrue(viewModel.ui.battery)
        assertTrue(viewModel.ui.ubuntu)
        await { repository.statusCalls > 0 }
    }

    @Test
    fun `未安装环境时 onResume 不触发状态检测`() {
        TestRootfs.reset(app)
        controller.onResume()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, repository.statusCalls)
    }

    @Test
    fun `电池优化入口打开本应用请求页`() {
        controller.onBattery()

        val intent = host.startedIntents.single()
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, intent.action)
        assertEquals("package:${app.packageName}", intent.dataString)
    }

    @Test
    fun `未授权通知时请求运行时权限`() {
        controller.onNotification()

        val request = Shadows.shadowOf(activity).lastRequestedPermission
        assertNotNull(request)
        assertEquals(
            arrayOf(Manifest.permission.POST_NOTIFICATIONS).toList(),
            request!!.requestedPermissions.toList(),
        )
        assertTrue(host.startedIntents.isEmpty())
    }

    @Test
    fun `已授权通知时打开系统通知设置页`() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        controller.onNotification()

        assertNull(Shadows.shadowOf(activity).lastRequestedPermission)
        val intent = host.startedIntents.single()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun `权限入口启动失败时统一提示错误`() {
        host.failStartActivity = true
        val expected = app.getString(R.string.project_permissions_open_failed)

        controller.onBattery()
        assertEquals(expected, SnackbarManager.lastMessage?.message)
        assertEquals(SnackbarType.ERROR, SnackbarManager.lastMessage?.type)

        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        SnackbarManager.clearQueue()
        controller.onNotification()
        assertEquals(expected, SnackbarManager.lastMessage?.message)
        assertEquals(SnackbarType.ERROR, SnackbarManager.lastMessage?.type)
    }

    @Test
    fun `applyRouteTab 只在显式指定分区时切换`() {
        controller.onSelectTab(2)

        controller.applyRouteTab(null)
        assertEquals("返回设置页不应重置分区", 2, controller.ui.tab)

        controller.applyRouteTab(1)
        assertEquals("显式分区应生效", 1, controller.ui.tab)

        controller.applyRouteTab(9)
        assertEquals("越界分区收敛到最后一个 tab", 3, controller.ui.tab)
    }

    @Test
    fun `Git设置入口用搜索过滤定位Git卡`() {
        viewModel.setToolQuery("zzz")

        controller.openGitConfig()

        val gitTitle = RuntimeEnvironment.getApplication().getString(R.string.tool_git_title)
        assertEquals("应用 Git 关键词过滤", gitTitle, viewModel.ui.toolQuery)
        assertTrue("Git 卡配置项应展开", viewModel.ui.gitSectionExpanded)
        assertEquals(1, viewModel.ui.tab)
    }

    @Test
    fun `切换标签清空搜索关键词`() {
        viewModel.setToolQuery("node")

        controller.onSelectTab(2)

        assertEquals("", viewModel.ui.toolQuery)
    }

    @Test
    fun `离开设置页清空搜索与折叠集合`() {
        viewModel.setToolQuery("node")
        viewModel.toggleSection("section_vcs")

        controller.onDetach()

        assertEquals("", viewModel.ui.toolQuery)
        assertTrue("折叠集合应清空", viewModel.ui.expandedSections.isEmpty())
    }

    @Test
    fun `了解专业版经全局导航打开内置网页而不外跳浏览器`() {
        controller.onDownloadPro()

        assertTrue("应请求导航到内置专业版页", navigator.proOpened)
        assertTrue("不应启动外部浏览器 Activity", host.startedIntents.isEmpty())
    }

    @Test
    fun `了解桌面版经全局导航打开内置网页而不外跳浏览器`() {
        controller.onDesktopVersion()

        assertTrue("应请求导航到内置桌面版页", navigator.desktopOpened)
        assertTrue("不应启动外部浏览器 Activity", host.startedIntents.isEmpty())
    }

    private fun backupUri(displayName: String): Uri {
        val authority = "cn.qqtheme.pocketenv.test.${displayName.hashCode()}"
        val provider =
            object : ContentProvider() {
                override fun onCreate(): Boolean = true

                override fun query(
                    uri: Uri,
                    projection: Array<out String>?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                    sortOrder: String?,
                ): Cursor =
                    MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
                        addRow(arrayOf(displayName))
                    }

                override fun getType(uri: Uri): String? = null

                override fun insert(
                    uri: Uri,
                    values: ContentValues?,
                ): Uri? = null

                override fun delete(
                    uri: Uri,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                ): Int = 0

                override fun update(
                    uri: Uri,
                    values: ContentValues?,
                    selection: String?,
                    selectionArgs: Array<out String>?,
                ): Int = 0
            }
        ShadowContentResolver.registerProviderInternal(authority, provider)
        return Uri.parse("content://$authority/backup")
    }

    private fun stubArchive(uriString: String): Uri {
        val uri = Uri.parse(uriString)
        Shadows.shadowOf(app.contentResolver).registerInputStream(uri, ByteArrayInputStream(byteArrayOf(1, 2, 3)))
        return uri
    }

    private fun archiveFile(name: String): File = File(StorageBridge(app).restoreDir, name)

    /** 推进主线程让落盘协程继续，并轮询 DataStore 收敛；30s 超时容错满载。 */
    private fun awaitPersistedSaf(expected: Boolean) {
        val looper = Shadows.shadowOf(android.os.Looper.getMainLooper())
        val prefs = Prefs(app)
        runBlocking {
            withTimeout(30_000) {
                while (prefs.boolean(prefs.safGranted) != expected) {
                    looper.idle()
                    delay(10)
                }
            }
        }
    }

    private class FakeSettingsRepository(
        context: Context,
    ) : SettingsRepository(context) {
        @Volatile
        var statusCalls = 0

        @Volatile
        var incrementalBackup = true

        @Volatile
        var rootfsArchive = true

        @Volatile
        var downloadCalls = 0

        @Volatile
        var listCalls = 0

        @Volatile
        var listError: Exception? = null

        @Volatile
        var deleteCalls = 0

        var deleteOverride: Boolean? = null

        override fun listRestoreCopies(): List<RestoreCopy> {
            listCalls++
            listError?.let { throw it }
            return super.listRestoreCopies()
        }

        override fun deleteRestoreCopy(name: String): Boolean {
            deleteCalls++
            return deleteOverride ?: super.deleteRestoreCopy(name)
        }

        override fun statusScriptOutput(): String {
            statusCalls++
            return ""
        }

        override suspend fun hasIncrementalBackup(): Boolean = incrementalBackup

        override suspend fun rootfsArchiveExists(): Boolean = rootfsArchive

        @Volatile
        var downloadExported = true

        override suspend fun downloadRootfsArchive(progress: RootfsDownloader.Progress): RootfsDownloadResult {
            downloadCalls++
            incrementalBackup = true
            rootfsArchive = true
            return RootfsDownloadResult(
                File(RuntimeEnvironment.getApplication().cacheDir, "rootfs.tar.gz").apply { writeText("rootfs") },
                downloadExported,
            )
        }
    }

    private class FakeDownloads(
        private val files: List<ExportedFile>,
        private val contents: Map<Uri, String> = emptyMap(),
    ) : DownloadsStore {
        override fun export(
            source: File,
            relativePath: String,
            mime: String,
        ): Uri? = null

        override fun list(
            relativePath: String,
            namePrefix: String,
            suffix: String,
        ): List<ExportedFile> = files.filter { it.name.startsWith(namePrefix) && it.name.endsWith(suffix, ignoreCase = true) }

        override fun open(uri: Uri): InputStream? = contents[uri]?.byteInputStream()

        override fun delete(uri: Uri): Boolean = true
    }

    private class FakeSshApi(
        var running: Boolean,
        private val stopError: Exception? = null,
        private val events: MutableList<String>? = null,
    ) : SshApi {
        var stopCalls = 0

        override fun isSshRunning(): Boolean = running

        override fun startSsh() {
            running = true
        }

        override fun stopSsh(): Boolean {
            stopCalls++
            events?.add("stopSsh")
            stopError?.let { throw it }
            running = false
            return true
        }

        override fun sshLog(): File = File("/tmp/pocketenv-ssh.log")
    }

    private class FakeNavigator : Navigator {
        val routes = mutableListOf<TerminalRoute>()
        val events = mutableListOf<String>()
        var proOpened = false
        var desktopOpened = false

        override fun openSettings(
            tab: Int?,
            openGitConfig: Boolean,
        ) = Unit

        override fun navigateToTerminal(route: TerminalRoute) {
            events.add("navigate")
            routes.add(route)
        }

        override fun openEditor(
            guestPath: String,
            title: String,
        ) = Unit

        override fun openProfessional() {
            proOpened = true
        }

        override fun openDesktop() {
            desktopOpened = true
        }

        override fun openWebPage(
            url: String,
            title: String,
        ) = Unit

        override fun navigateToProjectReset() = Unit

        override fun back() = Unit

        override fun open(
            name: String?,
            command: String?,
        ) = Unit
    }

    private class FakeHost(
        private val delegate: ComponentActivity,
    ) : AppHost,
        LifecycleOwner by delegate,
        ViewModelStoreOwner by delegate {
        var bindCount = 0
        var unbindCount = 0
        var recreateCount = 0
        var boundConnection: ServiceConnection? = null
        var unboundConnection: ServiceConnection? = null
        val startedIntents = mutableListOf<Intent>()
        var failStartActivity = false
        private var onConnected: ((SshApi, TerminalSessionApi) -> Unit)? = null
        private var onDisconnected: (() -> Unit)? = null

        fun connect(ssh: SshApi) {
            onConnected?.invoke(ssh, Mockito.mock(TerminalSessionApi::class.java))
        }

        override val activity: Activity get() = delegate

        override val context: Context get() = delegate

        override val restartTarget: Class<out Activity> get() = ComponentActivity::class.java

        override val backupLauncher: ActivityResultLauncher<Intent> get() = error("测试未使用备份启动器")
        override val importLauncher: ActivityResultLauncher<Intent> get() = error("测试未使用导入启动器")

        override fun startTerminalService() = Unit

        override fun bindTerminalService(
            connection: ServiceConnection,
            flags: Int,
        ): Boolean {
            bindCount++
            boundConnection = connection
            return true
        }

        override fun unbindTerminalService(connection: ServiceConnection) {
            unbindCount++
            unboundConnection = connection
        }

        override val terminalSessionApi: TerminalSessionApi? get() = null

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
                ) = Unit

                override fun onServiceDisconnected(name: ComponentName) {
                    onDisconnected()
                }
            }
        }

        override fun startActivity(intent: Intent) {
            if (failStartActivity) throw IllegalStateException("can't start activity")
            startedIntents.add(intent)
        }

        override fun finish() = Unit

        override fun finishAndRemoveTask() = Unit

        override fun recreate() {
            recreateCount++
        }
    }
}
