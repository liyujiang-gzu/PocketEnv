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
package cn.qqtheme.pocketenv.shared.model

/**
 * 远端版本元数据（来自仓库根目录 update.json）。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖，便于单元测试。JSON 解析（org.json）与
 * 版本元数据共用业务在 [cn.qqtheme.pocketenv.shared.util.UpdateSupport]，本类只承载
 * 解析结果并判定是否有新版本。
 */
class UpdateMeta(
    private val versionCode: Int,
    private val versionName: String,
    private val releaseNotes: String,
    private val releaseUrlGitee: String,
    private val releaseUrlGithub: String,
) {
    /** 远端 versionCode 高于本地时判定有新版本。 */
    fun isNewer(localVersionCode: Int): Boolean = versionCode > localVersionCode

    fun versionCode(): Int = versionCode

    fun versionName(): String = versionName

    fun releaseNotes(): String = releaseNotes

    fun releaseUrlGitee(): String = releaseUrlGitee

    fun releaseUrlGithub(): String = releaseUrlGithub
}
