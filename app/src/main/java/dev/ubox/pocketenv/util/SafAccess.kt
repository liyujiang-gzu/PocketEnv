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
package dev.ubox.pocketenv.util

import android.content.Context
import androidx.core.content.edit
import dev.ubox.pocketenv.runtime.SshManager

/**
 * 「授权访问 Ubuntu」开关的状态：决定是否把容器（rootfs）文件通过 SAF 暴露给第三方应用。
 *
 * <p>与「授权访问 /sdcard」不同，这是纯软件控制，无需跳系统页：provider 各查询入口回读本开关，
 * 关闭即隐藏 root、第三方读不到内容。默认不暴露（收紧）。只管第三方 SAF 可见性，
 * 不影响 proot/终端对文件的读写（那些走 Rootfs 内部路径，不经 SAF）。
 *
 * <p>沿用 [SshManager] 的集中 prefs 文件 `ubox`，不另建 prefs 各处漂移。
 */
object SafAccess {
    const val PREFS = "ubox"
    const val PREF_SAF_ACCESS = "saf_access"

    /** 默认不暴露容器文件给第三方。 */
    const val DEFAULT = false

    /** 读开关真实状态；无 prefs 时为默认值。供 provider 各查询入口先调。 */
    @JvmStatic
    fun granted(context: Context?): Boolean {
        if (context == null) return DEFAULT
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(PREF_SAF_ACCESS, DEFAULT)
    }

    /** 写开关真实状态；写后 provider 即时生效。 */
    @JvmStatic
    fun setGranted(
        context: Context?,
        granted: Boolean,
    ) {
        if (context == null) return
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putBoolean(PREF_SAF_ACCESS, granted) }
    }
}
