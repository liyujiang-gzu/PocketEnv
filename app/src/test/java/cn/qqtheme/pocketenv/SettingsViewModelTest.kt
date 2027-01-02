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

import android.net.Uri
import android.os.Looper
import android.text.format.Formatter
import androidx.lifecycle.ViewModelStore
import cn.qqtheme.pocketenv.await
import cn.qqtheme.pocketenv.runtime.storage.ExportedBackup
import cn.qqtheme.pocketenv.runtime.storage.StorageBridge
import cn.qqtheme.pocketenv.runtime.storage.StorageSpace
import cn.qqtheme.pocketenv.settings.repository.SettingsRepository
import cn.qqtheme.pocketenv.settings.ui.MirrorKinds
import cn.qqtheme.pocketenv.settings.ui.SettingsUiState
import cn.qqtheme.pocketenv.settings.ui.SettingsViewModel
import cn.qqtheme.pocketenv.settings.ui.applyStatus
import cn.qqtheme.pocketenv.settings.ui.backupStorageMessage
import cn.qqtheme.pocketenv.settings.ui.buildGitCredential
import cn.qqtheme.pocketenv.settings.ui.clearFindability
import cn.qqtheme.pocketenv.settings.ui.configureGenImage
import cn.qqtheme.pocketenv.settings.ui.confirmDeleteGitCredential
import cn.qqtheme.pocketenv.settings.ui.confirmRemove
import cn.qqtheme.pocketenv.settings.ui.confirmReset
import cn.qqtheme.pocketenv.settings.ui.confirmRestore
import cn.qqtheme.pocketenv.settings.ui.confirmSkillUninstall
import cn.qqtheme.pocketenv.settings.ui.credentialFor
import cn.qqtheme.pocketenv.settings.ui.expandGitSection
import cn.qqtheme.pocketenv.settings.ui.expandSection
import cn.qqtheme.pocketenv.settings.ui.installGenImageLauncher
import cn.qqtheme.pocketenv.settings.ui.maybeShowBatteryWarning
import cn.qqtheme.pocketenv.settings.ui.mirrorChoices
import cn.qqtheme.pocketenv.settings.ui.onGitConfigAction
import cn.qqtheme.pocketenv.settings.ui.refreshStatus
import cn.qqtheme.pocketenv.settings.ui.saveMcpAgents
import cn.qqtheme.pocketenv.settings.ui.setToolQuery
import cn.qqtheme.pocketenv.settings.ui.showAiSearchRegionPicker
import cn.qqtheme.pocketenv.settings.ui.showBackupConfirm
import cn.qqtheme.pocketenv.settings.ui.showDbUserDialog
import cn.qqtheme.pocketenv.settings.ui.showFfmpegRootsForm
import cn.qqtheme.pocketenv.settings.ui.showGenImageConfigForm
import cn.qqtheme.pocketenv.settings.ui.showGitAuthorForm
import cn.qqtheme.pocketenv.settings.ui.showGitBranchInput
import cn.qqtheme.pocketenv.settings.ui.showGitCredentialForm
import cn.qqtheme.pocketenv.settings.ui.showGitCredentialsList
import cn.qqtheme.pocketenv.settings.ui.showHostCredentialForm
import cn.qqtheme.pocketenv.settings.ui.showMcpAgentPicker
import cn.qqtheme.pocketenv.settings.ui.showNodeConfig
import cn.qqtheme.pocketenv.settings.ui.showPlatformPicker
import cn.qqtheme.pocketenv.settings.ui.showPlaywrightBrowserPicker
import cn.qqtheme.pocketenv.settings.ui.showPythonConfig
import cn.qqtheme.pocketenv.settings.ui.showRestoreList
import cn.qqtheme.pocketenv.settings.ui.sourceChoices
import cn.qqtheme.pocketenv.settings.ui.toggleGitSection
import cn.qqtheme.pocketenv.settings.ui.toggleSection
import cn.qqtheme.pocketenv.settings.ui.toggleVersionGroup
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.GitCredential
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.StatusKeys
import cn.qqtheme.pocketenv.shared.model.ToolSource
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.dataPurgeCommand
import cn.qqtheme.pocketenv.shared.model.installCommand
import cn.qqtheme.pocketenv.shared.model.removeCommand
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import cn.qqtheme.pocketenv.shared.ui.title
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** SettingsViewModel 的同步状态契约：安装结果与镜像/SSH 状态同步。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsViewModelTest {
    private val app = RuntimeEnvironment.getApplication()
    private val viewModel = SettingsViewModel(app)

    @Test
    fun `setToolQuery 写入搜索关键词`() {
        viewModel.setToolQuery("node")
        assertEquals("node", viewModel.ui.toolQuery)
    }

    @Test
    fun `toggleSection 展开后再点收起`() {
        viewModel.toggleSection("section_vcs")
        assertEquals(setOf("section_vcs"), viewModel.ui.expandedSections)

        viewModel.toggleSection("section_vcs")
        assertTrue("再次点击应折叠", viewModel.ui.expandedSections.isEmpty())
    }

    @Test
    fun `toggleSection 同页手风琴只保留一个展开分区`() {
        viewModel.toggleSection("section_vcs")
        viewModel.toggleSection("section_language")

        assertEquals("同页展开新分区应自动收起旧分区", setOf("section_language"), viewModel.ui.expandedSections)
    }

    @Test
    fun `toggleSection 环境与智能页各保留一个展开分区`() {
        viewModel.toggleSection("section_vcs")
        viewModel.toggleSection("settings_section_mcp")
        assertEquals(setOf("section_vcs", "settings_section_mcp"), viewModel.ui.expandedSections)

        viewModel.toggleSection("settings_section_ai_agents")
        assertEquals(
            "智能页展开新分区只收起智能页旧分区",
            setOf("section_vcs", "settings_section_ai_agents"),
            viewModel.ui.expandedSections,
        )

        viewModel.toggleSection("section_language")
        assertEquals(
            "环境页展开新分区只收起环境页旧分区",
            setOf("section_language", "settings_section_ai_agents"),
            viewModel.ui.expandedSections,
        )
    }

    @Test
    fun `toggleSection 网络服务分区按环境页参与手风琴`() {
        viewModel.toggleSection("settings_section_mcp")
        viewModel.toggleSection("section_vcs")
        viewModel.toggleSection("section_network")

        assertEquals(
            "网络服务分区展开应只收起环境页旧分区",
            setOf("settings_section_mcp", "section_network"),
            viewModel.ui.expandedSections,
        )
    }

    @Test
    fun `expandSection 同页互斥且不影响他页`() {
        viewModel.toggleSection("section_vcs")
        viewModel.expandSection("section_language")
        assertEquals(setOf("section_language"), viewModel.ui.expandedSections)

        viewModel.expandSection("settings_section_mcp")
        viewModel.expandSection("settings_section_agent_skills")
        assertEquals(
            "智能页连续展开后只保留最后一个",
            setOf("section_language", "settings_section_agent_skills"),
            viewModel.ui.expandedSections,
        )
    }

    @Test
    fun `clearFindability 同时清空关键词与折叠集合`() {
        viewModel.setToolQuery("node")
        viewModel.toggleSection("section_vcs")

        viewModel.clearFindability()

        assertEquals("", viewModel.ui.toolQuery)
        assertTrue("折叠集合应清空", viewModel.ui.expandedSections.isEmpty())
    }

    @Test
    fun `clearFindability 同时清空版本分组展开`() {
        viewModel.toggleVersionGroup("group_openjdk")

        viewModel.clearFindability()

        assertTrue("版本分组应回到默认折叠", viewModel.ui.expandedVersionGroups.isEmpty())
    }

    @Test
    fun `toggleVersionGroup 展开后再点收起`() {
        viewModel.toggleVersionGroup("group_openjdk")
        assertEquals(setOf("group_openjdk"), viewModel.ui.expandedVersionGroups)

        viewModel.toggleVersionGroup("group_openjdk")
        assertTrue("再次点击应折叠", viewModel.ui.expandedVersionGroups.isEmpty())
    }

    @Test
    fun `取消状态刷新后不投递错误提示`() {
        val store = ViewModelStore()
        // 未安装时刷新会被跳过，这里需预置已安装 rootfs 才走到取消路径
        TestRootfs.fakeInstalled(app)
        val vm = SettingsViewModel(app)
        store.put("settings", vm)
        SnackbarManager.clearQueue()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        vm.repository =
            object : SettingsRepository(app) {
                override fun statusScriptOutput(): String {
                    started.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    throw IllegalStateException("cancelled")
                }
            }

        val job = vm.refreshStatus()
        assertTrue(started.await(5, TimeUnit.SECONDS))
        store.clear()
        release.countDown()
        await(timeoutMs = 3_000) { job.isCompleted }
        assertTrue("取消后的状态刷新应及时完成", job.isCompleted)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNull("取消后的状态刷新不应投递全局错误提示", SnackbarManager.lastMessage)
    }

    @Test
    fun `未安装环境时跳过状态检测不投递错误提示`() {
        TestRootfs.reset(app)
        SnackbarManager.clearQueue()
        var calls = 0
        val vm =
            SettingsViewModel(app).also { model ->
                model.repository =
                    object : SettingsRepository(app) {
                        override fun statusScriptOutput(): String {
                            calls++
                            throw IllegalStateException("未安装时不应执行状态脚本")
                        }
                    }
            }

        val job = vm.refreshStatus()
        await(timeoutMs = 3_000) { job.isCompleted }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals("未安装时不应执行状态脚本", 0, calls)
        assertNull("未安装时不应投递全局错误提示", SnackbarManager.lastMessage)
    }

    @Test
    fun `状态检测进行中环境被重置时不投递错误提示`() {
        TestRootfs.fakeInstalled(app)
        SnackbarManager.clearQueue()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val vm =
            SettingsViewModel(app).also { model ->
                model.repository =
                    object : SettingsRepository(app) {
                        override fun statusScriptOutput(): String {
                            started.countDown()
                            release.await(5, TimeUnit.SECONDS)
                            throw IllegalStateException("environment reset")
                        }
                    }
            }

        val job = vm.refreshStatus()
        assertTrue(started.await(5, TimeUnit.SECONDS))
        // 检测在跑时重置环境：持久化状态转为未安装
        cn.qqtheme.pocketenv.runtime.container
            .Rootfs(app)
            .delete()
        release.countDown()
        await(timeoutMs = 3_000) { job.isCompleted }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertNull("重置引起的检测失败不应提示检查安装状态失败", SnackbarManager.lastMessage)
    }

    @Test
    fun `applyStatus 记录已安装并同步镜像与 SSH 状态`() {
        viewModel.applyStatus(
            mapOf("git" to true, "curl" to false, "sshd" to true, "sshpw" to false),
            "mirror",
            "npm",
            "pypi",
            "go",
            2,
        )

        assertEquals(setOf("git", "sshd"), viewModel.ui.installed.keys)
        assertEquals("mirror", viewModel.currentMirror)
        assertEquals("npm", viewModel.currentNpm)
        assertEquals("pypi", viewModel.currentPypi)
        assertEquals("go", viewModel.currentGo)
        assertEquals("sshd 应同步为已安装", true, viewModel.ui.sshInstalled)
        assertEquals("ssh 公钥数应同步为 2", 2, viewModel.ui.sshKeyCount)
        assertEquals("ssh 密码未设应保持 false", false, viewModel.ui.sshHasPassword)
    }

    @Test
    fun `状态检测解析中日韩字体安装状态`() {
        TestRootfs.fakeInstalled(app)
        val vm =
            SettingsViewModel(app).also { model ->
                model.repository =
                    object : SettingsRepository(app) {
                        override fun statusScriptOutput(): String = "font_noto_cjk=1\nfont_wqy_microhei=0\nfont_lxgw_wenkai=1\nfont_arphic_uming=0"
                    }
            }

        val job = vm.refreshStatus()
        await(timeoutMs = 3_000) { job.isCompleted }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            "只记录已安装的字体",
            mapOf("noto_cjk" to true, "lxgw_wenkai" to true),
            vm.ui.fonts,
        )
    }

    @Test
    fun `状态检测解析 Node 与 Python 当前版本与默认版本`() {
        TestRootfs.fakeInstalled(app)
        val vm =
            SettingsViewModel(app).also { model ->
                model.repository =
                    object : SettingsRepository(app) {
                        override fun statusScriptOutput(): String =
                            "nodedefault 24.24.0\nnodeactive v22.24.0\n" +
                                "pythondefault 3.14.11\npythonactive Python 3.13.18\n"
                    }
            }

        val job = vm.refreshStatus()
        await(timeoutMs = 3_000) { job.isCompleted }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals("22.24.0", vm.ui.nodeCurrentVersion)
        assertEquals("22.24.0", vm.ui.nodeDefaultVersion)
        assertEquals("Python 3.13.18", vm.ui.pythonCurrentVersion)
        assertEquals("3.13.18", vm.ui.pythonDefaultVersion)
    }

    /** 状态脚本键名契约：生产者输出的每个键都能被消费者解析（两侧共用 StatusKeys，不再各自硬编码）。 */
    @Test
    fun `状态脚本全部键在生产者与消费者间一致`() {
        val script = SettingsRepository(app).statusScriptText()
        val keys =
            listOf(
                StatusKeys.MIRROR,
                StatusKeys.KERNEL,
                StatusKeys.DISTRO,
                StatusKeys.NPMREG,
                StatusKeys.NODE_DEFAULT,
                StatusKeys.NODE_ACTIVE,
                StatusKeys.PYTHON_DEFAULT,
                StatusKeys.PYTHON_ACTIVE,
                StatusKeys.PYPI,
                StatusKeys.GOPROXY,
                StatusKeys.SSHKEYS,
                StatusKeys.PW_PREFIX,
                StatusKeys.SKILL_PREFIX,
                StatusKeys.FONT_PREFIX,
            )
        for (key in keys) {
            assertTrue("状态脚本应输出键 $key", script.contains(key))
        }

        TestRootfs.fakeInstalled(app)
        val output =
            "kernel Linux 6.8.0\n" +
                "distro Ubuntu 24.04.5 LTS\n" +
                "npmreg https://registry.npmjs.org/\n" +
                "nodedefault 24.24.0\nnodeactive v22.24.0\n" +
                "pythondefault 3.14.11\npythonactive Python 3.13.18\n" +
                "pypi https://pypi.tuna.tsinghua.edu.cn/simple\n" +
                "goproxy https://goproxy.cn\n" +
                "mirror=https://mirrors.aliyun.com/ubuntu\n" +
                "sshkeys=3\npw_chromium=1\nfont_noto_cjk=1\nskill_dsh=1\n"
        val vm =
            SettingsViewModel(app).also { model ->
                model.repository =
                    object : SettingsRepository(app) {
                        override fun statusScriptOutput(): String = output
                    }
            }
        val job = vm.refreshStatus()
        await(timeoutMs = 3_000) { job.isCompleted }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Linux 6.8.0", vm.ui.kernel)
        assertEquals("Ubuntu 24.04.5 LTS", vm.ui.distro)
        assertEquals("https://registry.npmjs.org/", vm.currentNpm)
        assertEquals("22.24.0", vm.ui.nodeCurrentVersion)
        assertEquals("22.24.0", vm.ui.nodeDefaultVersion)
        assertEquals("Python 3.13.18", vm.ui.pythonCurrentVersion)
        assertEquals("3.13.18", vm.ui.pythonDefaultVersion)
        assertEquals("https://pypi.tuna.tsinghua.edu.cn/simple", vm.currentPypi)
        assertEquals("https://goproxy.cn", vm.currentGo)
        assertEquals("https://mirrors.aliyun.com/ubuntu", vm.currentMirror)
        assertEquals("ssh 公钥数应解析", 3, vm.ui.sshKeyCount)
        assertEquals("Playwright 浏览器应解析", mapOf("chromium" to true), vm.ui.playwrightBrowsers)
        assertEquals("字体应解析", mapOf("noto_cjk" to true), vm.ui.fonts)
        assertTrue("技能包应解析", vm.ui.skillInstalled["dsh"] == true)
    }

    @Test
    fun `applyStatus 无 SSH 回调时安全`() {
        viewModel.applyStatus(mapOf("git" to true), "m", "n", "p", "g", 0)

        assertEquals(setOf("git"), viewModel.ui.installed.keys)
        assertEquals("m", viewModel.currentMirror)
    }

    @Test
    fun `Dismiss 先关闭弹窗再通知处理器`() {
        var seen: DialogEvent? = null
        viewModel.showDialog(DialogState.Confirm("标题", "消息", "确定"), handler = { seen = it })

        viewModel.onDialogEvent(DialogEvent.Dismiss)

        assertNull("Dismiss 应先关闭弹窗", viewModel.ui.dialog)
        assertEquals("处理器应能感知取消", DialogEvent.Dismiss, seen)
    }

    @Test
    fun `toggleGitSection 切换 Git 卡展开状态`() {
        assertFalse(viewModel.ui.gitSectionExpanded)
        viewModel.toggleGitSection()
        assertTrue("应展开 Git 卡", viewModel.ui.gitSectionExpanded)
        viewModel.toggleGitSection()
        assertFalse("再次切换应折叠", viewModel.ui.gitSectionExpanded)
    }

    @Test
    fun `expandGitSection 只展开不折叠`() {
        viewModel.expandGitSection()
        assertTrue(viewModel.ui.gitSectionExpanded)
        viewModel.expandGitSection()
        assertTrue("重复展开应保持展开", viewModel.ui.gitSectionExpanded)
    }

    @Test
    fun `onGitConfigAction 未知 key 不弹窗`() {
        viewModel.onGitConfigAction("unknown")
        assertNull("未知 key 不应打开弹窗", viewModel.ui.dialog)
    }

    @Test
    fun `showGitAuthorForm 预填用户名与邮箱且只有两个字段`() {
        viewModel.showGitAuthorForm("name=Alice\nemail=a@b.c\nbranch=main")
        val dialog = viewModel.ui.dialog as DialogState.Form
        assertEquals(listOf("Alice", "a@b.c"), dialog.fields.map { it.initial })
        assertEquals(2, dialog.fields.size)
    }

    @Test
    fun `showGitBranchInput 预填现有分支且未配置时默认 main`() {
        viewModel.showGitBranchInput("branch=develop")
        assertEquals("develop", (viewModel.ui.dialog as DialogState.Input).initial)
        viewModel.showGitBranchInput("")
        val dialog = viewModel.ui.dialog as DialogState.Input
        assertEquals("main", dialog.initial)
        assertEquals(app.getString(R.string.settings_git_config_branch_label), dialog.label)
    }

    @Test
    fun `凭据列表展示主机用户名且不回显令牌`() {
        viewModel.showGitCredentialsList(
            "https://alice:secret-token@gitee.com\nhttps://bob:pw@github.com\n",
        )
        val dialog = viewModel.ui.dialog as DialogState.CredentialsList
        assertEquals(app.getString(R.string.settings_git_credentials_title), dialog.title)
        assertEquals(app.getString(R.string.settings_git_credentials_notice), dialog.message)
        assertEquals(
            listOf("https|gitee.com|alice", "https|github.com|bob"),
            dialog.items.map { it.key },
        )
        assertEquals("https://gitee.com · alice", dialog.items[0].display)
        assertFalse("列表不得出现令牌", dialog.items.any { it.display.contains("secret-token") })
    }

    @Test
    fun `点击编辑按钮重读凭据后打开编辑表单`() {
        viewModel.credentialReader = { "https://alice:secret-token@gitee.com\n" }
        viewModel.showGitCredentialsList("https://alice:secret-token@gitee.com\n")
        viewModel.onDialogEvent(DialogEvent.CredentialEditClicked("https|gitee.com|alice"))

        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(app.getString(R.string.settings_git_credential_edit_title), form.title)
        assertEquals("gitee.com", form.fields[0].initial)
    }

    @Test
    fun `编辑已不存在的凭据时刷新列表移除死行且保留有效行`() {
        // 列表打开后 alice 被外部删除、bob 仍在：刷新应只移除死行
        viewModel.credentialReader = { "https://bob:pw@github.com\n" }
        viewModel.showGitCredentialsList("https://alice:secret-token@gitee.com\nhttps://bob:pw@github.com\n")
        viewModel.onDialogEvent(DialogEvent.CredentialEditClicked("https|gitee.com|alice"))

        val list = viewModel.ui.dialog as DialogState.CredentialsList
        assertEquals("应只保留未删除的凭据", listOf("https|github.com|bob"), list.items.map { it.key })
    }

    @Test
    fun `credentialFor 按 key 取出对应凭据`() {
        val output = "https://alice:secret-token@gitee.com\nhttps://bob:pw@github.com\n"
        val found = credentialFor(output, "https|github.com|bob")
        assertEquals("github.com", found?.host)
        assertEquals("bob", found?.username)
        assertNull("不存在的 key 应返回 null", credentialFor(output, "https|missing|none"))
    }

    @Test
    fun `编辑表单预填主机用户名且令牌留空掩码`() {
        val existing = credentialFor("https://alice:secret-token@gitee.com\n", "https|gitee.com|alice")
        viewModel.showGitCredentialForm(existing)
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(app.getString(R.string.settings_git_credential_edit_title), form.title)
        assertEquals("gitee.com", form.fields[0].initial)
        assertEquals("alice", form.fields[1].initial)
        assertEquals("令牌不回显，留空沿用原令牌", "", form.fields[2].initial)
        assertTrue("令牌字段应掩码", form.fields[2].password)
    }

    @Test
    fun `固定主机凭据入口预填主机且不可编辑`() {
        viewModel.credentialReader = { "https://alice:secret-token@gitee.com\n" }
        viewModel.showHostCredentialForm("gitee.com")

        await { viewModel.ui.dialog is DialogState.Form }
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals("已有同主机凭据时进入编辑", app.getString(R.string.settings_git_credential_edit_title), form.title)
        assertEquals("gitee.com", form.fields[0].initial)
        assertTrue("固定主机字段应只读", form.fields[0].readOnly)
        assertFalse("用户名仍可编辑", form.fields[1].readOnly)
    }

    @Test
    fun `固定主机无凭据时进入新增且主机只读`() {
        viewModel.credentialReader = { "" }
        viewModel.showHostCredentialForm("github.com")

        await { viewModel.ui.dialog is DialogState.Form }
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(app.getString(R.string.settings_git_credential_add_title), form.title)
        assertEquals("github.com", form.fields[0].initial)
        assertTrue("固定主机字段应只读", form.fields[0].readOnly)
    }

    @Test
    fun `固定主机凭据入口取消即关闭`() {
        viewModel.credentialReader = { "" }
        viewModel.showHostCredentialForm("gitee.com")
        await { viewModel.ui.dialog is DialogState.Form }

        viewModel.onDialogEvent(DialogEvent.Dismiss)
        assertNull("固定主机入口取消后不应弹出凭据列表", viewModel.ui.dialog)
    }

    @Test
    fun `固定主机校验失败重弹仍保持主机只读`() {
        viewModel.credentialReader = { "" }
        viewModel.showHostCredentialForm("gitee.com")
        await { viewModel.ui.dialog is DialogState.Form }

        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("gitee.com", "", "")))
        val errorForm = viewModel.ui.dialog as DialogState.Form
        assertNotNull("用户名为空应带错误重弹", errorForm.error)
        assertTrue("重弹后主机仍只读", errorForm.fields[0].readOnly)
    }

    @Test
    fun `新增凭据表单校验失败带错误回显并保留输入`() {
        viewModel.showGitCredentialForm(null)
        assertEquals(3, (viewModel.ui.dialog as DialogState.Form).fields.size)
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("", "alice", "tok")))
        val errorForm = viewModel.ui.dialog as DialogState.Form
        assertEquals(app.getString(R.string.settings_git_credential_host_required), errorForm.error)
        assertEquals("alice", errorForm.fields[1].initial)
    }

    @Test
    fun `buildGitCredential 空白令牌沿用旧令牌并保留协议`() {
        val existing = GitCredential("http", "gitee.com", "alice", "old-token")
        assertEquals(existing, buildGitCredential(existing, "gitee.com", "alice", ""))
        assertEquals("纯空白令牌也沿用旧令牌", existing, buildGitCredential(existing, "gitee.com", "alice", "   "))
        assertEquals(
            "修改主机时沿用旧令牌",
            GitCredential("http", "github.com", "alice", "old-token"),
            buildGitCredential(existing, "github.com", "alice", ""),
        )
        assertEquals(
            "新令牌应覆盖旧值",
            GitCredential("http", "gitee.com", "alice", "new-token"),
            buildGitCredential(existing, "gitee.com", "alice", "new-token"),
        )
        assertEquals(
            "新增凭据默认 https",
            GitCredential("https", "github.com", "bob", "tok"),
            buildGitCredential(null, "github.com", "bob", "tok"),
        )
    }

    @Test
    fun `点击删除按钮重读凭据后弹出确认框`() {
        viewModel.credentialReader = { "https://alice:secret-token@gitee.com\n" }
        viewModel.showGitCredentialsList("https://alice:secret-token@gitee.com\n")
        viewModel.onDialogEvent(DialogEvent.CredentialDeleteClicked("https|gitee.com|alice"))

        val confirm = viewModel.ui.dialog as DialogState.Confirm
        assertTrue("删除确认应为危险色", confirm.danger)
        assertTrue("确认文案应含主机", confirm.message.contains("https://gitee.com"))
    }

    @Test
    fun `删除确认展示主机用户名且为危险色`() {
        val existing = credentialFor("https://alice:secret-token@gitee.com\n", "https|gitee.com|alice")!!
        viewModel.confirmDeleteGitCredential(existing)
        val confirm = viewModel.ui.dialog as DialogState.Confirm
        assertTrue("删除确认应为危险色", confirm.danger)
        assertTrue("确认文案应含主机", confirm.message.contains("https://gitee.com"))
        assertTrue("确认文案应含用户名", confirm.message.contains("alice"))
        assertEquals("删除确认应有取消按钮", app.getString(R.string.dialog_cancel), confirm.dismissLabel)
    }

    @Test
    fun `showDbUserDialog 组装数据库账号表单`() {
        viewModel.showDbUserDialog("mysql")
        val dialog = viewModel.ui.dialog as DialogState.Form
        assertEquals(app.getString(R.string.settings_db_config_title, "MySQL"), dialog.title)
        assertEquals("用户名 + 密码两个字段", 2, dialog.fields.size)
    }

    @Test
    fun `showDbUserDialog 空输入时提示并关闭弹窗`() {
        viewModel.showDbUserDialog("mysql")
        // 提交空用户名/密码：应提示校验失败且关闭弹窗
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("", "")))
        assertNull("空输入应关闭弹窗", viewModel.ui.dialog)
    }

    @Test
    fun `showPlatformPicker 非更新源分支经 onOpenUrl 打开所选平台`() {
        var opened: String? = null
        viewModel.showPlatformPicker(
            R.string.settings_pick_feedback_platform,
            R.string.settings_open,
            "https://gitee.com/x",
            "https://github.com/x",
            onOpenUrl = { opened = it },
        )
        val dialog = viewModel.ui.dialog as DialogState.Choose
        assertEquals("应有两个平台候选", 2, dialog.options.size)
        // 选择 GitHub（下标 1）
        viewModel.onDialogEvent(DialogEvent.Picked(1))
        assertEquals("选择 GitHub 应触发 onOpenUrl", "https://github.com/x", opened)
    }

    @Test
    fun `showPlatformPicker 更新源分支不打开链接`() {
        var opened: String? = null
        viewModel.showPlatformPicker(
            R.string.settings_pick_update_source,
            R.string.settings_check_update,
            "meta-gitee",
            "meta-github",
            onOpenUrl = { opened = it },
        )
        // 更新源分支 → 走 checkUpdate（异步），不应触发 onOpenUrl
        viewModel.onDialogEvent(DialogEvent.Picked(1))
        assertEquals("更新源分支不应打开链接", null, opened)
        // checkUpdate 对 meta key 确定性失败（URL 无协议）并异步投递全局 Snackbar，
        // 排空后清场，避免泄漏到相邻用例对 SnackbarManager.lastMessage 的断言。
        await { SnackbarManager.lastMessage != null }
        SnackbarManager.clearQueue()
    }

    /** 替换连接器注册检测输出，避免单测真跑 guest 脚本。 */
    private fun stubDetect(output: String) {
        viewModel.repository =
            object : SettingsRepository(app) {
                override fun mcpDetectOutput(script: String): String = output
            }
    }

    @Test
    fun `检测连接器注册情况时展示等待反馈`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            SnackbarManager.clearQueue()
            var loadingDuringDetect: String? = null
            viewModel.repository =
                object : SettingsRepository(app) {
                    override fun mcpDetectOutput(script: String): String {
                        // 检测执行期间应处于等待浮层状态，避免点击后静默无反馈
                        loadingDuringDetect = SnackbarManager.loadingState.value?.message
                        return "claude=1\n"
                    }
                }
            viewModel.showMcpAgentPicker(Toolbox.find("gen-image")!!) { }
            assertEquals(
                "检测期间应展示等待浮层",
                app.getString(R.string.settings_mcp_detecting),
                loadingDuringDetect,
            )
            assertNull("检测结束应收起等待浮层", SnackbarManager.loadingState.value)
        }

    @Test
    fun `连接器勾选列表只列已安装编程智能体`() =
        runBlocking {
            viewModel.applyStatus(
                mapOf("opencode" to true, "claude" to true, "pi" to true, "mimo" to true, "codewhale" to true, "grok" to true, "dsh" to true, "open-code-review" to true),
                "",
                "",
                "",
                "",
                0,
            )
            stubDetect("")
            viewModel.showMcpAgentPicker(Toolbox.find("gen-image")!!) { }
            val dialog = viewModel.ui.dialog as DialogState.MultiSelect
            assertEquals(
                "仅 MCP 宿主（含智能体基底中的 Pi）出现在勾选列表，dsh 与业务智能体不出现",
                listOf("opencode", "claude", "pi", "grok", "mimo", "codewhale"),
                dialog.options.map { it.id },
            )
        }

    @Test
    fun `连接器默认勾选按实际注册状态`() =
        runBlocking {
            // 用 gen-image（无其他用例写它的勾选），避免 DataStore 进程级单例的跨用例状态干扰
            viewModel.applyStatus(mapOf("opencode" to true, "claude" to true), "", "", "", "", 0)
            stubDetect("claude=1\nopencode=0\n")
            viewModel.showMcpAgentPicker(Toolbox.find("gen-image")!!) { }
            val dialog = viewModel.ui.dialog as DialogState.MultiSelect
            assertEquals(
                "已注册的 claude 默认勾选，未注册的 opencode 默认不勾",
                setOf(1),
                dialog.initialSelected,
            )
        }

    @Test
    fun `连接器保存过勾选时尊重用户选择`() =
        runBlocking {
            viewModel.applyStatus(mapOf("opencode" to true, "claude" to true), "", "", "", "", 0)
            viewModel.saveMcpAgents("sculta-3d", listOf("opencode"))
            SnackbarManager.clearQueue()
            var detectCalls = 0
            viewModel.repository =
                object : SettingsRepository(app) {
                    override fun mcpDetectOutput(script: String): String {
                        detectCalls++
                        return "claude=1\nopencode=1\n"
                    }
                }
            viewModel.showMcpAgentPicker(Toolbox.find("sculta-3d")!!) { }
            val dialog = viewModel.ui.dialog as DialogState.MultiSelect
            assertEquals("用户保存过勾选则不按注册状态推断", setOf(0), dialog.initialSelected)
            assertEquals("已保存勾选时不应再执行注册检测", 0, detectCalls)
            assertNull("已保存勾选时不应展示等待浮层", SnackbarManager.loadingState.value)
        }

    @Test
    fun `configureMcp 保存过空集合时默认全不选`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            stubDetect("claude=1\n")
            viewModel.saveMcpAgents("sculta-3d", emptyList())
            viewModel.showMcpAgentPicker(Toolbox.find("sculta-3d")!!) { }
            val dialog = viewModel.ui.dialog as DialogState.MultiSelect
            assertTrue("保存过空集合时应全不选", dialog.initialSelected.isEmpty())
        }

    @Test
    fun `configureMcp 无已安装智能体时提示且不弹窗`() =
        runBlocking {
            viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
            viewModel.showMcpAgentPicker(Toolbox.find("sculta-3d")!!) { }
            assertNull("无已安装智能体时不应弹窗", viewModel.ui.dialog)
        }

    @Test
    fun `showAiSearchRegionPicker 未保存时默认勾中国大陆`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            viewModel.showAiSearchRegionPicker(Toolbox.find("ai-search-mcp")!!) { }
            val dialog = viewModel.ui.dialog as DialogState.MultiSelect
            assertEquals("区域应为二选一", 2, dialog.options.size)
            assertEquals("从未保存时应默认勾中国大陆", setOf(0), dialog.initialSelected)
        }

    @Test
    fun `showAiSearchRegionPicker 保存过intl时默认勾国际`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            viewModel.prefs.putString(viewModel.prefs.mcpAiSearchRegion(), "intl")
            viewModel.showAiSearchRegionPicker(Toolbox.find("ai-search-mcp")!!) { }
            val dialog = viewModel.ui.dialog as DialogState.MultiSelect
            assertEquals("保存过 intl 应默认勾国际", setOf(1), dialog.initialSelected)
        }

    @Test
    fun `showAiSearchRegionPicker 确认国际后持久化intl`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            viewModel.showAiSearchRegionPicker(Toolbox.find("ai-search-mcp")!!) { }
            viewModel.onDialogEvent(DialogEvent.MultiSelectConfirmed(listOf("intl")))
            // putString 在 viewModelScope 异步落盘：轮询主 Looper 直到出现持久化值
            val regionKey = viewModel.prefs.mcpAiSearchRegion()
            await {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                runBlocking { viewModel.prefs.string(regionKey) } != null
            }
            val saved = viewModel.prefs.string(regionKey)
            assertEquals(
                "确认后应持久化区域",
                "intl",
                saved,
            )
        }

    @Test
    fun `showAiSearchRegionPicker 都勾时兜底中国大陆`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            var picked: String? = null
            viewModel.showAiSearchRegionPicker(Toolbox.find("ai-search-mcp")!!) { picked = it }
            viewModel.onDialogEvent(DialogEvent.MultiSelectConfirmed(listOf("cn", "intl")))
            assertEquals("二选一异常勾选应兜底中国大陆", "cn", picked)
        }

    @Test
    fun `showPlaywrightBrowserPicker 顶部展示Playwright主包安装状态`() =
        runBlocking {
            viewModel.applyStatus(mapOf("playwright-mcp" to true), "", "", "", "", 0)
            var installs = 0
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
                onInstall = { installs++ },
            ) { _, _ -> }
            val status = (viewModel.ui.dialog as DialogState.BrowserConfig).status
            assertNotNull("浏览器弹窗应展示 Playwright 主包状态行", status)
            assertTrue("主包已安装应打勾", status!!.installed)
            viewModel.onDialogEvent(DialogEvent.FormStatusPressed)
            assertEquals("主包已安装时点状态行不应触发安装", 0, installs)
            assertNotNull("已安装时点状态行弹窗应保持打开", viewModel.ui.dialog)
        }

    @Test
    fun `showPlaywrightBrowserPicker 主包未安装点击状态行触发安装`() =
        runBlocking {
            viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
            var installs = 0
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
                onInstall = { installs++ },
            ) { _, _ -> }
            val status = (viewModel.ui.dialog as DialogState.BrowserConfig).status
            assertNotNull(status)
            assertFalse("主包未安装不应打勾", status!!.installed)
            viewModel.onDialogEvent(DialogEvent.FormStatusPressed)
            assertEquals("点击下载图标应触发主包安装", 1, installs)
            assertNull("跳终端前弹窗应关闭", viewModel.ui.dialog)
        }

    @Test
    fun `showPlaywrightBrowserPicker 默认选中已安装浏览器与iPhone15设备`() =
        runBlocking {
            viewModel.applyStatus(mapOf("playwright-mcp" to true), "", "", "", "", 0)
            viewModel.ui.playwrightBrowsers = mapOf("firefox" to true)
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
            ) { _, _ -> }
            val dialog = viewModel.ui.dialog as DialogState.BrowserConfig
            assertEquals("默认选中已安装的浏览器", "firefox", dialog.initialSelected)
            assertEquals("设备默认 iPhone 15", "iPhone 15", dialog.initialDevice)
            assertTrue("设备下拉列出全部预设设备", dialog.devices.size == 7)
            assertTrue(
                "未安装浏览器单选禁用",
                dialog.options.filter { it.id != "firefox" }.none { it.installed },
            )
        }

    @Test
    fun `showPlaywrightBrowserPicker 确认传递浏览器与设备并持久化`() =
        runBlocking {
            viewModel.applyStatus(mapOf("playwright-mcp" to true), "", "", "", "", 0)
            viewModel.ui.playwrightBrowsers = mapOf("chromium" to true, "firefox" to true)
            var confirmed: Pair<String, String>? = null
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
            ) { browser, device -> confirmed = browser to device }
            viewModel.onDialogEvent(DialogEvent.BrowserConfigConfirmed("firefox", "iPhone 15 Pro Max"))
            assertEquals("firefox" to "iPhone 15 Pro Max", confirmed)
            assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
            await {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                runBlocking { Prefs(app).playwrightDeviceChoice() } == "iPhone 15 Pro Max"
            }
            assertEquals("firefox", runBlocking { Prefs(app).playwrightBrowserChoice() })
            runBlocking {
                Prefs(app).putPlaywrightBrowserChoice("")
                Prefs(app).putPlaywrightDeviceChoice("")
            }
        }

    @Test
    fun `showPlaywrightBrowserPicker 卸载已安装浏览器先确认再跳终端`() =
        runBlocking {
            viewModel.applyStatus(mapOf("playwright-mcp" to true), "", "", "", "", 0)
            viewModel.ui.playwrightBrowsers = mapOf("chromium" to true)
            var uninstalled: String? = null
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
                onUninstall = { uninstalled = it },
            ) { _, _ -> }
            viewModel.onDialogEvent(DialogEvent.BrowserActionPressed("chromium"))
            val confirm = viewModel.ui.dialog as DialogState.Confirm
            assertTrue("卸载确认使用危险色", confirm.danger)
            assertNull("确认前不跳终端", uninstalled)
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertEquals("确认后跳终端卸载该浏览器", "chromium", uninstalled)
            assertNull("跳终端前弹窗应关闭", viewModel.ui.dialog)
        }

    @Test
    fun `showPlaywrightBrowserPicker 未安装浏览器点击安装进入选源`() =
        runBlocking {
            viewModel.applyStatus(mapOf("playwright-mcp" to true), "", "", "", "", 0)
            viewModel.ui.playwrightBrowsers = mapOf("chromium" to true)
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
            ) { _, _ -> }
            viewModel.onDialogEvent(DialogEvent.BrowserActionPressed("firefox"))
            await { viewModel.ui.dialog is DialogState.Choose }
            val source = viewModel.ui.dialog as DialogState.Choose
            assertEquals(
                "安装未安装浏览器进入下载源选择",
                app.getString(R.string.settings_playwright_source_title, app.getString(R.string.settings_playwright_firefox)),
                source.title,
            )
        }

    @Test
    fun `showPlaywrightBrowserPicker 无已安装浏览器确认保持弹窗并提示`() =
        runBlocking {
            viewModel.applyStatus(mapOf("playwright-mcp" to true), "", "", "", "", 0)
            viewModel.ui.playwrightBrowsers = emptyMap()
            var confirmed: Pair<String, String>? = null
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { _, _ -> },
            ) { browser, device -> confirmed = browser to device }
            viewModel.onDialogEvent(DialogEvent.BrowserConfigConfirmed("chromium", "iPhone 15"))
            assertNull("未安装浏览器不可确认", confirmed)
            assertNotNull("弹窗保持打开", viewModel.ui.dialog)
        }

    @Test
    fun `showPlaywrightSourcePicker 下载源为单选且按所选镜像下载`() =
        runBlocking {
            viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
            var downloaded: Pair<String, String?>? = null
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { browser, mirror -> downloaded = browser to mirror },
            ) { _, _ -> }
            viewModel.onDialogEvent(DialogEvent.BrowserActionPressed("chromium"))
            await { viewModel.ui.dialog is DialogState.Choose }
            val source = viewModel.ui.dialog as DialogState.Choose
            assertEquals("下载源应列出全部镜像项", ToolSource.PLAYWRIGHT_MIRRORS.size, source.options.size)
            assertEquals(app.getString(R.string.settings_playwright_source_message), source.message)
            assertEquals(app.getString(R.string.settings_playwright_source_confirm), source.confirmLabel)
            viewModel.onDialogEvent(DialogEvent.Picked(0))
            assertEquals(
                "选中镜像项应按其主机下载",
                "chromium" to ToolSource.PLAYWRIGHT_MIRRORS[0].url,
                downloaded,
            )
            assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
        }

    @Test
    fun `showPlaywrightSourcePicker 官方源不注入镜像主机`() =
        runBlocking {
            viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
            var downloaded: Pair<String, String?>? = null
            viewModel.showPlaywrightBrowserPicker(
                Toolbox.find("playwright-mcp")!!,
                onDownload = { browser, mirror -> downloaded = browser to mirror },
            ) { _, _ -> }
            viewModel.onDialogEvent(DialogEvent.BrowserActionPressed("firefox"))
            await { viewModel.ui.dialog is DialogState.Choose }
            val officialIndex =
                ToolSource.PLAYWRIGHT_MIRRORS.indexOfFirst { it.url.isBlank() }
            viewModel.onDialogEvent(DialogEvent.Picked(officialIndex))
            assertEquals("官方源为空串，不应注入镜像主机", "firefox" to null, downloaded)
        }

    @Test
    fun `showFfmpegRootsForm 默认路径并规整输入`() =
        runBlocking {
            viewModel.applyStatus(mapOf("claude" to true), "", "", "", "", 0)
            var picked: String? = null
            viewModel.showFfmpegRootsForm(Toolbox.find("ffmpeg-skill")!!, "/root/Movies") { picked = it }
            val form = viewModel.ui.dialog as DialogState.Form
            assertEquals(app.getString(R.string.settings_mcp_ffmpeg_roots_label), form.fields.single().label)
            assertEquals("/root/Movies", form.fields.single().initial)
            assertFalse("默认未安装 ffmpeg", form.status!!.installed)
            viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("~/Videos/")))
            assertEquals("/root/Videos", picked)
        }

    @Test
    fun `showFfmpegRootsForm 已安装显示勾`() =
        runBlocking {
            viewModel.applyStatus(mapOf("ffmpeg" to true), "", "", "", "", 0)
            viewModel.showFfmpegRootsForm(Toolbox.find("ffmpeg-skill")!!, "/root/Movies") { }
            assertTrue("已安装 ffmpeg 时状态行为已安装", (viewModel.ui.dialog as DialogState.Form).status!!.installed)
        }

    @Test
    fun `showFfmpegRootsForm 未安装点击下载触发回调`() =
        runBlocking {
            viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
            var installs = 0
            viewModel.showFfmpegRootsForm(
                Toolbox.find("ffmpeg-skill")!!,
                "/root/Movies",
                onFfmpegInstall = { installs++ },
            ) { }
            assertFalse("未安装 ffmpeg 时状态行为未安装", (viewModel.ui.dialog as DialogState.Form).status!!.installed)
            viewModel.onDialogEvent(DialogEvent.FormStatusPressed)
            assertEquals("点击下载图标应触发安装回调", 1, installs)
        }

    @Test
    fun `showFfmpegRootsForm 空路径原地报错`() =
        runBlocking {
            var picked: String? = null
            viewModel.showFfmpegRootsForm(Toolbox.find("ffmpeg-skill")!!, "/root/Movies") { picked = it }
            viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("   ")))
            assertNull("空路径不应确认", picked)
            val form = viewModel.ui.dialog as DialogState.Form
            assertNotNull("空路径应回显错误", form.error)
            assertEquals("", form.fields.single().initial)
        }

    @Test
    fun `configureGenImage 已安装 node 时直接打开模型配置`() {
        viewModel.applyStatus(mapOf("node" to true), "", "", "", "", 0)
        viewModel.configureGenImage { _, _ -> }
        await { viewModel.ui.dialog is DialogState.Form }
        assertTrue("Node.js 已安装应直接进入模型配置", viewModel.ui.dialog is DialogState.Form)
    }

    @Test
    fun `configureGenImage 当前存在任意 node -v 即可打开模型配置`() {
        viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
        viewModel.ui.nodeCurrentVersion = "20.11.1"
        viewModel.configureGenImage { _, _ -> }
        await { viewModel.ui.dialog is DialogState.Form }
        assertTrue("任意 node -v 可用即应进入模型配置，不要求 Node 22", viewModel.ui.dialog is DialogState.Form)
    }

    @Test
    fun `installGenImageLauncher 任意 node -v 可用时直接写入启动器`() {
        runBlocking { viewModel.prefs.putGenImageConfig(GenImageConfig("http://x", "key", "model")) }
        viewModel.ui.nodeCurrentVersion = "20.11.1"
        var captured: Pair<String, String>? = null
        try {
            viewModel.installGenImageLauncher { name, command -> captured = name to command }
            await { captured != null }
            val tool = Toolbox.find("gen-image")!!
            assertEquals(app.getString(R.string.settings_install_action, tool.title(app)), captured?.first)
            assertTrue(
                "应写入包含已保存配置的启动器脚本，而不是引导安装 Node",
                captured?.second?.contains("gen-image-mcp.cjs") == true,
            )
        } finally {
            runBlocking { viewModel.prefs.clearGenImageConfig() }
        }
    }

    @Test
    fun `installGenImageLauncher 无可用 node 时进入 Node 安装引导`() {
        runBlocking { viewModel.prefs.putGenImageConfig(GenImageConfig("http://x", "key", "model")) }
        var captured: Pair<String, String>? = null
        try {
            viewModel.installGenImageLauncher { name, command -> captured = name to command }
            await { viewModel.ui.dialog is DialogState.Confirm }
            val dialog = viewModel.ui.dialog as DialogState.Confirm
            assertEquals(app.getString(R.string.settings_gen_image_node_required_title), dialog.title)
            assertNull("无可用 Node 时不应直接写入启动器", captured)
        } finally {
            runBlocking { viewModel.prefs.clearGenImageConfig() }
        }
    }

    @Test
    fun `mirrorChoices 标记当前项并带域名`() {
        val state = SettingsUiState().apply { apt = "mirrors.tuna.tsinghua.edu.cn" }
        val choices = mirrorChoices(MirrorKinds.APT, state, app)
        assertTrue("当前镜像应带勾选", choices.first { it.key == "tuna" }.selected)
        assertFalse("非当前镜像不应带勾选", choices.first { it.key == "official" }.selected)
        assertEquals("mirrors.tuna.tsinghua.edu.cn", choices.first { it.key == "tuna" }.detail)
    }

    @Test
    fun `sourceChoices 列出内置源与自定义项`() {
        val choices = sourceChoices(Toolbox.find("node")!!, app)
        assertEquals(
            listOf("npmmirror", "tuna", "ustc", "aliyun", "tencent", "official", "custom"),
            choices.map { it.key },
        )
        assertTrue(
            "自定义项应带说明",
            choices.first { it.key == "custom" }.label.contains(app.getString(R.string.settings_source_custom)),
        )
    }

    @Test
    fun `showNodeConfig 弹出两项配置表单`() {
        viewModel.showNodeConfig()
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(2, form.fields.size)
        assertEquals(app.getString(R.string.settings_node_config_default_version), form.fields[0].label)
        assertEquals(app.getString(R.string.settings_node_config_package_registry), form.fields[1].label)
        assertTrue("默认版本只能从列表选择", form.fields[0].selectOnly)
        assertTrue("包源只能从列表选择", form.fields[1].selectOnly)
        assertEquals(3, form.fields[0].options.size)
        assertEquals(4, form.fields[1].options.size)
    }

    @Test
    fun `Node配置确认后应用默认版本与包源`() =
        runBlocking {
            var defaultVersion = ""
            var switched: MirrorOption? = null
            viewModel.repository =
                object : SettingsRepository(app) {
                    override fun statusScriptOutput(): String = "nodedefault 24.24.0\n"

                    override fun setNodeDefaultVersion(version: String): String {
                        defaultVersion = version
                        return "ok"
                    }

                    override fun switchMirror(option: MirrorOption): String {
                        switched = option
                        return "ok"
                    }
                }
            viewModel.showNodeConfig()
            val form = viewModel.ui.dialog as DialogState.Form
            viewModel.onDialogEvent(
                DialogEvent.FormConfirmed(
                    listOf(
                        form.fields[0].options[1],
                        form.fields[1].options[1],
                    ),
                ),
            )
            await { defaultVersion == "24.24.0" && switched != null }
            assertEquals("24.24.0", defaultVersion)
            assertEquals("aliyun", switched?.id)
            assertEquals("24.24.0", viewModel.ui.nodeDefaultVersion)
        }

    @Test
    fun `showPythonConfig 弹出两项配置表单`() {
        viewModel.showPythonConfig()
        val form = viewModel.ui.dialog as DialogState.Form
        assertEquals(2, form.fields.size)
        assertEquals(app.getString(R.string.settings_python_config_default_version), form.fields[0].label)
        assertEquals(app.getString(R.string.settings_python_config_package_source), form.fields[1].label)
        assertTrue("默认版本只能从列表选择", form.fields[0].selectOnly)
        assertTrue("包源只能从列表选择", form.fields[1].selectOnly)
        assertEquals(4, form.fields[0].options.size)
        assertEquals(4, form.fields[1].options.size)
    }

    @Test
    fun `Python配置确认后应用默认版本与pipuv源`() =
        runBlocking {
            var defaultVersion = ""
            var switched: MirrorOption? = null
            viewModel.repository =
                object : SettingsRepository(app) {
                    override fun statusScriptOutput(): String = "pythonactive Python 3.13.18\n"

                    override fun setPythonDefaultVersion(version: String): String {
                        defaultVersion = version
                        return "ok"
                    }

                    override fun switchMirror(option: MirrorOption): String {
                        switched = option
                        return "ok"
                    }
                }
            viewModel.showPythonConfig()
            val form = viewModel.ui.dialog as DialogState.Form
            viewModel.onDialogEvent(
                DialogEvent.FormConfirmed(
                    listOf(
                        form.fields[0].options[1],
                        form.fields[1].options[1],
                    ),
                ),
            )
            await { defaultVersion == "3.13.18" && switched != null }
            assertEquals("3.13.18", defaultVersion)
            assertEquals("tuna", switched?.id)
            assertEquals("3.13.18", viewModel.ui.pythonDefaultVersion)
        }

    @Test
    fun `configureGenImage 未安装 node 时引导终端下载`() {
        viewModel.applyStatus(emptyMap(), "", "", "", "", 0)
        var captured: Pair<String, String>? = null
        viewModel.configureGenImage { name, command -> captured = name to command }
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(
            app.getString(R.string.settings_gen_image_node_required_title),
            dialog.title,
        )
        assertEquals(app.getString(R.string.settings_gen_image_node_install), dialog.confirmLabel)

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        val node = Toolbox.find("node")!!
        assertEquals(
            app.getString(R.string.settings_install_action, node.title(app)),
            captured?.first,
        )
        assertEquals("确认后应交给终端执行 Node.js 安装命令", node.installCommand(), captured?.second)
    }

    @Test
    fun `showGenImageConfigForm 组装配置表单与拉取模型按钮`() {
        viewModel.showGenImageConfigForm("http://x", "key", "", null, emptyList())
        val dialog = viewModel.ui.dialog as DialogState.Form
        assertEquals("基础地址/API Key/模型三个字段", 3, dialog.fields.size)
        val fetch = dialog.actions.single()
        assertEquals("拉取按钮挂在 API Key 字段（下标 1）", 1, fetch.fieldIndex)
    }

    @Test
    fun `保存不完整配置时带错误重弹表单`() {
        viewModel.showGenImageConfigForm("", "", "", null, emptyList())
        viewModel.onDialogEvent(DialogEvent.FormConfirmed(listOf("", "", "")))
        val again = viewModel.ui.dialog as DialogState.Form
        assertEquals(
            "缺项应带错误重弹",
            app.getString(R.string.settings_gen_image_incomplete),
            again.error,
        )
    }

    @Test
    fun `拉取模型缺少凭据时带错误重弹表单`() {
        viewModel.showGenImageConfigForm("", "key", "", null, emptyList())
        viewModel.onDialogEvent(DialogEvent.FormActionPressed(1, listOf("", "key", "")))
        val again = viewModel.ui.dialog as DialogState.Form
        assertEquals(
            "缺凭据应带错误重弹",
            app.getString(R.string.settings_gen_image_missing_credentials),
            again.error,
        )
    }

    @Test
    fun `confirmSkillUninstall 确认后经回调交给终端执行`() {
        var captured: Pair<String, String>? = null
        viewModel.confirmSkillUninstall("Demo", "rm -rf x") { name, command -> captured = name to command }
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertEquals(
            "标题应为「卸载 + 技能名」",
            app.getString(R.string.settings_uninstall) + " Demo",
            captured?.first,
        )
        assertEquals("命令应原样透传", "rm -rf x", captured?.second)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `confirmRemove 有用户数据且不保留时提示并拼接清理命令`() {
        val tool = Toolbox.find("claude")!!
        var captured: Pair<String, String>? = null
        viewModel.confirmRemove(tool, keepData = false) { name, command -> captured = name to command }
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.settings_uninstall_data_message), dialog.message)
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertTrue("不保留数据应拼接清理命令", captured!!.second.contains(tool.dataPurgeCommand()!!))
    }

    @Test
    fun `confirmRemove 有用户数据但保留时不拼接清理命令`() {
        val tool = Toolbox.find("claude")!!
        var captured: Pair<String, String>? = null
        viewModel.confirmRemove(tool, keepData = true) { name, command -> captured = name to command }
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertEquals(tool.removeCommand(), captured!!.second)
    }

    @Test
    fun `confirmRemove 无用户数据时直接确认卸载`() {
        var captured: Pair<String, String>? = null
        viewModel.confirmRemove(Toolbox.find("node")!!, keepData = true) { name, command -> captured = name to command }
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertEquals(
            "直接卸载应使用「卸载 + 工具标题」",
            app.getString(R.string.settings_uninstall_title, Toolbox.find("node")!!.title(app)),
            captured?.first,
        )
        assertEquals("命令应为 removeCommand", Toolbox.find("node")!!.removeCommand(), captured?.second)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `恢复列表首项为系统文件选择器并回传系统入口`() {
        var picked: ExportedBackup? = null
        var system = false
        val backup =
            ExportedBackup(
                name = "ubuntu-delta-20260101-120000.tar.gz",
                uri = Uri.parse("content://downloads/1"),
                checksumUri = null,
                hash = StorageBridge.HASH_MISSING,
                timestamp = 0L,
                size = 1L,
            )
        viewModel.showRestoreList(listOf(backup), { picked = it }, { system = true })

        val dialog = viewModel.ui.dialog as DialogState.RestoreBackups
        assertEquals(app.getString(R.string.settings_restore_pick_system), dialog.pickerLabel)
        viewModel.onDialogEvent(DialogEvent.RestoreBackupPicked(0))

        assertTrue(system)
        assertNull(picked)
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `showBackupConfirm 弹窗立即出现并异步补全外置存储空间`() {
        var captured: Pair<String, String>? = null
        viewModel.showBackupConfirm { name, command -> captured = name to command }

        // 点击后不等存储读取：弹窗同步可见，正文为固定说明
        val base = app.getString(R.string.settings_backup_confirm_message)
        val immediate = viewModel.ui.dialog as DialogState.Confirm
        assertEquals(app.getString(R.string.settings_backup_title), immediate.title)
        assertTrue("正文应以固定说明开头，空间信息异步补全", immediate.message.startsWith(base))

        // 空间信息随后补到正文末尾，仍是同一个确认弹窗
        val expectedStorage =
            backupStorageMessage(app, StorageBridge.externalSpace(app, app.getExternalFilesDir(null)))
        await {
            (viewModel.ui.dialog as? DialogState.Confirm)?.message?.endsWith("\n\n" + expectedStorage) == true
        }

        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertEquals(app.getString(R.string.settings_backup_action), captured?.first)
        assertEquals("ubox-backup", captured?.second)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }

    @Test
    fun `备份存储空间文案可用时拼接可用与总空间`() {
        val message = backupStorageMessage(app, StorageSpace(true, 1024L, 4096L))
        assertTrue("应含可用空间", message.contains(Formatter.formatFileSize(app, 1024L)))
        assertTrue("应含总空间", message.contains(Formatter.formatFileSize(app, 4096L)))
    }

    @Test
    fun `备份存储空间文案不可用时提示不可用`() {
        assertEquals(
            app.getString(R.string.settings_backup_storage_unavailable),
            backupStorageMessage(app, StorageSpace(false, 0L, 0L)),
        )
    }

    @Test
    fun `confirmRestore 确认后进入复制忙态`() {
        var restoredName: String? = null
        viewModel.confirmRestore(Uri.parse("content://cn.qqtheme.pocketenv/nonexistent"), "a.tar.gz") {
            restoredName = it.name
        }
        val dialog = viewModel.ui.dialog as DialogState.Confirm
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        val output = viewModel.ui.dialog as DialogState.Output
        assertTrue("确认后应进入复制忙态", output.busy)
        assertEquals(app.getString(R.string.settings_restore_preparing), output.title)
        assertNull("复制完成前不应触发恢复回调", restoredName)
    }

    @Test
    fun `confirmReset 两次确认后才执行重置`() =
        runBlocking {
            viewModel.repository =
                object : SettingsRepository(app) {
                    override suspend fun hasIncrementalBackup(): Boolean = true

                    override suspend fun rootfsArchiveExists(): Boolean = true
                }
            var reset = false
            viewModel.confirmReset { reset = true }
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_row_reset) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertFalse("第一次确认不应执行重置", reset)
            await { (viewModel.ui.dialog as? DialogState.Confirm)?.title == app.getString(R.string.settings_reset_risk_title) }
            viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
            assertTrue("第二次确认后才执行重置", reset)
            assertNull("重置后弹窗应关闭", viewModel.ui.dialog)
        }

    @Test
    fun `maybeShowBatteryWarning 无需提示时不弹窗`() {
        assertFalse(viewModel.maybeShowBatteryWarning(false) { })
        assertNull(viewModel.ui.dialog)
    }

    @Test
    fun `maybeShowBatteryWarning 需要提示时弹窗并返回 true`() {
        var requested = false
        assertTrue(viewModel.maybeShowBatteryWarning(true) { requested = true })
        viewModel.onDialogEvent(DialogEvent.ConfirmPressed)
        assertTrue("确认后应请求电池优化设置", requested)
        assertNull("确认后弹窗应关闭", viewModel.ui.dialog)
    }
}
