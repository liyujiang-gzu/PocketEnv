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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 第三方许可列表的 ViewModel：持有不可变 UI 状态，跨配置变更存活。
 *
 * 清单是随包 assets、读取开销小，构造时同步加载一次（与迁移前一致，避免空态闪现）。
 * 后续若接入异步数据源，在 viewModelScope 内更新 [_uiState] 即可，界面无需改动。
 */
class ThirdPartyViewModel(
    section: LicenseSource,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ThirdPartyUiState())
    val uiState: StateFlow<ThirdPartyUiState> = _uiState.asStateFlow()

    init {
        _uiState.value = ThirdPartyUiState(components = section.components(), loadError = section.loadError())
    }
}
