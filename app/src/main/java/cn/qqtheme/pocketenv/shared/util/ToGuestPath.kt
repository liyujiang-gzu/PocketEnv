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

/**
 * guest 路径拼接的唯一出口。guest 路径约定：以 `/` 开头、单斜杠、无 `.`/`..` 片段
 * （见 [cn.qqtheme.pocketenv.editor.model.EditorFiles.resolve]）。后续第二个入口（如最近文件）
 * 接入时必须走此助手，保持拼接约定单点维护。
 */
object ToGuestPath {
    fun join(
        repoRoot: String,
        relativePath: String,
    ): String = repoRoot.trimEnd('/') + "/" + relativePath.trimStart('/')
}
