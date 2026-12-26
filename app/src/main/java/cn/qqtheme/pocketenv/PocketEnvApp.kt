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

import android.app.Application
import android.content.Context
import cn.qqtheme.pocketenv.crash.handler.CrashHandler
import cn.qqtheme.pocketenv.editor.theme.SoraThemes
import cn.qqtheme.pocketenv.runtime.container.GenImageLauncher
import cn.qqtheme.pocketenv.runtime.container.GuestRepair
import cn.qqtheme.pocketenv.runtime.provider.SafAccess
import cn.qqtheme.pocketenv.shared.model.ThemeMode
import cn.qqtheme.pocketenv.shared.state.ConsentSection
import cn.qqtheme.pocketenv.shared.util.LocaleOverride
import cn.qqtheme.pocketenv.shared.util.syncApplicationNightMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * 应用进程入口：安装崩溃捕获，加载内存缓存的偏好状态。
 *
 * <p>崩溃日志与崩溃页跟随应用进程：进程被杀后由系统回收其子进程，
 * 无需额外清理。崩溃页运行在独立的 `:crash` 进程，主进程被结束时仍可展示。
 *
 * <p>[ConsentSection] 与 [SafAccess] 用内存缓存供同步读取（ContentProvider、
 * Activity.onCreate 不可 suspend）。同意状态须在首个 Activity 前同步就绪（冷启动
 * 竞态会误弹隐私政策弹窗），故启动时同步加载；SAF 默认值安全，启动时异步加载。
 */
class PocketEnvApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun attachBaseContext(base: Context) {
        // 语言偏好镜像同步可读，冷启动即让 Application 资源按应用内选择解析
        super.attachBaseContext(LocaleOverride.newBaseContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        // 编辑器配色要读 assets/editor/themes，必须在任何编辑页渲染前注入上下文
        SoraThemes.init(this)
        // 启动即按偏好镜像同步系统夜间模式（API 31+），让下次冷启动闪屏与偏好一致
        syncApplicationNightMode(
            this,
            getSharedPreferences(ThemeMode.MIRROR_SP, MODE_PRIVATE)
                .getString(ThemeMode.MIRROR_KEY, null),
        )
        // 同意状态需在首个 Activity 的 onCreate 前同步就绪：MainActivity 的同意弹窗
        // 与 git 缺失引导都同步读 ConsentSection，若异步加载，冷启动会读到「未同意」默认值，
        // 导致已同意用户每次冷启动都弹隐私政策弹窗、git 缺失引导被错误抑制。
        // 数据仅单个布尔，主线程阻塞数毫秒可接受（远低于 ANR 阈值）。
        runBlocking { ConsentSection.load(this@PocketEnvApp) }
        appScope.launch { SafAccess.load(this@PocketEnvApp) }
        // rootfs 自检（补齐缺失的基础软件 + 修复 JVM 信任库）与 Gen Image 启动器自愈放后台，失败不影响启动
        appScope.launch(Dispatchers.IO) {
            GuestRepair.runIfNeeded(this@PocketEnvApp)
            GenImageLauncher.restoreIfMissing(this@PocketEnvApp)
        }
    }
}
