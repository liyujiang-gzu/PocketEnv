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
package cn.qqtheme.pocketenv.onboarding.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.shared.model.Mirrors
import cn.qqtheme.pocketenv.shared.state.EnvTaskState
import cn.qqtheme.pocketenv.shared.state.EnvTaskStatus
import cn.qqtheme.pocketenv.shared.state.InstallCallbacks
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.state.InstallUiState
import cn.qqtheme.pocketenv.shared.state.LocalArchiveInfo
import cn.qqtheme.pocketenv.shared.ui.TestTags
import cn.qqtheme.pocketenv.shared.ui.theme.PocketEnvTheme
import cn.qqtheme.pocketenv.shared.ui.title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class InstallScreenTest {
    @get:Rule val compose = createComposeRule()

    private class RecordingCallbacks : InstallCallbacks {
        var started = -1
        var customUrl = ""
        var customSha256 = ""
        var cancelled = false
        var cancelConfirmed = false
        var retried = false
        var aptMirror = ""
        var toolsStarted = false
        var toolsSkipped = false
        var aptChanged = false
        var envStarted = false
        var envSkipped = false
        var nodeToggled = false
        var pythonToggled = false
        var agentPicked = false
        var pickedAgent: String? = null
        var batteryRequested = false
        var ubuntuGranted = false
        var permissionsContinued = false

        override fun onStartInstall(
            sourceIndex: Int,
            customUrl: String,
            customSha256: String,
        ) {
            started = sourceIndex
            this.customUrl = customUrl
            this.customSha256 = customSha256
        }

        override fun onCancelInstall() {
            cancelled = true
        }

        override fun showCancelConfirm() {
            cancelConfirmed = true
        }

        override fun onRetryInstall() {
            retried = true
        }

        override fun onAptSourceSelected(mirrorId: String) {
            aptMirror = mirrorId
        }

        override fun onInstallTools() {
            toolsStarted = true
        }

        override fun onSkipTools() {
            toolsSkipped = true
        }

        override fun onChangeAptSource() {
            aptChanged = true
        }

        override fun onPickAgent(agentId: String?) {
            agentPicked = true
            pickedAgent = agentId
        }

        override fun onToggleNode() {
            nodeToggled = true
        }

        override fun onTogglePython() {
            pythonToggled = true
        }

        override fun onInstallEnvBundle() {
            envStarted = true
        }

        override fun onSkipEnvBundle() {
            envSkipped = true
        }

        override fun onRequestBattery() {
            batteryRequested = true
        }

        override fun onRequestNotification() {
        }

        override fun onGrantUbuntu() {
            ubuntuGranted = true
        }

        override fun onContinuePermissions() {
            permissionsContinued = true
        }

        override fun onDialogEvent(event: cn.qqtheme.pocketenv.shared.state.DialogEvent) {}
    }

    private fun render(
        callbacks: InstallCallbacks,
        state: InstallUiState = InstallUiState(),
    ) {
        compose.setContent {
            PocketEnvTheme(useDynamicColor = false) {
                InstallScreen(state = state, callbacks = callbacks)
            }
        }
    }

    @Test
    fun 本地归档存在时默认选中并透传LOCAL() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                localArchive = LocalArchiveInfo("rootfs.tar.gz", 1024)
            }
        render(callbacks, state)

        compose.onNodeWithTag(TestTags.SOURCE_LOCAL).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()

        assertEquals(RootfsDownloader.LOCAL, callbacks.started)
    }

    @Test
    fun 无本地归档时不显示本地选项() {
        val callbacks = RecordingCallbacks()
        render(callbacks, InstallUiState())

        compose.onNodeWithTag(TestTags.SOURCE_LOCAL).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()

        assertEquals(0, callbacks.started)
    }

    @Test
    fun 内置源之后多一个自定义选项() {
        render(RecordingCallbacks())
        RootfsDownloader.SOURCES.indices.forEach {
            compose.onNodeWithTag(TestTags.source(it)).assertIsDisplayed()
        }
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).assertIsDisplayed()
    }

    @Test
    fun 自定义输入框仅在选中自定义时显示() {
        render(RecordingCallbacks())
        val customIndex = RootfsDownloader.SOURCES.size
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL).assertDoesNotExist()

        compose.onNodeWithTag(TestTags.source(customIndex)).performClick()
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL).assertIsDisplayed()

        compose.onNodeWithTag(TestTags.source(0)).performClick()
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_URL).assertDoesNotExist()
    }

    @Test
    fun 默认下载第一个内置源() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performClick()
        assertEquals(0, callbacks.started)
        assertEquals("", callbacks.customUrl)
    }

    @Test
    fun 自定义地址为空时不开始并提示() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_ERROR).performScrollTo().assertIsDisplayed()
        assertEquals(-1, callbacks.started)
    }

    @Test
    fun 自定义地址会原样回传() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
        compose
            .onNodeWithTag(TestTags.INSTALL_CUSTOM_URL)
            .performScrollTo()
            .performTextInput("https://example.com/rootfs.tar.gz")
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()
        assertEquals(RootfsDownloader.SOURCES.size, callbacks.started)
        assertEquals("https://example.com/rootfs.tar.gz", callbacks.customUrl)
    }

    @Test
    fun 自定义地址清空按钮非空显示点击清空() {
        render(RecordingCallbacks())
        val clearDesc = RuntimeEnvironment.getApplication().getString(R.string.dialog_clear_input)
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
        // 初始为空：无清空图标
        compose.onNodeWithContentDescription(clearDesc).assertDoesNotExist()
        // 输入后：清空图标出现
        compose
            .onNodeWithTag(TestTags.INSTALL_CUSTOM_URL)
            .performScrollTo()
            .performTextInput("https://example.com/rootfs.tar.gz")
        compose.onNodeWithContentDescription(clearDesc).assertIsDisplayed()
        // 点击清空：值被清空，图标随之隐藏
        compose.onNodeWithContentDescription(clearDesc).performClick()
        compose.onNodeWithContentDescription(clearDesc).assertDoesNotExist()
    }

    @Test
    fun 留空SHA256时提示风险并回传空值() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_SHA_WARNING).performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithTag(TestTags.INSTALL_CUSTOM_URL)
            .performScrollTo()
            .performTextInput("https://example.com/rootfs.tar.gz")
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()
        assertEquals("https://example.com/rootfs.tar.gz", callbacks.customUrl)
        assertEquals("", callbacks.customSha256)
    }

    @Test
    fun 合法SHA256会原样回传且不提示风险() {
        val callbacks = RecordingCallbacks()
        val sha = "a".repeat(64)
        render(callbacks)
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
        compose
            .onNodeWithTag(TestTags.INSTALL_CUSTOM_URL)
            .performScrollTo()
            .performTextInput("https://example.com/rootfs.tar.gz")
        // 有 label 的 OutlinedTextField 在 Robolectric 中需先聚焦再输入
        val shaField = compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_SHA)
        shaField.performScrollTo().performClick()
        shaField.performTextInput(sha)
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_SHA_WARNING).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()
        assertEquals(sha, callbacks.customSha256)
    }

    @Test
    fun 非法SHA256阻止安装并提示() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.source(RootfsDownloader.SOURCES.size)).performClick()
        compose
            .onNodeWithTag(TestTags.INSTALL_CUSTOM_URL)
            .performScrollTo()
            .performTextInput("https://example.com/rootfs.tar.gz")
        // 有 label 的字段在测试环境下 performTextInput 可能不生效，直接断言错误提示出现
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_SHA).performScrollTo().performTextInput("abc")
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_CUSTOM_SHA_ERROR).performScrollTo().assertIsDisplayed()
        assertEquals(-1, callbacks.started)
    }

    @Test
    fun 内置源不传自定义校验值() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.source(0)).performClick()
        compose.onNodeWithTag(TestTags.INSTALL_NEXT).performClick()
        assertEquals(0, callbacks.started)
        assertEquals("", callbacks.customSha256)
    }

    @Test
    fun 取消按钮回调() {
        val callbacks = RecordingCallbacks()
        render(callbacks)
        compose.onNodeWithTag(TestTags.INSTALL_CANCEL).performClick()
        assertTrue(callbacks.cancelConfirmed)
    }

    @Test
    fun 下载阶段展示状态与进度() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.RUNNING
                status = "正在下载"
                progress = 0.5f
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.INSTALL_PROGRESS).assertIsDisplayed()
    }

    @Test
    fun 失败阶段可重试() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                phase = InstallPhase.FAILED
                status = "安装失败：boom"
            }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_RETRY).performClick()
        assertTrue(callbacks.retried)
    }

    @Test
    fun 初始化失败在工具阶段时提供跳过() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                phase = InstallPhase.FAILED
                failedFrom = InstallPhase.TOOLS
                status = "初始化失败：boom"
            }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_TOOLS_SKIP).performClick()
        assertTrue(callbacks.toolsSkipped)
    }

    @Test
    fun APT源阶段默认清华并可继续() {
        val callbacks = RecordingCallbacks()
        val state = InstallUiState().apply { phase = InstallPhase.APT_SOURCE }
        render(callbacks, state)
        Mirrors.APT.indices.forEach {
            compose.onNodeWithTag(TestTags.aptSource(it)).assertIsDisplayed()
        }
        compose.onNodeWithTag(TestTags.INSTALL_APT_NEXT).performScrollTo().performClick()
        assertEquals("tuna", callbacks.aptMirror)
    }

    @Test
    fun APT源阶段可切换源() {
        val callbacks = RecordingCallbacks()
        val state = InstallUiState().apply { phase = InstallPhase.APT_SOURCE }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.aptSource(3)).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_APT_NEXT).performScrollTo().performClick()
        assertEquals("aliyun", callbacks.aptMirror)
    }

    @Test
    fun 工具阶段可开始_跳过_换源() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                phase = InstallPhase.TOOLS
                aptMirror = "ustc"
            }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_TOOLS_CHANGE_APT).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_TOOLS_SKIP).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_TOOLS_START).performScrollTo().performClick()
        assertTrue(callbacks.aptChanged)
        assertTrue(callbacks.toolsSkipped)
        assertTrue(callbacks.toolsStarted)
    }

    @Test
    fun 权限阶段展示通知电池与Ubuntu并支持继续() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                phase = InstallPhase.PERMISSIONS
                batteryGranted = false
                ubuntuGranted = false
            }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_PERM_BATTERY).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_PERM_UBUNTU).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_PERM_CONTINUE).performScrollTo().performClick()
        assertTrue(callbacks.batteryRequested)
        assertTrue(callbacks.ubuntuGranted)
        assertTrue(callbacks.permissionsContinued)
        compose.onNodeWithTag(TestTags.INSTALL_PERM_STORAGE).assertDoesNotExist()
    }

    @Test
    fun 已授权项按钮禁用() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.PERMISSIONS
                batteryGranted = true
                ubuntuGranted = true
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.INSTALL_PERM_BATTERY).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.INSTALL_PERM_UBUNTU).assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.INSTALL_PERM_STORAGE).assertDoesNotExist()
    }

    @Test
    fun 编程环境阶段可安装或跳过() {
        val callbacks = RecordingCallbacks()
        val state = InstallUiState().apply { phase = InstallPhase.ENV_BUNDLE }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_ENV_SKIP).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_ENV_START).performScrollTo().performClick()
        assertTrue(callbacks.envSkipped)
        assertTrue(callbacks.envStarted)
    }

    @Test
    fun 编程环境阶段可勾选运行时与单选智能体() {
        val callbacks = RecordingCallbacks()
        val state = InstallUiState().apply { phase = InstallPhase.ENV_BUNDLE }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_ENV_NODE).performScrollTo().assertIsOn()
        compose.onNodeWithTag(TestTags.INSTALL_ENV_PYTHON).performScrollTo().assertIsOn()
        compose.onNodeWithTag(TestTags.INSTALL_ENV_NODE).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.INSTALL_ENV_PYTHON).performScrollTo().performClick()
        assertTrue(callbacks.nodeToggled)
        assertTrue(callbacks.pythonToggled)

        compose.onNodeWithTag(TestTags.envAgent("claude")).performScrollTo().performClick()
        assertTrue(callbacks.agentPicked)
        assertEquals("claude", callbacks.pickedAgent)

        // 再次点击已选中的智能体取消选择
        compose.onNodeWithTag(TestTags.envAgent("opencode")).performScrollTo().performClick()
        assertTrue(callbacks.agentPicked)
        assertEquals(null, callbacks.pickedAgent)
    }

    @Test
    fun 编程环境不展示代码审查CLI() {
        val state = InstallUiState().apply { phase = InstallPhase.ENV_BUNDLE }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.envAgent("open-code-review")).assertDoesNotExist()
    }

    @Test
    fun 选中npm类智能体时node复选框禁用并提示依赖() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                phase = InstallPhase.ENV_BUNDLE
                pickedAgent = "claude"
            }
        render(callbacks, state)
        compose
            .onNodeWithTag(TestTags.INSTALL_ENV_NODE)
            .performScrollTo()
            .assertIsOn()
            .assertIsNotEnabled()
        compose.onNodeWithTag(TestTags.INSTALL_ENV_NODE_REQUIRED).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.INSTALL_ENV_PYTHON).performScrollTo().assertIsEnabled()
    }

    @Test
    fun 选中curl类智能体时node复选框可用() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.ENV_BUNDLE
                pickedAgent = "opencode"
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.INSTALL_ENV_NODE).performScrollTo().assertIsEnabled()
    }

    @Test
    fun 编程环境失败阶段可跳过() {
        val callbacks = RecordingCallbacks()
        val state =
            InstallUiState().apply {
                phase = InstallPhase.FAILED
                failedFrom = InstallPhase.ENV_BUNDLE
                status = "编程环境安装失败：boom"
            }
        render(callbacks, state)
        compose.onNodeWithTag(TestTags.INSTALL_ENV_SKIP).performClick()
        assertTrue(callbacks.envSkipped)
    }

    @Test
    fun 编程环境安装中逐项展示进度() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.RUNNING
                runningFrom = InstallPhase.ENV_BUNDLE
                status = "正在安装 Python 3…"
                envTasks =
                    listOf(
                        EnvTaskState(
                            "node",
                            cn.qqtheme.pocketenv.shared.model.Toolbox
                                .require("node")
                                .title(RuntimeEnvironment.getApplication()),
                            EnvTaskStatus.DONE,
                        ),
                        EnvTaskState(
                            "python",
                            cn.qqtheme.pocketenv.shared.model.Toolbox
                                .require("python")
                                .title(RuntimeEnvironment.getApplication()),
                            EnvTaskStatus.RUNNING,
                        ),
                        EnvTaskState("agent", "OpenCode", EnvTaskStatus.PENDING),
                    )
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.envTask("node")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.envTask("python")).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.envTask("agent")).assertIsDisplayed()
    }

    @Test
    fun 下载阶段展示文件大小速度与预计剩余时间() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.RUNNING
                status = "正在下载"
                downloadDone = 100L * 1024 * 1024
                downloadTotal = 200L * 1024 * 1024
                speedBytes = 1024L * 1024
                etaSeconds = 100L
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.INSTALL_DOWNLOAD_INFO).assertIsDisplayed()
        // 测试环境默认英文资源；用与语言无关的片段断言
        compose.onNodeWithText("100.0 MB / 200.0 MB", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1.0 MB/s", substring = true).assertIsDisplayed()
    }

    @Test
    fun 工具安装阶段不展示Ubuntu下载进度() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.RUNNING
                runningFrom = InstallPhase.TOOLS
                status = "正在安装常用工具"
                indeterminate = true
                // 模拟 rootfs 下载结束后遗留的字节数
                downloadDone = 100L * 1024 * 1024
                downloadTotal = 200L * 1024 * 1024
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.INSTALL_DOWNLOAD_INFO).assertDoesNotExist()
        // 第五步仍需展示不确定进度条
        compose.onNodeWithTag(TestTags.INSTALL_PROGRESS).assertIsDisplayed()
    }

    @Test
    fun 无确定进度时展示滚动进度条() {
        val state =
            InstallUiState().apply {
                phase = InstallPhase.RUNNING
                status = "正在安装常用工具"
                indeterminate = true
            }
        render(RecordingCallbacks(), state)
        compose.onNodeWithTag(TestTags.INSTALL_PROGRESS).assertIsDisplayed()
    }
}
