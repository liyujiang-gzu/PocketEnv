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
package dev.ubox.pocketenv.activity

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.ubox.pocketenv.ui.compose.terminal.TerminalUiState
import dev.ubox.pocketenv.util.CommandStore

/**
 * 终端页 ViewModel：承载可观察状态与快捷命令持久化。
 *
 * <p>MAD 重构（阶段二）：从 TerminalActivity 拆出。终端会话/服务与
 * TerminalView 仍由 Activity 编排（生命周期强相关），快捷命令的增删改查
 * 与持久化下沉到 ViewModel。
 */
class TerminalViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** 快捷命令数据源；由 Activity 以自身 Context 注入（Robolectric 沙箱下保持一致）。 */
    private lateinit var commandStore: CommandStore

    /** 终端页可观察状态（会话快照/命令列表/弹窗等）。 */
    val ui = TerminalUiState()

    /** 绑定数据源并载入已有命令。 */
    fun bind(store: CommandStore) {
        commandStore = store
        refreshCommands()
    }

    /** 从偏好读取快捷命令并同步到 [ui]。 */
    fun refreshCommands() {
        ui.commands = commandStore.load()
    }

    /** 当前快捷命令列表（弹窗/执行前取最新，避免持有过期快照）。 */
    fun commands(): List<String> = commandStore.load()

    /** 追加一条快捷命令并持久化。 */
    fun addCommand(command: String) {
        val commands = commandStore.load().toMutableList()
        commands.add(command)
        commandStore.save(commands)
        refreshCommands()
    }

    /** 替换指定快捷命令并持久化；越界忽略。 */
    fun updateCommand(
        index: Int,
        command: String,
    ) {
        val commands = commandStore.load().toMutableList()
        if (index !in commands.indices) return
        commands[index] = command
        commandStore.save(commands)
        refreshCommands()
    }

    /** 删除指定快捷命令并持久化；越界忽略。 */
    fun deleteCommand(index: Int) {
        val commands = commandStore.load().toMutableList()
        if (index !in commands.indices) return
        commands.removeAt(index)
        commandStore.save(commands)
        refreshCommands()
    }
}
