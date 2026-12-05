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

package dev.ubox.pocketenv.ui.compose.project

import androidx.activity.compose.setContent
import dev.ubox.pocketenv.activity.ProjectActivity
import dev.ubox.pocketenv.ui.compose.theme.PocketEnvTheme

/** Java Activity 的 Compose 入口：统一挂载主题与项目台。 */
fun ProjectActivity.showProjectHubCompose(
    state: ProjectUiState,
    callbacks: ProjectHubCallbacks,
) {
  setContent {
    PocketEnvTheme {
      ProjectHubScreen(state = state, callbacks = callbacks)
    }
  }
}

/** 首次安装流程的 Compose 入口。 */
fun ProjectActivity.showInstallCompose(
    state: InstallUiState,
    callbacks: InstallCallbacks,
) {
  setContent {
    PocketEnvTheme {
      InstallScreen(state = state, callbacks = callbacks)
    }
  }
}
