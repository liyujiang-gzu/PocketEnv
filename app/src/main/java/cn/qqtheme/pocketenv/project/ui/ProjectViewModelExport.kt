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

import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType

// 项目台导出：把项目打包到下载目录下的 backups，排除依赖与构建产物。按域拆自 ProjectViewModel。

/**
 * 导出项目：等待弹窗实时展示打包输出，结束后成功提示归档位置（脚本最后一行打印完整路径）。
 *
 * @param zip true 打 zip（需 CLI 常用工具），false 打 tar.gz（基础包自带）
 */
fun ProjectViewModel.exportProject(
    project: Projects.Project,
    zip: Boolean,
) {
    val dir = projectDir(project)
    runCommandDialog(
        app.getString(R.string.project_export_started, project.name()),
        { onLine -> repository.exportProject(dir, zip, onLine) },
        { ok ->
            if (ok) emitSnack(app.getString(R.string.project_export_done, Projects.EXPORT_DIR), SnackbarType.SUCCESS)
        },
    )
}
