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
package dev.ubox.pocketenv.ui.compose.license

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 一个第三方组件的许可元数据（对应 licenses.json 里的一个对象）。 */
data class LicenseComponent(
    val name: String,
    val version: String?,
    val license: String,
    val homepage: String?,
    val licenseFile: String?,
)

/** 许可列表的可观察状态。 */
class ThirdPartyUiState {
    var components by mutableStateOf<List<LicenseComponent>>(emptyList())
    var loadError by mutableStateOf<String?>(null)
}
