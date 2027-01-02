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
package cn.qqtheme.pocketenv.shared.state

import cn.qqtheme.pocketenv.shared.model.GitChangeKind

/**
 * 用户对当前打开弹窗的动作（单向数据流的“事件”侧）。
 *
 * <p>渲染器 [cn.qqtheme.pocketenv.shared.ui.components.PocketDialog] 把用户点击映射为
 * [DialogEvent] 交给 ViewModel；ViewModel 依据“当前 `dialog` 变体 + 事件”路由副作用。
 * 事件本身不携带“该执行什么业务”，只描述“发生了什么”，业务语义由 ViewModel 按
 * 当前弹窗上下文决定（一个时刻只有一个弹窗打开，事件可自识别）。
 *
 * <p>路由契约：ViewModel 收到 [Dismiss] 时先关闭弹窗（把 `dialog` 置空），再通知已登记的
 * 事件处理器，使处理器能感知取消并重新打开新弹窗；其余事件直接交给处理器。无处理器时
 * 仅关闭弹窗。
 */
sealed interface DialogEvent {
    /** 请求关闭弹窗（点击遮罩 / 取消 / 关闭按钮）。由 ViewModel 负责把 `dialog` 置空。 */
    data object Dismiss : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Output] 执行中的「终止」：向命令进程发送 SIGINT。 */
    data object StopPressed : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Output] 完成后点击「打开」：交由 ViewModel 用 Intent 拉起导出文件。 */
    data object OpenPressed : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Confirm] 的确认按钮。 */
    data object ConfirmPressed : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Input] 提交输入值。 */
    data class InputSubmitted(
        val value: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Choose] 选中的选项下标。 */
    data class Picked(
        val index: Int,
    ) : DialogEvent

    /** [DialogState.ChangeSet] 确认：勾选 id + 模式 + 提交消息（DISCARD 模式 text 忽略）。 */
    data class ChangeSetConfirmed(
        val selectedIds: List<String>,
        val mode: ChangeSetMode,
        val text: String,
    ) : DialogEvent

    /** [DialogState.ChangeSet] 中点击可看差异的文件条目；携带勾选/模式/文本快照，diff 关闭后据此重建弹窗（单槽 dialog，diff 会顶掉变更弹窗）。 */
    data class ChangeSetDiffRequested(
        val id: String,
        val kind: GitChangeKind,
        val selected: Set<String>,
        val mode: ChangeSetMode,
        val text: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.MultiSelect] 确认：勾选项的 id。 */
    data class MultiSelectConfirmed(
        val selectedIds: List<String>,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.MultiSelect] 点击未安装项的下载图标：触发该 id 的下载流程。 */
    data class MultiSelectDownloadRequested(
        val id: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.BrowserConfig] 确认：选中的浏览器 id 与设备名称。 */
    data class BrowserConfigConfirmed(
        val browserId: String,
        val device: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.BrowserConfig] 点击浏览器行的安装/卸载按钮。 */
    data class BrowserActionPressed(
        val id: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Form] 确认：全部字段值（按 fields 顺序）。 */
    data class FormConfirmed(
        val values: List<String>,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Consent] 同意并继续：勾选的文档 id。 */
    data class ConsentConfirmed(
        val acceptedIds: List<String>,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Form] 字段内操作按钮：所属字段下标 + 当前全部字段值。 */
    data class FormActionPressed(
        val fieldIndex: Int,
        val values: List<String>,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.Form] 顶部状态行点击未安装项的下载图标。 */
    data object FormStatusPressed : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.CredentialsList] 点击「新增凭据」按钮。 */
    data object CredentialsAddClicked : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.CredentialsList] 点击某条凭据的「编辑」按钮。 */
    data class CredentialEditClicked(
        val key: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.CredentialsList] 点击某条凭据的「删除」按钮。 */
    data class CredentialDeleteClicked(
        val key: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.GitLogList] 点击某条提交，查看其完整补丁。 */
    data class GitLogItemClicked(
        val hash: String,
    ) : DialogEvent

    /** [cn.qqtheme.pocketenv.shared.state.DialogState.GitLogList] 点击顶行未推送提交的「撤销」：确认后 mixed reset 到父提交。 */
    data class GitLogUndoClicked(
        val hash: String,
    ) : DialogEvent

    /** [DialogState.RestoreCopies] 点击某份副本的「重新恢复」。 */
    data class RestoreCopyRestoreClicked(
        val name: String,
    ) : DialogEvent

    /** [DialogState.RestoreCopies] 点击某份副本的「删除副本」。 */
    data class RestoreCopyDeleteClicked(
        val name: String,
    ) : DialogEvent

    /** [DialogState.LocalBackups] 点击某条备份的「持久保存」。 */
    data class LocalBackupSaveClicked(
        val name: String,
    ) : DialogEvent

    /** [DialogState.LocalBackups] 点击某条备份的「删除备份」。 */
    data class LocalBackupDeleteClicked(
        val name: String,
    ) : DialogEvent

    /** [DialogState.RestoreBackups] 确认恢复列表中的所选备份下标。 */
    data class RestoreBackupPicked(
        val index: Int,
    ) : DialogEvent
}
