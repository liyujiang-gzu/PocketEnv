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
import android.util.Log
import cn.qqtheme.pocketenv.system.host.ConsentSection

/**
 * 应用启动时的 rootfs 自检：补齐被删或装坏的基础软件，并修复 JVM 信任库。
 *
 * <p>guest 侧脚本（`ubox-install repair`）在环境正常时只做 dpkg 查询，不联网、不改文件；
 * 只有检测到缺失才执行 apt 与信任库修复。自检在后台进行，失败只记日志并在下次启动重试，
 * 不阻塞界面。
 */
object GuestRepair {
    private const val TAG = "GuestRepair"

    /** 修复可能触发 apt 安装基础包，超时给足；正常环境几秒内返回。 */
    private const val TIMEOUT_MS = 10 * 60 * 1000L

    /** guest 侧自检脚本：检测基础包与 JVM 信任库，缺失才修复。 */
    @JvmStatic
    fun script(): String = "ubox-install repair"

    /** 后台执行自检：未同意隐私政策或 rootfs 未安装时跳过。 */
    @JvmStatic
    fun runIfNeeded(context: Context) {
        if (!ConsentSection.consentGranted() || !Rootfs(context).isInstalled()) return
        try {
            val output = UbuntuProcess.runScript(context, script(), TIMEOUT_MS)
            // 环境正常时脚本只回一句「完成」，只有发生过修复才值得记录
            if (output.contains("==>")) Log.i(TAG, output.trim())
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (error: Exception) {
            Log.w(TAG, "rootfs 自检失败", error)
        }
    }
}
