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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import cn.qqtheme.pocketenv.R

/**
 * 输入框尾部清空图标（❌）：仅 [value] 非空时显示，点击清空输入。
 *
 * <p>供所有自由文本输入框复用（弹窗 Input/Checklist/Form 与安装页自定义源），
 * 行为与 Git 抽屉搜索框的清除按钮一致；可编辑下拉框（带下拉箭头）不叠加本图标。
 */
@Composable
fun ClearInputIcon(
    value: String,
    onClear: () -> Unit,
) {
    if (value.isNotEmpty()) {
        IconButton(onClick = onClear) {
            Icon(
                Icons.Default.Clear,
                contentDescription = stringResource(R.string.dialog_clear_input),
            )
        }
    }
}
