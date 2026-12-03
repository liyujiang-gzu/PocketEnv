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
