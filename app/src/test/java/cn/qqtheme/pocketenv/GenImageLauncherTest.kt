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
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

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
    fun `rootfs 未安装时启动器自愈不写文件`() =
        runBlocking {
            ConsentSection.setConsentGranted(app, true)
            Prefs(app).putGenImageConfig(GenImageConfig("https://x", "k", "m"))
            assertFalse("前提：测试环境没有装 rootfs", Rootfs(app).isInstalled())

            GenImageLauncher.restoreIfMissing(app)

            val launcher = File(Rootfs(app).rootfs, "usr/local/bin/gen-image-mcp-run")
            assertFalse("没有 rootfs 时不应写启动器", launcher.exists())
        }
}
