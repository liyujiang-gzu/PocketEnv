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
package cn.qqtheme.pocketenv.shared.ui.components

/**
 * Snackbar 停留时长：Material 3 只有 Short/Long，没有 Medium，
 * 故默认时长（8s）由 [SnackbarCollector] 以 Indefinite + 定时关闭实现。
 */
object SnackbarDurations {
    /** 默认停留时长（medium）。 */
    const val MEDIUM_MS: Long = 8000L

    /** 需要用户阅读的提示（错误、安装结果等）。 */
    const val LONG_MS: Long = 10000L
}
