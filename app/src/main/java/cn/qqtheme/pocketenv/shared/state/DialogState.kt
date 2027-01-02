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
 * 全应用统一弹窗模型：纯数据，不携带任何回调（单向数据流）。
 *
 * <p>弹窗是 UI 状态的一部分，由 ViewModel 的 `StateFlow<UiState>` 暴露；用户动作经
 * [cn.qqtheme.pocketenv.shared.state.DialogEvent] 回传 ViewModel，由 ViewModel 路由副作用
 * （改状态、发 host 事件、投递 Snackbar），不再把 `Runnable`/`Consumer` 内嵌进状态对象。
 * 关闭（把 `state.dialog` 置空）由 ViewModel 处理事件时负责。
 */
sealed interface DialogState {
    data class Confirm(
        val title: String,
        val message: String,
        val confirmLabel: String,
        val danger: Boolean = false,
        val dismissLabel: String? = null,
        /** 暂停/停止等会中断当前任务但可恢复的操作，确认按钮用警告色。 */
        val warning: Boolean = false,
    ) : DialogState

    data class Input
        @JvmOverloads
        constructor(
            val title: String,
            val hint: String,
            val initial: String = "",
            val confirmLabel: String,
            val error: String? = null,
            /** 输入框字段名（label），须为简洁字段名而非弹窗标题。 */
            val label: String,
        ) : DialogState

    data class Choose
        @JvmOverloads
        constructor(
            val title: String,
            val options: List<String>,
            val selected: Int = 0,
            val confirmLabel: String? = null,
            val message: String? = null,
        ) : DialogState

    /** 多选项：id 供事件识别，label 用于展示；downloadable 为 true 表示尚未安装，渲染为下载入口而非勾选框。 */
    data class Choice(
        val id: String,
        val label: String,
        val downloadable: Boolean = false,
    )

    /** 纯多选（MCP 连接器选择要注册的智能体）。 */
    data class MultiSelect
        @JvmOverloads
        constructor(
            val title: String,
            val message: String? = null,
            val options: List<Choice>,
            val initialSelected: Set<Int>,
            val confirmLabel: String,
            /** 选项行间距（dp），默认 4；需要更疏朗的列表可单独加大。 */
            val itemSpacing: Int = 4,
            /** 顶部状态行（如 Playwright 主包是否已安装）；未安装时点击下载图标触发安装。 */
            val status: FormStatus? = null,
        ) : DialogState

    /** 浏览器配置项：id 即浏览器 id，installed 决定单选是否可用与按钮显示安装/卸载。 */
    data class BrowserOption(
        val id: String,
        val label: String,
        val installed: Boolean,
    )

    /** 浏览器自动化配置：单选已安装浏览器 + 行内安装/卸载 + 设备名称下拉。 */
    data class BrowserConfig
        @JvmOverloads
        constructor(
            val title: String,
            val message: String? = null,
            val options: List<BrowserOption>,
            val initialSelected: String?,
            val devices: List<String>,
            val initialDevice: String,
            val confirmLabel: String,
            /** 顶部状态行（Playwright 主包是否已安装）；未安装时点击下载图标触发安装。 */
            val status: FormStatus? = null,
        ) : DialogState

    /** Git 变更条目：id=路径；status 为 marker 字母；kind 由所属分组决定，用于 diff 与舍弃分组。 */
    data class ChangeEntry(
        val id: String,
        val status: Char,
        val kind: GitChangeKind,
    )

    /** Git 变更情况：可勾选带状态文件树 + 提交/舍弃模式 + 提交消息；id 即文件路径。 */
    data class ChangeSet
        @JvmOverloads
        constructor(
            val title: String,
            val entries: List<ChangeEntry>,
            val initialSelected: Set<String> = emptySet(),
            val initialMode: ChangeSetMode = ChangeSetMode.COMMIT,
            val textHint: String,
            val initialText: String = "",
        ) : DialogState

    /** 菜单项：稳定 key + 展示文案。菜单区分一律走 key，避免按下标运算。 */
    data class MenuItem(
        val key: String,
        val label: String,
    )

    /**
     * 表单字段：label + 初始值；password 掩码，multiline 多行，readOnly 禁用编辑（如固定主机），
     * options 非空时可下拉选择；selectOnly 时下拉框只能从列表选择、禁止手动输入。
     */
    data class Field
        @JvmOverloads
        constructor(
            val label: String,
            val initial: String = "",
            val password: Boolean = false,
            val multiline: Boolean = false,
            val options: List<String> = emptyList(),
            val readOnly: Boolean = false,
            val selectOnly: Boolean = false,
        )

    /** 表单字段下方的操作按钮；fieldIndex 指向所属字段，点击时经 [cn.qqtheme.pocketenv.shared.state.DialogEvent.FormActionPressed] 回传当前全部字段值。 */
    data class FormAction(
        val fieldIndex: Int,
        val label: String,
    )

    /** 多字段表单（Git 署名、数据库账号、SSH 公钥/密码等）。 */
    data class Form
        @JvmOverloads
        constructor(
            val title: String,
            val message: String? = null,
            val fields: List<Field>,
            val confirmLabel: String,
            val error: String? = null,
            /** 字段下方的操作按钮（如获取模型列表）。 */
            val actions: List<FormAction> = emptyList(),
            /** 表单顶部的状态行（如 FFmpeg 是否已安装）；未安装时点击下载图标触发安装。 */
            val status: FormStatus? = null,
        ) : DialogState

    /** 表单顶部状态行：label 展示名称，installed 决定显示勾还是下载图标，描述文案由调用方提供。 */
    data class FormStatus(
        val label: String,
        val installed: Boolean,
        val installedDescription: String,
        val downloadDescription: String,
    )

    data class Output
        @JvmOverloads
        constructor(
            val title: String,
            val text: String,
            val monospace: Boolean = false,
            /** 执行中时禁止关闭，避免用户以为任务已结束。 */
            val busy: Boolean = false,
            /** 执行中提供危险色「终止」按钮（发送 SIGINT 中断命令）。 */
            val stoppable: Boolean = false,
            /** 差异文本：按行着色（文件头/`@@`/增删），而非按 ANSI 解析。 */
            val diff: Boolean = false,
            /** 非空时弹窗展示「打开」按钮：携带要拉起的文件 URI（如导出归档的 content://）。 */
            val openUri: String? = null,
        ) : DialogState

    /** 同意弹窗的单份文档：id 供事件识别，label 用于勾选行，url 为官网文档页面地址。 */
    data class ConsentItem(
        val id: String,
        val label: String,
        val url: String,
    )

    /**
     * 首次启动同意弹窗：两份文档全文内联、默认不勾选、拒绝不强制退出。
     * 底部「同意并继续」仅在所有 checkbox 都勾选后才可点击；「暂不使用」是用户主动退出。
     */
    data class Consent
        constructor(
            val title: String,
            val message: String,
            val items: List<ConsentItem>,
            val confirmLabel: String,
            val dismissLabel: String,
        ) : DialogState

    /**
     * 凭据列表弹窗：专门用于 Git HTTPS 凭据管理。
     * - 顶部显示说明文案
     * - 中间列表：每行显示凭据信息，右侧固定「编辑」「删除」两个按钮，行本身不可点击
     * - 底部固定「新增凭据」主按钮
     * - 点击编辑/删除/新增后弹窗保持打开（不自动关闭）
     *
     * 设计模式备注：此为「列表+行内操作+底部新增」的通用交互模式。
     * 若后续有 SSH 公钥列表、数据库账号列表等类似需求，可考虑抽象为通用的
     * `ListWithActions<T>`（含 items、itemActions、footerAction），由单一渲染器复用。
     * 当前仅用于 Git 凭据，暂不强制重构，记录于此供后续参考。
     */
    data class CredentialsList(
        val title: String,
        val message: String,
        val items: List<CredentialItem>,
        val addLabel: String,
        val editLabel: String,
        val deleteLabel: String,
        /** 空列表提示；由调用方提供，避免共享渲染器引用具体功能的字符串资源。 */
        val emptyLabel: String,
    ) : DialogState

    data class CredentialItem(
        val key: String,
        val display: String,
    )

    /**
     * 提交历史列表：整行可点击，右侧箭头提示可查看详情。
     * - 主文案为提交说明，副文案为「短 hash · 日期 · 作者」
     * - 点击经 [cn.qqtheme.pocketenv.shared.state.DialogEvent.GitLogItemClicked] 回传 hash
     * - [undoLabel] 由调用方提供（避免共享渲染器引用具体功能的字符串资源）；
     *   仅 [GitLogItem.undoable] 的条目（顶行未推送提交）在行内显示该撤销入口
     */
    data class GitLogList(
        val title: String,
        val items: List<GitLogItem>,
        val emptyLabel: String,
        val undoLabel: String = "",
    ) : DialogState

    /** 未持久化的本地备份列表：逐文件展示元数据并提供「持久保存」「删除备份」操作。 */
    data class LocalBackups(
        val title: String,
        val message: String,
        val items: List<LocalBackupItem>,
        val saveLabel: String,
        val deleteLabel: String,
        val dismissLabel: String? = null,
    ) : DialogState

    data class LocalBackupItem(
        val id: String,
        val name: String,
        val category: String,
        val hash: String,
        val time: String,
        val size: String,
    )

    data class GitLogItem(
        val hash: String,
        val subject: String,
        val meta: String,
        /** 分支泳道结构（Canvas 绘线）；图线独占行 [hash] 为空。 */
        val graph: String = "",
        /** 指向该提交的分支/标签装饰（如 `HEAD -> main`、`tag: v1.0`），以小标签展示。 */
        val refs: List<String> = emptyList(),
        /** 未推送的顶行提交为 true：行内显示危险色撤销入口。 */
        val undoable: Boolean = false,
    )

    /** 进入设置页时检测到的待恢复副本：展示文件名、校验值、大小与修改时间，支持重新恢复或删除。 */
    data class RestoreCopies(
        val title: String,
        val message: String,
        val items: List<RestoreCopyItem>,
        val restoreLabel: String,
        val deleteLabel: String,
        val dismissLabel: String,
    ) : DialogState

    /** 单个待恢复副本的展示文案；[sha256] 为空表示未提供校验值。 */
    data class RestoreCopyItem(
        val name: String,
        val sha256: String,
        val size: String,
        val modifiedAt: String,
    )

    /** 公共备份目录中的可选恢复列表：单选一个备份后确认恢复；[pickerLabel] 非空时首项为系统文件选择器兜底。 */
    data class RestoreBackups(
        val title: String,
        val items: List<RestoreBackupItem>,
        val confirmLabel: String,
        val pickerLabel: String? = null,
    ) : DialogState

    /** 单个公共备份的展示文案：文件名、hash、时间、大小。 */
    data class RestoreBackupItem(
        val name: String,
        val hash: String,
        val time: String,
        val size: String,
    )
}

/** [ChangeSet] 的动作模式：提交（带提交消息）或舍弃（丢弃未提交更改）。 */
enum class ChangeSetMode { COMMIT, DISCARD }
