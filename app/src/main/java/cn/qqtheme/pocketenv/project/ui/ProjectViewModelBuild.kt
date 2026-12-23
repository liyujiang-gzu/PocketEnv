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
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import java.util.ArrayList

// 项目台构建环境预检：Maven/Gradle 项目运行或发布前确认 JDK 与 wrapper/工具可用。按域拆自 ProjectViewModel。

/**
 * 构建环境预检：缺 JDK 或「无 wrapper 且未装 mvn/gradle」时弹「构建环境未就绪」，
 * 引导去设置页安装；环境就绪或检测失败都直接放行，失败由终端脚本兜底报错。
 */
fun ProjectViewModel.ensureBuildEnv(
    project: Projects.Project,
    onReady: Runnable,
) {
    val dir = projectDir(project)
    val maven = Projects.isMavenType(project.type())
    runTask(
        "build-env-$dir",
        { repository.buildEnvStatus(dir) },
        onDone = { output ->
            val env = Projects.parseBuildEnv(output, maven)
            val missing = ArrayList<String>()
            // 目录已不存在时不做安装引导（missing 保持空，直接放行）：真正原因由终端脚本报告
            if (env.dirExists) {
                if (!env.jdk) missing.add(app.getString(R.string.build_env_jdk))
                if (!env.wrapper && !env.tool) {
                    missing.add(app.getString(if (maven) R.string.tool_maven3_title else R.string.tool_gradle9_title))
                }
            }
            if (missing.isEmpty()) {
                dismissBuildEnvDialog()
                onReady.run()
            } else {
                showBuildEnvMissingDialog(missing)
            }
        },
        onError = { onReady.run() },
    )
}

/** 弹出「构建环境未就绪」：正文列出缺失项，确认后带环境 Tab 打开设置页。 */
internal fun ProjectViewModel.showBuildEnvMissingDialog(missing: List<String>) {
    val dialog =
        DialogState.Confirm(
            app.getString(R.string.build_env_missing_title),
            app.getString(R.string.build_env_missing_message, missing.joinToString("、")),
            app.getString(R.string.build_env_missing_install),
            false,
            app.getString(R.string.dialog_cancel),
        )
    buildEnvDialog = dialog
    showDialog(dialog) { event ->
        if (event is DialogEvent.ConfirmPressed) onOpenBuildInstall?.invoke()
    }
}

/** 关闭「构建环境未就绪」弹窗（仅在仍显示该弹窗时清空）。 */
fun ProjectViewModel.dismissBuildEnvDialog() {
    val current = buildEnvDialog
    if (current != null && ui.dialog == current) clearDialog()
    buildEnvDialog = null
}
