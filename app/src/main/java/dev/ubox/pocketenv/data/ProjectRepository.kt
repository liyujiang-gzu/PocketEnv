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
package dev.ubox.pocketenv.data

import android.content.Context
import dev.ubox.pocketenv.runtime.UbuntuProcess

/**
 * 项目台数据源：封装对 guest（UbuntuProcess 脚本）的访问。
 *
 * <p>从 ProjectActivity 抽出的数据访问层，使 Activity/ViewModel 只依赖本接口，
 * 便于测试与后续迁协程。方法当前为同步调用，由调用方在后台线程执行。
 */
class ProjectRepository(
    private val context: Context,
) {
    /** 在 guest 中执行脚本并返回输出。 */
    fun runScript(
        command: String,
        timeoutMs: Int,
    ): String = UbuntuProcess.runScript(context, command, UbuntuProcess.timeoutMs(timeoutMs.toLong()))
}
