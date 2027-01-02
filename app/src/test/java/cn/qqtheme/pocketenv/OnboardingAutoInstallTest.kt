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

import cn.qqtheme.pocketenv.onboarding.ui.OnboardingViewModel
import cn.qqtheme.pocketenv.runtime.container.FakeSpeedProbe
import cn.qqtheme.pocketenv.runtime.container.RootfsDownloader
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.state.InstallPhase
import cn.qqtheme.pocketenv.shared.state.SpeedTestStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 首启自动测速并开始下载：注入假测速探针，验证最快国内源首选、其余按测速序兜底。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingAutoInstallTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() =
        runBlocking {
            TestRootfs.reset(app)
            ConsentSection.setConsentGranted(app, true)
        }

    @Test
    fun `Given 有可用国内源 When 自动测速 Then 选择最快源并按测速序兜底`() {
        val viewModel = OnboardingViewModel(app)
        val sources = RootfsDownloader.SOURCES
        viewModel.speedProbe =
            FakeSpeedProbe(
                speeds =
                    mapOf(
                        sources[2].url to 5_000_000L,
                        sources[0].url to 100_000L,
                        sources[1].url to null,
                    ),
                fallback = 1_000_000L,
            )
        var started: Triple<Int, String, String>? = null
        viewModel.onStartRootfsInstall = { index, url, sha -> started = Triple(index, url, sha) }

        viewModel.onAutoStartInstall()
        await { started != null }

        val startedInstall = requireNotNull(started) { "自动测速完成后应启动下载" }
        assertEquals("应首选最快的国内源", 2, startedInstall.first)
        assertEquals("首选源不应使用自定义地址", "", startedInstall.second)
        assertEquals(
            "源顺序应为国内源按测速降序，官方源兜底",
            listOf(2, 3, 4, 5, 0, 1, sources.lastIndex),
            viewModel.installUi.speedTestState.sourceOrder,
        )
        assertEquals(
            "当前源展示名应为最快国内源",
            sources[2].name(app),
            viewModel.installUi.speedTestState.sourceName,
        )
        assertFalse("测速结束后应关闭测速中状态", viewModel.installUi.speedTestState.speedTesting)
        assertEquals(
            "最快源测速结果应为完成",
            SpeedTestStatus.DONE,
            viewModel.installUi.speedTestState.speedTestResults[2]
                ?.status,
        )
        assertEquals(
            "失败源测速结果应为失败",
            SpeedTestStatus.FAILED,
            viewModel.installUi.speedTestState.speedTestResults[1]
                ?.status,
        )
    }

    @Test
    fun `Given 全部国内源测速失败 When 自动测速 Then 按内置顺序从首源开始`() {
        val viewModel = OnboardingViewModel(app)
        viewModel.speedProbe = FakeSpeedProbe()
        var started: Triple<Int, String, String>? = null
        viewModel.onStartRootfsInstall = { index, url, sha -> started = Triple(index, url, sha) }

        viewModel.onAutoStartInstall()
        await { started != null }

        val startedInstall = requireNotNull(started) { "即使测速失败也应启动下载" }
        assertEquals("应按内置顺序从首源开始", 0, startedInstall.first)
        assertEquals(
            "源顺序应保持内置顺序",
            RootfsDownloader.SOURCES.indices.toList(),
            viewModel.installUi.speedTestState.sourceOrder,
        )
        assertTrue(
            "所有国内源测速结果应为失败",
            viewModel.installUi.speedTestState.speedTestResults.values
                .all { it.status == SpeedTestStatus.FAILED },
        )
    }

    @Test
    fun `Given 自动测速进行中 When 用户手动选源 Then 取消测速并使用所选源`() {
        val viewModel = OnboardingViewModel(app)
        val sources = RootfsDownloader.SOURCES
        viewModel.speedProbe =
            FakeSpeedProbe(
                fallback = 2_000_000L,
                delayMs = { url -> if (url == sources[2].url) 400 else 0 },
            )
        var started: Triple<Int, String, String>? = null
        viewModel.onStartRootfsInstall = { index, url, sha -> started = Triple(index, url, sha) }

        viewModel.onAutoStartInstall()
        await { viewModel.installUi.speedTestState.speedTesting }
        viewModel.onStartInstall(4, "", "")

        val startedInstall = requireNotNull(started) { "手动选源后应启动下载" }
        assertEquals("应使用用户手动选择的源", 4, startedInstall.first)
        assertEquals(
            "当前源展示名应为手动选择的源",
            sources[4].name(app),
            viewModel.installUi.speedTestState.sourceName,
        )
        assertTrue(
            "手动选源后应清空测速源顺序",
            viewModel.installUi.speedTestState.sourceOrder
                .isEmpty(),
        )
        assertFalse("手动选源后应关闭测速中状态", viewModel.installUi.speedTestState.speedTesting)
        assertEquals("应停留在选源阶段", InstallPhase.SOURCE, viewModel.installUi.phase)
    }
}
