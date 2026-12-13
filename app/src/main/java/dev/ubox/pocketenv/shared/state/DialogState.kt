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
package dev.ubox.pocketenv.shared.state

import java.lang.Runnable
import java.util.function.BiConsumer
import java.util.function.Consumer
import java.util.function.IntConsumer

/**
 * 全应用统一弹窗模型：纯数据，不携带任何回调（单向数据流）。
 *
 * <p>弹窗是 UI 状态的一部分，由 ViewModel 的 `StateFlow<UiState>` 暴露；用户动作经
 * [dev.ubox.pocketenv.shared.state.DialogEvent] 回传 ViewModel，由 ViewModel 路由副作用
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
    ) : DialogState {
        /**
         * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent] 处理确认/取消。
         */
        @Deprecated("使用纯数据构造函数，副作用经 DialogEvent 处理", ReplaceWith("Confirm(title, message, confirmLabel, danger, dismissLabel)"))
        @JvmOverloads
        constructor(
            title: String,
            message: String,
            confirmLabel: String,
            danger: Boolean,
            dismissLabel: String?,
            onDismiss: Runnable,
            onConfirm: Runnable,
        ) : this(title, message, confirmLabel, danger, dismissLabel)
    }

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
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.InputSubmitted] 处理提交。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.InputSubmitted 处理", ReplaceWith("Input(title, hint, initial, confirmLabel, error, label)"))
            @JvmOverloads
            constructor(
                title: String,
                hint: String,
                initial: String,
                confirmLabel: String,
                error: String?,
                onDismiss: Runnable,
                onConfirm: Consumer<String>,
                label: String,
            ) : this(title, hint, initial, confirmLabel, error, label)
        }

    data class Choose
        @JvmOverloads
        constructor(
            val title: String,
            val options: List<String>,
            val selected: Int = 0,
            val confirmLabel: String? = null,
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.Picked] 处理选择。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.Picked 处理", ReplaceWith("Choose(title, options, selected, confirmLabel)"))
            @JvmOverloads
            constructor(
                title: String,
                options: List<String>,
                selected: Int,
                confirmLabel: String?,
                onDismiss: Runnable,
                onPick: IntConsumer,
            ) : this(title, options, selected, confirmLabel)
        }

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
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.MultiSelectConfirmed] 处理确认。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.MultiSelectConfirmed 处理", ReplaceWith("MultiSelect(title, message, options, initialSelected, confirmLabel)"))
            @JvmOverloads
            constructor(
                title: String,
                message: String?,
                options: List<Choice>,
                initialSelected: Set<Int>,
                confirmLabel: String,
                onDismiss: Runnable,
                onConfirm: Consumer<Set<Int>>,
            ) : this(title, message, options, initialSelected, confirmLabel)
        }

    /** 多选 + 单行文本（Git 提交：勾选文件 + 提交说明）。 */
    data class Checklist
        @JvmOverloads
        constructor(
            val title: String,
            val options: List<String>,
            val initialSelected: Set<Int>,
            val textHint: String,
            val initialText: String = "",
            val confirmLabel: String,
            val error: String? = null,
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.ChecklistConfirmed] 处理确认。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.ChecklistConfirmed 处理", ReplaceWith("Checklist(title, options, initialSelected, textHint, initialText, confirmLabel, error)"))
            @JvmOverloads
            constructor(
                title: String,
                options: List<String>,
                initialSelected: Set<Int>,
                textHint: String,
                initialText: String,
                confirmLabel: String,
                error: String?,
                onDismiss: Runnable,
                onConfirm: BiConsumer<List<String>, String>,
            ) : this(title, options, initialSelected, textHint, initialText, confirmLabel, error)
        }

    /** 菜单项：稳定 key + 展示文案。菜单区分一律走 key，避免按下标运算。 */
    data class MenuItem(
        val key: String,
        val label: String,
    )

    data class Menu
        @JvmOverloads
        constructor(
            val title: String,
            val items: List<MenuItem>,
            val message: String,
            /** 破坏性操作条目 key；该条目用错误色并加分隔线，null 表示没有。 */
            val dangerKey: String?,
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.MenuSelected] 处理选择。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.MenuSelected 处理", ReplaceWith("Menu(title, items, message, dangerKey)"))
            constructor(
                title: String,
                items: List<MenuItem>,
                onDismiss: Runnable,
                onSelect: Consumer<String>,
                message: String = "",
                dangerKey: String? = null,
            ) : this(title, items, message, dangerKey)
        }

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

    /** 表单字段下方的操作按钮；fieldIndex 指向所属字段，点击时经 [dev.ubox.pocketenv.shared.state.DialogEvent.FormActionPressed] 回传当前全部字段值。 */
    data class FormAction(
        val fieldIndex: Int,
        val label: String,
    ) {
        /**
         * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.FormActionPressed] 处理点击。
         */
        @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.FormActionPressed 处理", ReplaceWith("FormAction(fieldIndex, label)"))
        @JvmOverloads
        constructor(
            fieldIndex: Int,
            label: String,
            onClick: java.util.function.Consumer<List<String>>,
        ) : this(fieldIndex, label)
    }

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
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.FormConfirmed] 处理确认。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.FormConfirmed 处理", ReplaceWith("Form(title, message, fields, confirmLabel, error, actions)"))
            @JvmOverloads
            constructor(
                title: String,
                message: String?,
                fields: List<Field>,
                confirmLabel: String,
                error: String?,
                onDismiss: Runnable,
                onConfirm: Consumer<List<String>>,
                actions: List<FormAction> = emptyList(),
            ) : this(title, message, fields, confirmLabel, error, actions)
        }

    data class Output
        @JvmOverloads
        constructor(
            val title: String,
            val text: String,
            val monospace: Boolean = false,
            /** 执行中时禁止关闭，避免用户以为任务已结束。 */
            val busy: Boolean = false,
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数。
             */
            @Deprecated("使用纯数据构造函数", ReplaceWith("Output(title, text, monospace, busy)"))
            @JvmOverloads
            constructor(
                title: String,
                text: String,
                monospace: Boolean,
                busy: Boolean,
                onDismiss: Runnable,
            ) : this(title, text, monospace, busy)
        }

    /** 同意弹窗的单份文档：id 供事件识别，label 用于勾选行，url 为内置 HTML 页面地址。 */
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
        @JvmOverloads
        constructor(
            val title: String,
            val message: String,
            val items: List<ConsentItem>,
            val confirmLabel: String,
            val dismissLabel: String,
        ) : DialogState {
            /**
             * @deprecated 旧签名保留回调兼容；请改用纯数据构造函数并经 [DialogEvent.ConsentConfirmed] 处理确认。
             */
            @Deprecated("使用纯数据构造函数，副作用经 DialogEvent.ConsentConfirmed 处理", ReplaceWith("Consent(title, message, items, confirmLabel, dismissLabel)"))
            @JvmOverloads
            constructor(
                title: String,
                message: String,
                items: List<ConsentItem>,
                confirmLabel: String,
                dismissLabel: String,
                onDismiss: Runnable,
                onConfirm: Consumer<List<String>>,
            ) : this(title, message, items, confirmLabel, dismissLabel)
        }
}
