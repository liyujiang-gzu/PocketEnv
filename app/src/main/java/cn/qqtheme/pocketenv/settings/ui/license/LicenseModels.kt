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
package cn.qqtheme.pocketenv.settings.ui.license

/** 一个第三方组件的许可元数据（对应 licenses.json 里的一个对象）。 */
data class LicenseComponent(
    val name: String,
    val version: String?,
    val license: String,
    val homepage: String?,
    val licenseFile: String?,
    /** GPL 等要求随分发提供对应源码时的源码链接；null 表示无。 */
    val sourceUrl: String? = null,
)

/** 许可列表的不可变 UI 状态；由 ThirdPartyViewModel 通过 StateFlow 暴露。 */
data class ThirdPartyUiState(
    val components: List<LicenseComponent> = emptyList(),
    val loadError: String? = null,
)
