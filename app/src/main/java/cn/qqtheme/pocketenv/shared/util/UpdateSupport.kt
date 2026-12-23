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
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.state.DialogState
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 版本更新共用业务：拉取/解析 update.json、构造更新详情弹窗、发布源地址。
 *
 * <p>设置页「关于」与项目台启动检查共用本类，保证版本元数据契约、更新源地址与
 * 更新详情弹窗文案只有一处定义，避免两处实现漂移。
 */
object UpdateSupport {
    /** 版本元数据地址，按更新源选择。 */
    const val META_URL_GITEE = "https://gitee.com/li_yu_jiang/PocketEnv/raw/main/update.json"
    const val META_URL_GITHUB = "https://raw.githubusercontent.com/liyujiang-gzu/PocketEnv/main/update.json"

    /** 远端发布页兜底地址（update.json 缺少发布链接时使用）。 */
    private const val RELEASES_URL = "https://github.com/liyujiang-gzu/PocketEnv/releases/"

    /** 拉取版本元数据 JSON 文本（带 UA 与连接/读取超时）。 */
    fun fetch(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "PocketEnv-UpdateCheck")
        return try {
            val code = connection.responseCode
            if (code != 200) throw IOException("HTTP $code")
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            connection.inputStream.use { input ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    out.write(buffer, 0, read)
                }
            }
            out.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }

    /** 解析版本元数据 JSON（org.json），字段缺失时给出兜底值。 */
    fun parse(json: String): UpdateMeta {
        val jsonObj = JSONObject(json)
        return UpdateMeta(
            jsonObj.optInt("versionCode", 0),
            jsonObj.optString("versionName", ""),
            jsonObj.optString("releaseNotes", ""),
            jsonObj.optString("releaseUrlGitee", RELEASES_URL),
            jsonObj.optString("releaseUrlGithub", RELEASES_URL),
        )
    }

    /**
     * 更新详情弹窗（纯数据）：标题「发现新版本」+ 更新说明 + 当前/最新版本。
     *
     * <p>「立即更新」的跳转目标由调用方在确认事件里按更新源选定。
     */
    fun updateDialog(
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
