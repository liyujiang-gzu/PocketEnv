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

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import cn.qqtheme.pocketenv.api.GitApi
import cn.qqtheme.pocketenv.host.AppExit
import cn.qqtheme.pocketenv.host.AppRestart
import cn.qqtheme.pocketenv.shared.git.GitCoordinator
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.state.ChangeSetMode
import cn.qqtheme.pocketenv.shared.ui.TerminalSupport
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 终端页 ViewModel：承载可观察状态。
 *
 * <p>单向数据流：[ui] 是不可变 [TerminalUiState] 快照的 [StateFlow]，全部状态变更在
 * ViewModel 内以 copy 完成；用户弹窗动作经 [onDialogEvent] 回传，由 [intent] 路由
 * 副作用（改状态、发 [hostEvents] 宿主事件、投递 [SnackbarManager] 提示）。
 * 弹窗事件处理见 [cn.qqtheme.pocketenv.terminal.ui.TerminalViewModelDialogs]，git 操作
 * 见 [cn.qqtheme.pocketenv.terminal.ui.TerminalViewModelGit]（同包扩展函数）。
 */
class TerminalViewModel(
    application: Application,
) : AndroidViewModel(application) {
    /** 内部可变状态：供同包扩展文件写回，不对外暴露。 */
    internal val uiState = MutableStateFlow(TerminalUiState())

    /** 终端页可观察状态：不可变快照经 StateFlow 单向流出，宿主 Compose 收集渲染。 */
    val ui: StateFlow<TerminalUiState> = uiState.asStateFlow()

    /** Application Context，用于取文案资源。 */
    internal val app = getApplication<Application>()

    /** 工作区路径提供者（由控制器注入）：无受版本管理文件时列出一级目录。 */
    internal var workspaceProvider: () -> String? = { null }

    /** git 命令执行源：经 [GitApi] 接口注入，不直接依赖项目 feature 的数据源实现。 */
    internal lateinit var repository: GitApi

    /** 宿主注入 Git 数据源；已由测试显式注入时不覆盖。 */
    internal fun bindGitRepository(source: GitApi) {
        if (!::repository.isInitialized) repository = source
    }

    /** 项目台与终端共用的 Git 协调器：经 provider 读取当前仓库，测试替换 [repository] 即生效。 */
    internal val git: GitCoordinator by lazy { GitCoordinator { repository } }

    /** 宿主侧事件流：ViewModel 无法直接操作的副作用（进程/服务/会话）交由宿主执行。 */
    private val _hostEvents = MutableSharedFlow<TerminalHostEvent>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val hostEvents: SharedFlow<TerminalHostEvent> = _hostEvents

    /** 投递宿主事件：供同包扩展文件使用。 */
    internal fun emitHostEvent(event: TerminalHostEvent) {
        _hostEvents.tryEmit(event)
    }

    /** 当前弹窗对应的动作上下文；关闭弹窗时清空。 */
    internal var intent: DialogIntent? = null

    /** 最近一次打开提交历史时的仓库根，供点击某条提交拉取补丁。 */
    internal var gitLogDir: String? = null

    /** 当前 Git 页签加载任务与代次：重复点击时取消旧任务并丢弃过期结果/回调。 */
    internal var gitOpenJob: Job? = null
    internal var gitOpenGeneration = 0L

    // --------------------------------------------------------------- 状态写入

    /**
     * 宿主 Controller 的状态变更入口：抽屉/会话/修饰键/安装覆盖层/标题等宿主编排字段，
     * 一律经此以 copy 写入，保持状态单向流动。
     */
    fun mutate(transform: (TerminalUiState) -> TerminalUiState) {
        uiState.value = transform(uiState.value)
    }

    // --------------------------------------------------------------- 弹窗（纯数据）

    /** 结束运行中会话的确认弹窗；确认后经宿主事件让宿主真正移除会话。 */
    fun confirmStopSession(
        index: Int,
        sessionLabel: String,
    ) {
        intent = DialogIntent.StopSession(index)
        uiState.value = uiState.value.copy(dialog = TerminalSupport.stopSessionConfirmDialog(app, sessionLabel))
    }

    /** 退出应用确认弹窗（纯数据）；确认后宿主执行 [AppExit.exit]。 */
    fun showExitConfirm() {
        intent = DialogIntent.Exit
        uiState.value = uiState.value.copy(dialog = AppExit.confirmDialog(app))
    }

    /** 重启环境确认弹窗（纯数据）；确认后宿主执行 [AppRestart.restart]。 */
    fun showRestartConfirm() {
        intent = DialogIntent.Restart
        uiState.value = uiState.value.copy(dialog = AppRestart.confirmDialog(app))
    }

    /** APK 安装确认弹窗（纯数据）：展示路径与大小，确认后由宿主拉起安装器。 */
    fun confirmInstallApk(
        path: String,
        size: String,
    ) {
        intent = DialogIntent.InstallApk(path)
        uiState.value = uiState.value.copy(dialog = TerminalSupport.apkInstallConfirmDialog(app, path, size))
    }

    /** 链接访问确认弹窗（纯数据）：确认后由宿主用内置浏览器打开链接。 */
    fun confirmOpenLink(url: String) {
        intent = DialogIntent.OpenLink(url)
        uiState.value = uiState.value.copy(dialog = TerminalSupport.linkConfirmDialog(app, url))
    }

    /** Vite 发布构建生成 dist 后的确认弹窗：确认后进入导出格式选择。 */
    fun confirmExportDist(dir: String) {
        intent = DialogIntent.ExportDist(dir)
        uiState.value = uiState.value.copy(dialog = TerminalSupport.distExportConfirmDialog(app))
    }

    /** Vite dist 导出格式选择弹窗：确认后按选中的 tar.gz / zip 由宿主执行打包导出。 */
    fun chooseDistExportFormat(dir: String) {
        intent = DialogIntent.PickDistFormat(dir)
        uiState.value = uiState.value.copy(dialog = TerminalSupport.distExportFormatDialog(app))
    }

    internal var pendingChangeSet: ChangeSetSnapshot? = null
}

/** 当前弹窗对应的动作上下文；与 [TerminalUiState.dialog] 变体一一对应。 */
internal sealed interface DialogIntent {
    /** 变更情况弹窗：确认事件按 dir 路由校验。 */
    data class ChangeSetOpen(
        val dir: String,
    ) : DialogIntent

    /** 变更情况二次确认：按模式与勾选范围执行提交或批量回退。 */
    data class ChangeSetAction(
        val dir: String,
        val ids: List<String>,
        val mode: ChangeSetMode,
        val text: String,
    ) : DialogIntent

    /** 放弃单个文件更改确认：确认后按分组恢复/删除。 */
    data class DiscardChange(
        val dir: String,
        val path: String,
        val kind: GitChangeKind,
        val originPath: String? = null,
    ) : DialogIntent

    /** 重命名表单：确认后校验并执行 `git mv`。 */
    data class RenameFile(
        val dir: String,
        val path: String,
    ) : DialogIntent

    /** 删除确认：确认后执行 `git rm -f`。 */
    data class DeleteFile(
        val dir: String,
        val path: String,
    ) : DialogIntent

    /** 撤销顶行未推送提交确认：确认后 mixed reset 到父提交，改动保留在工作区。 */
    data class UndoHeadCommit(
        val dir: String,
        val hash: String,
    ) : DialogIntent

    /** 推送前输入远端地址：确认后 `git remote add` 再推送。 */
    data class PushRemote(
        val dir: String,
    ) : DialogIntent

    /** 结束运行中会话确认：服务会话列表下标。 */
    data class StopSession(
        val index: Int,
    ) : DialogIntent

    /** 退出应用确认。 */
    data object Exit : DialogIntent

    /** 重启环境确认。 */
    data object Restart : DialogIntent

    /** APK 安装确认：确认后按 guest 路径拉起安装器。 */
    data class InstallApk(
        val path: String,
    ) : DialogIntent

    /** 链接访问确认：确认后在内置浏览器打开该链接。 */
    data class OpenLink(
        val url: String,
    ) : DialogIntent

    /** Vite 发布构建确认：确认后选择导出格式。 */
    data class ExportDist(
        val dir: String,
    ) : DialogIntent

    /** Vite dist 导出格式选择：确认后由宿主执行打包导出。 */
    data class PickDistFormat(
        val dir: String,
    ) : DialogIntent
}

/** 宿主侧副作用事件：ViewModel 无法直接操作的进程/服务/会话动作，由宿主 Controller 收集执行。 */
sealed interface TerminalHostEvent {
    /** 用户确认退出：宿主执行 [AppExit.exit]。 */
    data object ExitRequested : TerminalHostEvent

    /** 用户确认重启：宿主执行 [AppRestart.restart]。 */
    data object RestartRequested : TerminalHostEvent

    /** 用户确认结束会话：宿主移除 [index] 下标对应的会话。 */
    data class StopSession(
        val index: Int,
    ) : TerminalHostEvent

    /** 用户确认安装 APK：宿主按 guest 路径拉起安装器。 */
    data class InstallApk(
        val path: String,
    ) : TerminalHostEvent

    /** 用户确认访问链接：宿主用内置浏览器打开该地址。 */
    data class OpenLink(
        val url: String,
    ) : TerminalHostEvent

    /** 用户确认打包导出 Vite dist：宿主运行导出脚本并发布到公共 Download。 */
    data class ExportDist(
        val dir: String,
        val zip: Boolean,
    ) : TerminalHostEvent
}
