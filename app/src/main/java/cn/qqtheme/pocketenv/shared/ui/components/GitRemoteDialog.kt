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
package cn.qqtheme.pocketenv.shared.ui.components

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.state.DialogState

/** 未配置远端时的地址输入弹窗：确认后由调用方执行 `git remote add` 再推送。 */
fun gitRemoteDialog(context: Context): DialogState.Form =
    DialogState.Form(
        context.getString(R.string.project_git_remote_title),
        context.getString(R.string.project_git_remote_message),
        listOf(DialogState.Field(context.getString(R.string.project_git_remote_label))),
        context.getString(R.string.project_git_remote_confirm),
    )
