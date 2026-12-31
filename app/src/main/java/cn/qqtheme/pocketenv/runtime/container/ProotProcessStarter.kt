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
package cn.qqtheme.pocketenv.runtime.container

import android.content.Context
import cn.qqtheme.pocketenv.acp.ProcessStarter
import cn.qqtheme.pocketenv.shared.model.Shell

/**
 * proot 环境下的进程启动器：在 proot guest 内通过 `/bin/bash -lc` 启动命令。
 */
class ProotProcessStarter(
    private val context: Context,
) : ProcessStarter {
    override fun start(
        command: String,
        cwd: String,
    ): Process {
        val proot = UbuntuProcess.newProot(context.applicationContext)
        val script = "cd " + Shell.quote(cwd) + " && exec " + command
        val builder = ProcessBuilder(*proot.argv("/bin/bash", "-lc", script))
        UbuntuProcess.applyEnvironment(builder, proot)
        return builder.start()
    }
}
