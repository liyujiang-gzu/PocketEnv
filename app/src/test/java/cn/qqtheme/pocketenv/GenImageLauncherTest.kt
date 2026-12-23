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

import cn.qqtheme.pocketenv.runtime.container.GenImageLauncher
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** 启动阶段的 Gen Image 启动器自愈：环境不满足时必须静默跳过，不能拖慢或打断启动。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GenImageLauncherTest {
    private val app = RuntimeEnvironment.getApplication()

    @After
    fun clean() =
        runBlocking {
            Prefs(app).clear()
            ConsentSection.load(app)
        }

    @Test
    fun `启动器缺失且配置完整时才生成补写脚本`() {
        val launcher = Files.createTempDirectory("gen-image-heal").resolve("gen-image-mcp-run").toFile()
        val complete = GenImageConfig("https://x", "k", "m")
        val incomplete = GenImageConfig("https://x", "", "m")

        val script = GenImageLauncher.launcherScriptIfNeeded(launcher, complete)
        assertNotNull("缺失 + 配置完整应补写", script)
        assertTrue("补写脚本应写同一路径", script!!.contains("cat > " + Toolbox.genImageLauncherPath()))

        assertNull("缺失 + 配置不完整不应补写", GenImageLauncher.launcherScriptIfNeeded(launcher, incomplete))

        assertTrue(launcher.createNewFile())
        assertNull("启动器已存在不应重写", GenImageLauncher.launcherScriptIfNeeded(launcher, complete))
    }

    @Test
    fun `rootfs 未安装时启动器自愈不写文件`() =
        runBlocking {
            ConsentSection.setConsentGranted(app, true)
            Prefs(app).putGenImageConfig(GenImageConfig("https://x", "k", "m"))
            assertFalse("前提：测试环境没有装 rootfs", Rootfs(app).isInstalled())

            GenImageLauncher.restoreIfMissing(app)

            val launcher = File(Rootfs(app).rootfs, Toolbox.genImageLauncherPath().removePrefix("/"))
            assertFalse("没有 rootfs 时不应写启动器", launcher.exists())
        }
}
