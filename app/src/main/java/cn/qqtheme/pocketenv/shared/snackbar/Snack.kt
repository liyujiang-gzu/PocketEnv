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
package cn.qqtheme.pocketenv.shared.snackbar

/**
 * 一条待展示的瞬时消息；可选携带 [actionLabel] 与 [onAction]，点击按钮时执行 [onAction]。
 * 纯状态类型，供 snackbar、ViewModel 与 UI 各层共享，避免底层工具层反向依赖 Compose。
 */
data class Snack
    @JvmOverloads
    constructor(
        val message: String,
        val long: Boolean = false,
        val actionLabel: String? = null,
        val onAction: Runnable? = null,
    )
