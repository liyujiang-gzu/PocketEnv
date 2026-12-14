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
package cn.qqtheme.pocketenv.editor.repository

import android.content.Context
import cn.qqtheme.pocketenv.editor.model.EditorDocument
import cn.qqtheme.pocketenv.editor.model.EditorFiles
import cn.qqtheme.pocketenv.runtime.container.Rootfs

/**
 * guest 路径拼接的唯一出口。guest 路径约定：以 `/` 开头、单斜杠、无 `.`/`..` 片段
 * （见 [EditorFiles.resolve]）。后续第二个入口（如最近文件）接入时必须走此助手，
 * 保持拼接约定单点维护。
 */
object ToGuestPath {
    fun join(
        repoRoot: String,
        relativePath: String,
    ): String = repoRoot.trimEnd('/') + "/" + relativePath.trimStart('/')
}

/** 编辑器文件访问：把 guest 绝对路径读写到 rootfs 内，不启动 proot。 */
class EditorRepository(
    context: Context,
) {
    private val rootfs = Rootfs(context.applicationContext).rootfs

    /** 打开文件；失败抛 [cn.qqtheme.pocketenv.editor.model.EditorFileException]。 */
    fun read(guestPath: String): EditorDocument = EditorFiles.read(rootfs, guestPath)

    /** 保存文件；保留读取时记录的 BOM 与换行风格。 */
    fun write(
        guestPath: String,
        text: String,
        document: EditorDocument,
    ) = EditorFiles.write(rootfs, guestPath, text, document.crlf, document.bom)
}
