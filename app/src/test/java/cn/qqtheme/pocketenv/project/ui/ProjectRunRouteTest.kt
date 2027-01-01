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
package cn.qqtheme.pocketenv.project.ui

import cn.qqtheme.pocketenv.shared.model.Projects
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectRunRouteTest {
    @Test
    fun `Vite 脚本包含安装依赖与开发服务器命令`() {
        val script = Projects.viteDevScript("/root/work/web")
        assertTrue(script.contains("npm install --loglevel info"))
        assertTrue(script.contains("npm run dev -- --logLevel info"))
        assertFalse(script.contains("CMD_PHASE_DONE"))
    }

    @Test
    fun `Android debug 脚本包含构建与备份目录拷贝`() {
        val script = Projects.debugBuildScript("/root/work/app")
        assertTrue(script.contains("./gradlew assembleDebug --info --configuration-cache"))
        assertTrue(script.contains("/sdcard/Download/backups/"))
        assertTrue(script.contains("cp \"\$APK\" ${Projects.EXPORT_DIR}/"))
        // 终端页只认机器标记，提示文案出现次数不再是契约
        assertTrue(script.contains("echo \"${Projects.APK_MARKER}${Projects.EXPORT_DIR}/\$NAME\""))
    }
}
