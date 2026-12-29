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
package cn.qqtheme.pocketenv.shared.ui

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.state.DialogState

/**
 * 更新详情弹窗（纯数据展示层）：标题「发现新版本」+ 更新说明 + 当前/最新版本。
 *
 * <p>放在依赖 state + model 的展示层，避免 shared.util 反向依赖 shared.state。
 * 「立即更新」的跳转目标由调用方在确认事件里按更新源选定。
 */
object UpdateDialog {
    fun create(
        context: Context,
        meta: UpdateMeta,
        currentVersionName: String,
    ): DialogState.Confirm {
        val notes = if (meta.releaseNotes().isEmpty()) context.getString(R.string.settings_no_release_notes) else meta.releaseNotes()
        return DialogState.Confirm(
            context.getString(R.string.settings_new_version_title, meta.versionName()),
            notes + "\n\n" + context.getString(R.string.settings_current_version, currentVersionName) +
                "\n" + context.getString(R.string.settings_latest_version, meta.versionName()),
            context.getString(R.string.settings_update_now),
            false,
            context.getString(R.string.settings_update_later),
        )
    }
}
