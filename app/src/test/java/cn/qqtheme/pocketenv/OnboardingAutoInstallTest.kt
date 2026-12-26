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

/** 首启自动测速并开始下载：注入 fake 测速探针，验证最快国内源首选、其余按测速序兜底。 */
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
    fun `自动测速选择最快的国内源并按测速序兜底`() {
        val viewModel = OnboardingViewModel(app)
        val sources = RootfsDownloader.SOURCES
        viewModel.speedProbe = { url ->
            when (url) {
                sources[2].url -> 5_000_000L
                sources[0].url -> 100_000L
                sources[1].url -> null
                else -> 1_000_000L
            }
        }
        var started: Triple<Int, String, String>? = null
        viewModel.onStartRootfsInstall = { index, url, sha -> started = Triple(index, url, sha) }

        viewModel.onAutoStartInstall()
        await { started != null }

        assertEquals(2, started?.first)
        assertEquals("", started?.second)
        assertEquals(
            listOf(2, 3, 4, 5, 0, 1, sources.lastIndex),
            viewModel.installUi.sourceOrder,
        )
        assertEquals(sources[2].name(app), viewModel.installUi.sourceName)
        assertFalse(viewModel.installUi.speedTesting)
        assertEquals(SpeedTestStatus.DONE, viewModel.installUi.speedTestResults[2]?.status)
        assertEquals(SpeedTestStatus.FAILED, viewModel.installUi.speedTestResults[1]?.status)
    }

    @Test
    fun `全部测速失败时按内置顺序从首源开始`() {
        val viewModel = OnboardingViewModel(app)
        viewModel.speedProbe = { null }
        var started: Triple<Int, String, String>? = null
        viewModel.onStartRootfsInstall = { index, url, sha -> started = Triple(index, url, sha) }

        viewModel.onAutoStartInstall()
        await { started != null }

        assertEquals(0, started?.first)
        assertEquals(
            RootfsDownloader.SOURCES.indices.toList(),
            viewModel.installUi.sourceOrder,
        )
        assertTrue(
            viewModel.installUi.speedTestResults.values
                .all { it.status == SpeedTestStatus.FAILED },
        )
    }

    @Test
    fun `手动选源立即取消自动测速并使用所选源`() {
        val viewModel = OnboardingViewModel(app)
        val sources = RootfsDownloader.SOURCES
        viewModel.speedProbe = { url ->
            if (url == sources[2].url) Thread.sleep(400)
            2_000_000L
        }
        var started: Triple<Int, String, String>? = null
        viewModel.onStartRootfsInstall = { index, url, sha -> started = Triple(index, url, sha) }

        viewModel.onAutoStartInstall()
        await { viewModel.installUi.speedTesting }
        viewModel.onStartInstall(4, "", "")

        assertEquals(4, started?.first)
        assertEquals(sources[4].name(app), viewModel.installUi.sourceName)
        assertTrue(viewModel.installUi.sourceOrder.isEmpty())
        assertFalse(viewModel.installUi.speedTesting)
        assertEquals(InstallPhase.SOURCE, viewModel.installUi.phase)
    }
}
