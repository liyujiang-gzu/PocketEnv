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
package cn.qqtheme.pocketenv.acp

import java.io.File
import java.lang.ProcessBuilder

/**
 * 本地/桌面/测试环境下的进程启动器：直接启动命令，不经过 proot。
 *
 * <p>用于桌面开发调试、单元测试、以及无 proot 环境的场景。
 */
class LocalProcessStarter : ProcessStarter {
    override fun start(
        command: String,
        cwd: String,
    ): Process {
        val builder = ProcessBuilder("bash", "-lc", command)
        builder.directory(File(cwd))
        return builder.start()
    }
}
