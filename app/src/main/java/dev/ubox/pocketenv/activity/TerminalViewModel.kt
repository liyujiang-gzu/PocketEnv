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
import androidx.lifecycle.viewModelScope
import dev.ubox.pocketenv.ui.compose.terminal.TerminalUiState
import dev.ubox.pocketenv.util.CommandStore
import kotlinx.coroutines.launch

/**
 * 终端页 ViewModel：承载可观察状态与快捷命令持久化。
 *
 * <p>MAD 重构（阶段二）：从 TerminalActivity 拆出。终端会话/服务与
 * TerminalView 仍由 Activity 编排（生命周期强相关），快捷命令的增删改查
 * 与持久化下沉到 ViewModel。
 *
 * <p>快捷命令经 DataStore 异步读写；[ui.commands] 缓存当前列表供同步
 * 查询，mutation 先更新缓存再异步落盘。
 */
class TerminalViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** 快捷命令数据源；由 Activity 以自身 Context 注入（Robolectric 沙箱下保持一致）。 */
    private lateinit var commandStore: CommandStore

    /** 终端页可观察状态（会话快照/命令列表/弹窗等）。 */
    val ui = TerminalUiState()

    /** 绑定数据源并异步载入已有命令。 */
    fun bind(store: CommandStore) {
        commandStore = store
        refreshCommands()
    }

    /** 从 DataStore 读取快捷命令并同步到 [ui.commands]。 */
    fun refreshCommands() {
        viewModelScope.launch { ui.commands = commandStore.load() }
    }

    /** 当前快捷命令列表（取自缓存 [ui.commands]，mutation 已即时更新）。 */
    fun commands(): List<String> = ui.commands

    /** 追加一条快捷命令并异步持久化。 */
    fun addCommand(command: String) {
        val commands = ui.commands.toMutableList()
        commands.add(command)
        ui.commands = commands
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 替换指定快捷命令并异步持久化；越界忽略。 */
    fun updateCommand(
        index: Int,
        command: String,
    ) {
        val commands = ui.commands.toMutableList()
        if (index !in commands.indices) return
        commands[index] = command
        ui.commands = commands
        viewModelScope.launch { commandStore.save(commands) }
    }

    /** 删除指定快捷命令并异步持久化；越界忽略。 */
    fun deleteCommand(index: Int) {
        val commands = ui.commands.toMutableList()
        if (index !in commands.indices) return
        commands.removeAt(index)
        ui.commands = commands
        viewModelScope.launch { commandStore.save(commands) }
    }
}
