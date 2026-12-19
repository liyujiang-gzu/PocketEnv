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

/** 新建项目模板菜单：锚定「新建」按钮展示，条目顺序固定，未实现模板用警告色。 */
fun ProjectViewModel.showNewProjectMenu() {
    val items =
        listOf(
            ProjectTemplateKeys.VUE to R.string.project_template_vue,
            ProjectTemplateKeys.ANDROID to R.string.project_template_android,
            "springboot" to R.string.project_template_springboot,
            "uniappx" to R.string.project_template_uniappx,
            "goframe" to R.string.project_template_goframe,
            "react" to R.string.project_template_react,
            "php" to R.string.project_template_php,
            "wails" to R.string.project_template_wails,
            "kotlin" to R.string.project_template_kotlin,
            "rust" to R.string.project_template_rust,
            "python" to R.string.project_template_python,
            "java" to R.string.project_template_java,
            "cpp" to R.string.project_template_cpp,
            "flutter" to R.string.project_template_flutter,
        ).map { (key, title) -> DialogState.MenuItem(key, app.getString(title)) }
    ui.newProjectMenu =
        NewProjectMenu(
            items,
            items.map { it.key }.toSet() - setOf(ProjectTemplateKeys.VUE, ProjectTemplateKeys.ANDROID),
        )
}

/** 关闭新建项目模板菜单。 */
fun ProjectViewModel.dismissNewProjectMenu() {
    ui.newProjectMenu = null
}

/** 选中新建项目模板：关闭菜单后交给已实现模板的入口，其余提示「开发中，敬请期待」。 */
fun ProjectViewModel.selectNewProjectTemplate(
    key: String,
    onNewVue3: () -> Unit,
    onNewAndroid: () -> Unit,
) {
    dismissNewProjectMenu()
    when (key) {
        ProjectTemplateKeys.VUE -> onNewVue3()
        ProjectTemplateKeys.ANDROID -> onNewAndroid()
        else -> emitSnack(app.getString(R.string.project_coming_soon))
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
        { refreshProjects(workspace) },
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
        { refreshProjects(workspace) },
    )
}
