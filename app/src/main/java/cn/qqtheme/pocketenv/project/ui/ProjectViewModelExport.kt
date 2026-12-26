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
package cn.qqtheme.pocketenv.project.ui

import androidx.lifecycle.viewModelScope
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

// 项目台导出：把项目打包到公共备份目录，排除依赖与构建产物。按域拆自 ProjectViewModel。

/**
 * 导出项目：等待弹窗实时展示打包输出，结束后把归档发布到公共 Download/backups 并提示结果。
 *
 * <p>guest 的 `/sdcard` 指向应用专属目录，脚本成功仅代表应用内副本已生成；必须再经 MediaStore
 * 写入公共下载目录，文件管理器才能看到归档，且无需「所有文件访问」权限。
 *
 * @param zip true 打 zip（需 CLI 常用工具），false 打 tar.gz（基础包自带）
 */
fun ProjectViewModel.exportProject(
    project: Projects.Project,
    zip: Boolean,
    onOpen: (String) -> Unit = {},
) {
    val dir = projectDir(project)
    val output = AtomicReference<String>()
    runCommandDialog(
        app.getString(R.string.project_export_started, project.name()),
        { onLine -> repository.exportProject(dir, zip, onLine).also(output::set) },
        { ok -> if (ok) publishExportedProject(output.get().orEmpty(), onOpen) },
    )
}

/** 把导出脚本产出的归档从应用专属目录发布到公共 Download/backups，并按结果提示；成功后给输出弹窗补「打开」。 */
private fun ProjectViewModel.publishExportedProject(
    output: String,
    onOpen: (String) -> Unit,
) {
    val paths = Projects.exportsFromOutput(output)
    if (paths.isEmpty()) {
        emitSnack(app.getString(R.string.project_export_failed), SnackbarType.ERROR)
        return
    }
    val bridge = storage
    viewModelScope.launch {
        val outcome = withContext(Dispatchers.IO) { bridge.publishExports(paths) }
        when {
            outcome.exported == 0 -> emitSnack(app.getString(R.string.project_export_failed), SnackbarType.ERROR)
            outcome.failed > 0 ->
                emitSnack(app.getString(R.string.project_export_partial, outcome.failed), SnackbarType.WARNING)
            else -> {
                emitSnack(app.getString(R.string.project_export_done, Projects.EXPORT_DIR), SnackbarType.SUCCESS)
                val uri = outcome.uris.firstOrNull()?.toString() ?: return@launch
                // 给已展示的输出弹窗补「打开」按钮：同标题/输出文本，仅追加 openUri 与点击回调
                val current = ui.dialog
                if (current is DialogState.Output) {
                    showDialog(current.copy(openUri = uri)) { event ->
                        if (event is DialogEvent.OpenPressed) onOpen(uri)
                    }
                }
            }
        }
    }
}
