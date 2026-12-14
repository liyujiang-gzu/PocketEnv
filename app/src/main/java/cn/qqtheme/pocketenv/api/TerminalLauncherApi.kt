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
package cn.qqtheme.pocketenv.api

/**
 * 打开终端页的接口（跨 feature 隔离）。
 *
 * <p>由导航层（`system.nav.AppNavigator` / 宿主）实现；project、onboarding 需要进入终端
 * 执行命令时依赖本接口，而非直接依赖 terminal 的 Activity。
 */
interface TerminalLauncherApi {
    /** 打开终端页；[name] 会话名，[command] 进入后自动执行的命令，均可为空。 */
    fun open(
        name: String?,
        command: String?,
    )
}
