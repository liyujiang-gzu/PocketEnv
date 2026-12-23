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

import android.content.Context
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import java.io.File

/**
 * 测试固件：构造/清理「已安装 rootfs」目录布局，供依赖 rootfs 已装的页面流程复用。
 * 此前 ConsentFlowTest、ProjectRestartTest、TerminalQuickCommandTest 各自内联过同一布局，
 * 统一收拢避免标记契约漂移。
 */
object TestRootfs {
    /** rootfs 目录：`filesDir/ubox/rootfs`。 */
    fun path(context: Context): File = File(context.filesDir, "ubox/rootfs")

    /** 清除 rootfs 目录与持久化安装状态（重置到未安装状态）。 */
    fun reset(context: Context) {
        deleteRecursively(path(context))
        Rootfs(context).installState.delete()
    }

    /** 构造已安装布局：持久化状态 + `.ubox-installed` 标记 + `bin/bash`。 */
    fun fakeInstalled(context: Context) {
        val rootfs = path(context)
        val bin = File(rootfs, "bin")
        bin.mkdirs()
        File(rootfs, ".ubox-installed").createNewFile()
        File(bin, "bash").createNewFile()
        Rootfs(context).installState.apply {
            parentFile?.mkdirs()
            writeText(Rootfs.STATE_INSTALLED)
        }
    }

    /** 模拟重置半删后残留目录布局（持久化状态已落重置中）。 */
    fun fakeResettingResidue(context: Context) {
        val rootfs = path(context)
        val bin = File(rootfs, "bin")
        bin.mkdirs()
        File(rootfs, ".ubox-installed").createNewFile()
        File(bin, "bash").createNewFile()
        Rootfs(context).installState.apply {
            parentFile?.mkdirs()
            writeText(Rootfs.STATE_RESETTING)
        }
    }

    private fun deleteRecursively(file: File) {
        file.listFiles()?.forEach { deleteRecursively(it) }
        file.delete()
    }
}
