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
import cn.qqtheme.pocketenv.shared.model.GenImageConfig
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.util.Prefs
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Gen Image 启动器自愈。
 *
 * <p>启动器 `/usr/local/bin/gen-image-mcp-run` 只由设置页「配置」写入，rootfs 重置或误删后
 * 智能体一启动就 `spawn ENOENT`。已保存配置完整时在启动阶段静默补回，配置缺失（用户没配过）
 * 则不动，避免写出一个指向空地址的连接器；失败只记日志并在下次启动重试。
 */
object GenImageLauncher {
    private const val TAG = "GenImageLauncher"

    /** 只写一个小脚本，超时给足；正常几百毫秒返回。 */
    private const val TIMEOUT_MS = 60 * 1000L

    /** 启动器在 rootfs 内的相对路径：由脚本写入用的绝对路径派生，避免两处各写一份。 */
    private val LAUNCHER = Toolbox.genImageLauncherPath().removePrefix("/")

    /** 启动阶段调用：未同意隐私政策、rootfs 未安装或配置不完整时跳过。 */
    @JvmStatic
    fun restoreIfMissing(context: Context) {
        if (!ConsentSection.consentGranted()) return
        val rootfs = Rootfs(context)
        if (!rootfs.isInstalled()) return
        val launcher = File(rootfs.rootfs, LAUNCHER)
        val config = runBlocking { Prefs(context).genImageConfig() }
        val script = launcherScriptIfNeeded(launcher, config) ?: return
        try {
            UbuntuProcess.runScript(context, script, TIMEOUT_MS)
            Log.i(TAG, "已按已保存配置补回 Gen Image 启动器")
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (error: Exception) {
            Log.w(TAG, "补回 Gen Image 启动器失败", error)
        }
    }

    /**
     * 需要补写时返回启动器脚本，否则返回 null：只在启动器缺失且已保存配置完整时补，
     * 用户没配过不该凭空生成一个指向空地址的连接器。
     */
    internal fun launcherScriptIfNeeded(
        launcher: File,
        config: GenImageConfig,
    ): String? = if (!launcher.exists() && config.isComplete()) Toolbox.genImageLauncherScript(config) else null
}
