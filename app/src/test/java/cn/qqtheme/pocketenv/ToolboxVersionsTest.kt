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

import cn.qqtheme.pocketenv.settings.ui.SettingsUiState
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.ToolboxVersions
import cn.qqtheme.pocketenv.shared.ui.summary
import cn.qqtheme.pocketenv.shared.ui.title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 多版本工具契约：模型版本、资源文案、设置默认值与 guest 脚本保持同一取值域。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ToolboxVersionsTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `Node 与 Python 版本资源由模型填充且不再硬编码`() {
        for (entry in ToolboxVersions.NODE) {
            val tool = Toolbox.require(entry.id)
            assertEquals("Node.js v${entry.version}", tool.title(app))
            assertTrue("简介应带版本", tool.summary(app).contains(entry.version))
        }
        for (entry in ToolboxVersions.PYTHON) {
            val tool = Toolbox.require(entry.id)
            assertEquals("Python ${ToolboxVersions.majorMinor(entry.version)}", tool.title(app))
            assertTrue("简介应带完整版本", tool.summary(app).contains(entry.version))
        }
        val state = SettingsUiState()
        assertEquals(ToolboxVersions.NODE_DEFAULT_VERSION, state.nodeDefaultVersion)
        assertEquals(ToolboxVersions.PYTHON_DEFAULT_VERSION, state.pythonDefaultVersion)
    }

    @Test
    fun `模型版本与 guest 脚本清单保持一致`() {
        assertGuestScriptContains("ubox-node", ToolboxVersions.NODE.map { it.version })
        assertGuestScriptContains("ubox-python", ToolboxVersions.PYTHON.map { it.version })
        assertGuestScriptContains("ubox-android-ndk", listOf(ToolboxVersions.ANDROID_NDK))
        // 资源中不应再出现具体版本字面量，避免升级时漏改文案
        val raw =
            listOf("app/src/main/res/values/strings_tools.xml", "src/main/res/values/strings_tools.xml")
                .map(::File)
                .first { it.isFile }
                .readText()
        for (entry in ToolboxVersions.NODE + ToolboxVersions.PYTHON) {
            assertFalse("资源不应硬编码 ${entry.version}", raw.contains(entry.version))
        }
    }

    private fun assertGuestScriptContains(
        name: String,
        versions: List<String>,
    ) {
        val script =
            listOf("app/src/main/assets/guest/$name", "src/main/assets/guest/$name")
                .map(::File)
                .first { it.isFile }
                .readText()
        for (version in versions) {
            assertTrue("$name 应包含 $version", script.contains(version))
        }
    }
}
