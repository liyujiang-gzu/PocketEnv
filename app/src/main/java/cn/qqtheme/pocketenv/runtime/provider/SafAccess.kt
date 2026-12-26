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
package cn.qqtheme.pocketenv.runtime.provider

import android.content.Context
import cn.qqtheme.pocketenv.shared.util.Prefs

/**
 * 「授权访问 Ubuntu」开关的状态：决定是否把容器（rootfs）文件通过 SAF 暴露给第三方应用。
 *
 * <p>与「授权访问 /sdcard」不同，这是纯软件控制，无需跳系统页：provider 各查询入口回读本开关，
 * 关闭即隐藏 root、第三方读不到内容。默认不暴露（收紧）。只管第三方 SAF 可见性，
 * 不影响 proot/终端对文件的读写（那些走 Rootfs 内部路径，不经 SAF）。
 *
 * <p>ContentProvider 无法 suspend，故用内存缓存 [cached]；启动时从 DataStore 加载，
 * 设置变更时同步更新缓存。加载前缓存为 [DEFAULT]（安全默认值）。
 */
object SafAccess {
    /** 默认不暴露容器文件给第三方。 */
    const val DEFAULT = false

    @Volatile
    private var cached: Boolean = DEFAULT

    /** ContentProvider 同步读当前状态。加载前返回 [DEFAULT]。 */
    @JvmStatic
    fun granted(): Boolean = cached

    /** 同步更新内存缓存（provider 即时可见），供 UI 切换先置缓存、再由协程落盘。 */
    @JvmStatic
    fun setCached(granted: Boolean) {
        cached = granted
    }

    /** 启动时从 DataStore 加载状态到缓存。应在 Activity/Service 早期调用。 */
    suspend fun load(context: Context) {
        val prefs = Prefs(context)
        cached = prefs.boolean(prefs.safGranted)
    }

    /** 写状态到 DataStore 并同步更新缓存（suspend 写入，调用方需在协程中执行）。 */
    suspend fun setGranted(
        context: Context,
        granted: Boolean,
    ) {
        cached = granted
        val prefs = Prefs(context)
        prefs.putBoolean(prefs.safGranted, granted)
    }
}
