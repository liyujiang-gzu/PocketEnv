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
package cn.qqtheme.pocketenv.terminal.ui

import java.util.IdentityHashMap

/**
 * 会话 → 项目目录映射，供终端页 Git 管理按「当前会话」定位仓库。
 *
 * <p>agent 拉起会话时记录项目目录；在会话抽屉里切换会话后，Git 管理不再依赖
 * 进入终端页那次路由携带的目录。按会话对象身份区分（TerminalSession 未重写
 * equals，使用 [IdentityHashMap] 避免不同会话被误判为同一个）。
 */
class SessionDirectories<K : Any> {
    private val dirs = IdentityHashMap<K, String>()

    /** 记录会话的项目目录；空值忽略，避免把已有记录覆盖成空。 */
    fun remember(
        session: K,
        dir: String?,
    ) {
        if (!dir.isNullOrBlank()) dirs[session] = dir
    }

    /** 会话结束时移除记录，避免映射随会话列表无限增长。 */
    fun forget(session: K) {
        dirs.remove(session)
    }

    /** 当前会话的项目目录；未记录时返回 null，由调用方回退到路由目录/工作区。 */
    fun dirOf(session: K?): String? = session?.let { dirs[it] }

    /** 重置环境时清空全部记录。 */
    fun clear() {
        dirs.clear()
    }
}
