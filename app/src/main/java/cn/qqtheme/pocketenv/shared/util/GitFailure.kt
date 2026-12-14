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
package cn.qqtheme.pocketenv.shared.util

import android.content.Context
import cn.qqtheme.pocketenv.R

/** Git 命令失败提示：非仓库目录给出友好文案，其余透出原因（空则回退通用失败文案）。 */
object GitFailure {
    @JvmStatic
    fun message(
        context: Context,
        error: Exception,
    ): String {
        val detail = error.message.orEmpty().trim()
        return when {
            detail.isEmpty() -> context.getString(R.string.project_run_failed, error.javaClass.simpleName)
            detail.contains("not a git repository", ignoreCase = true) ->
                context.getString(R.string.terminal_git_not_repo)
            else -> context.getString(R.string.project_run_failed, detail)
        }
    }
}
