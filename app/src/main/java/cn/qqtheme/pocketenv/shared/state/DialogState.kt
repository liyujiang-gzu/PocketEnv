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
import cn.qqtheme.pocketenv.shared.model.GitCommit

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
        ) : DialogState

    /** 多选项：id 供事件识别，label 用于展示。 */
    data class Choice(
        val id: String,
        val label: String,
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
        ) : DialogState

    /** 多选 + 单行文本（Git 提交：勾选文件 + 提交说明）；选项带稳定 id，确认回传 id 而非展示文本。 */
    data class Checklist
        @JvmOverloads
        constructor(
            val title: String,
            val options: List<Choice>,
            val initialSelected: Set<Int>,
            val textHint: String,
            val initialText: String = "",
            val confirmLabel: String,
            val error: String? = null,
        ) : DialogState

    /** Git 变更条目：id=路径；status 为 marker 字母；kind 由所属分组决定，用于 diff 与回退分组。 */
    data class ChangeEntry(
        val id: String,
        val status: Char,
        val kind: GitChangeKind,
    )

    /** Git 变更情况：可勾选带状态文件树 + 提交/回退模式 + 提交消息；id 即文件路径。 */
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

    /** 表单字段：label + 初始值；password 掩码，multiline 多行，options 非空时可下拉选择。 */
    data class Field
        @JvmOverloads
        constructor(
            val label: String,
            val initial: String = "",
            val password: Boolean = false,
            val multiline: Boolean = false,
            val options: List<String> = emptyList(),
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
        ) : DialogState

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
     */
    data class GitLogList(
        val title: String,
        val items: List<GitLogItem>,
        val emptyLabel: String,
    ) : DialogState

    data class GitLogItem(
        val hash: String,
        val subject: String,
        val meta: String,
    )
}

/** [ChangeSet] 的动作模式：提交（带提交消息）或回退（丢弃未提交更改）。 */
enum class ChangeSetMode { COMMIT, DISCARD }

/** 历史列表项：说明为主文案，「短 hash · 日期 · 作者」为副文案，项目台与终端共用同一格式。 */
fun GitCommit.toLogItem(): DialogState.GitLogItem =
    DialogState.GitLogItem(
        hash = shortHash,
        subject = subject,
        meta = "$shortHash · $date · $author",
    )
