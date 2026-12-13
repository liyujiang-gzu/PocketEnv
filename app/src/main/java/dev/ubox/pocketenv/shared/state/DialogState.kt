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

import java.util.function.BiConsumer
import java.util.function.Consumer
import java.util.function.IntConsumer

/**
 * 全应用统一弹窗模型。回调使用 Java 函数式接口，便于 Java Activity 构造。
 * 关闭动作由调用方负责把 state.dialog 置空。
 */
sealed interface DialogState {
    val onDismiss: Runnable

    data class Confirm(
        val title: String,
        val message: String,
        val confirmLabel: String,
        val danger: Boolean = false,
        val dismissLabel: String? = null,
        override val onDismiss: Runnable,
        val onConfirm: Runnable,
    ) : DialogState

    data class Input
        @JvmOverloads
        constructor(
            val title: String,
            val hint: String,
            val initial: String = "",
            val confirmLabel: String,
            val error: String? = null,
            override val onDismiss: Runnable,
            val onConfirm: Consumer<String>,
            /** 输入框字段名（label），须为简洁字段名而非弹窗标题。 */
            val label: String,
        ) : DialogState

    data class Choose(
        val title: String,
        val options: List<String>,
        val selected: Int = 0,
        val confirmLabel: String? = null,
        override val onDismiss: Runnable,
        val onPick: IntConsumer,
    ) : DialogState

    /** 多选项：id 供回调识别，label 用于展示。 */
    data class Choice(
        val id: String,
        val label: String,
    )

    /** 纯多选（MCP 连接器选择要注册的智能体）。 */
    data class MultiSelect(
        val title: String,
        val message: String? = null,
        val options: List<Choice>,
        val initialSelected: Set<Int>,
        val confirmLabel: String,
        override val onDismiss: Runnable,
        val onConfirm: Consumer<List<String>>,
    ) : DialogState

    /** 多选 + 单行文本（Git 提交：勾选文件 + 提交说明）。 */
    data class Checklist(
        val title: String,
        val options: List<String>,
        val initialSelected: Set<Int>,
        val textHint: String,
        val initialText: String = "",
        val confirmLabel: String,
        val error: String? = null,
        override val onDismiss: Runnable,
        val onConfirm: BiConsumer<List<String>, String>,
    ) : DialogState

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
            override val onDismiss: Runnable,
            val onSelect: Consumer<String>,
            val message: String? = null,
            /** 破坏性操作条目 key；该条目用错误色并加分隔线，null 表示没有。 */
            val dangerKey: String? = null,
        ) : DialogState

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

    /** 表单字段下方的操作按钮；fieldIndex 指向所属字段，点击时回传当前全部字段值。 */
    data class FormAction(
        val fieldIndex: Int,
        val label: String,
        val onClick: Consumer<List<String>>,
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
            override val onDismiss: Runnable,
            val onConfirm: Consumer<List<String>>,
            /** 字段下方的操作按钮（如获取模型列表）。 */
            val actions: List<FormAction> = emptyList(),
        ) : DialogState

    data class Output(
        val title: String,
        val text: String,
        val monospace: Boolean = false,
        /** 执行中时禁止关闭，避免用户以为任务已结束。 */
        val busy: Boolean = false,
        override val onDismiss: Runnable,
    ) : DialogState

    /** 同意弹窗的单份文档：id 供回调识别，label 用于勾选行，url 为内置 HTML 页面地址。 */
    data class ConsentItem(
        val id: String,
        val label: String,
        val url: String,
    )

    /**
     * 首次启动同意弹窗：两份文档全文内联、默认不勾选、拒绝不强制退出。
     * 底部「同意并继续」仅在所有 checkbox 都勾选后才可点击；「暂不使用」是用户主动退出。
     */
    data class Consent(
        val title: String,
        val message: String,
        val items: List<ConsentItem>,
        val confirmLabel: String,
        val dismissLabel: String,
        override val onDismiss: Runnable,
        val onConfirm: Consumer<List<String>>,
    ) : DialogState
}
