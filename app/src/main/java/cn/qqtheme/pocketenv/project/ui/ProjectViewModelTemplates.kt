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
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.model.Templates
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.snackbar.SnackbarType
import java.util.function.Consumer

// 项目台模板：新建菜单、项目名校验弹窗、克隆与模板创建。按域拆自 ProjectViewModel（扩展函数），状态与弹窗基础设施仍在该类。

/** 新建项目菜单：Vue 3 / Android 已实现，其余模板用警告色标注「敬请期待」。 */
fun ProjectViewModel.showNewProjectMenu(
    onNewVue3: () -> Unit,
    onNewAndroid: () -> Unit = {},
) {
    val templates =
        listOf(
            DialogState.MenuItem("vue", app.getString(R.string.project_template_vue)),
            DialogState.MenuItem("android", app.getString(R.string.project_template_android)),
            DialogState.MenuItem("springboot", app.getString(R.string.project_template_springboot)),
            DialogState.MenuItem("uniappx", app.getString(R.string.project_template_uniappx)),
            DialogState.MenuItem("goframe", app.getString(R.string.project_template_goframe)),
            DialogState.MenuItem("react", app.getString(R.string.project_template_react)),
            DialogState.MenuItem("php", app.getString(R.string.project_template_php)),
            DialogState.MenuItem("mygo", app.getString(R.string.project_template_mygo)),
            DialogState.MenuItem("kotlin", app.getString(R.string.project_template_kotlin)),
            DialogState.MenuItem("rust", app.getString(R.string.project_template_rust)),
            DialogState.MenuItem("python", app.getString(R.string.project_template_python)),
            DialogState.MenuItem("java", app.getString(R.string.project_template_java)),
            DialogState.MenuItem("cpp", app.getString(R.string.project_template_cpp)),
            DialogState.MenuItem("flutter", app.getString(R.string.project_template_flutter)),
        )
    val actions =
        mapOf(
            "vue" to onNewVue3,
            "android" to onNewAndroid,
        )
    showDialog(
        DialogState.Menu(
            app.getString(R.string.project_new),
            templates,
            "",
            null,
            templates.map { it.key }.filterNot { it in actions }.toSet(),
        ),
    ) { event ->
        if (event is DialogEvent.MenuSelected) {
            clearDialog()
            actions[event.key]?.invoke()
                ?: emitSnack(app.getString(R.string.project_coming_soon))
        }
    }
}

/** 新建 Vue 3 项目名输入：非法名称提示且保留弹窗，合法则关弹窗后创建。 */
fun ProjectViewModel.showNewVue3NameDialog(onCreate: (String) -> Unit) = showProjectNameDialog(R.string.project_new_vue3_title, onCreate)

/** 新建 Android 项目名输入：校验规则与 Vue 3 一致。 */
fun ProjectViewModel.showNewAndroidNameDialog(onCreate: (String) -> Unit) = showProjectNameDialog(R.string.project_new_android_title, onCreate)

/** 项目名输入弹窗共用逻辑：非法名称提示且保留弹窗，合法则关弹窗后创建。 */
private fun ProjectViewModel.showProjectNameDialog(
    titleRes: Int,
    onCreate: (String) -> Unit,
) {
    showDialog(
        DialogState.Input(
            app.getString(titleRes),
            app.getString(R.string.project_name_hint),
            "",
            app.getString(R.string.project_create),
            null,
            app.getString(R.string.project_name_label),
        ),
    ) { event ->
        if (event is DialogEvent.InputSubmitted) {
            val name = event.value.trim()
            if (!Templates.isValidName(name)) {
                emitSnack(app.getString(R.string.project_name_invalid), SnackbarType.WARNING)
                return@showDialog
            }
            clearDialog()
            onCreate(name)
        }
    }
}

/** 克隆仓库到指定工作区目录，完成后刷新列表。 */
fun ProjectViewModel.cloneProject(
    dir: String,
    url: String,
) {
    runCommandDialog(
        app.getString(R.string.project_clone_started),
        { onLine -> repository.clone(dir, url, onLine) },
        Runnable { refreshProjects(workspace) },
    )
}

/** 解压模板创建 Vue 3 项目并 git init，完成后刷新列表。 */
fun ProjectViewModel.createVue3Project(
    name: String,
    rootfs: Rootfs,
) {
    createProject(name) { onLine -> repository.createVue3(rootfs, workspace, name, onLine) }
}

/** 解压模板创建 Android 项目并 git init，完成后刷新列表。 */
fun ProjectViewModel.createAndroidProject(
    name: String,
    rootfs: Rootfs,
) {
    createProject(name) { onLine -> repository.createAndroid(rootfs, workspace, name, onLine) }
}

/** 模板创建共用流程：展示执行弹窗，完成后刷新项目列表。 */
private fun ProjectViewModel.createProject(
    name: String,
    task: (Consumer<String>) -> String,
) {
    runCommandDialog(
        app.getString(R.string.project_create_started, name),
        task,
        Runnable { refreshProjects(workspace) },
    )
}
