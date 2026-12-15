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
package cn.qqtheme.pocketenv.project.repository

import android.content.Context
import cn.qqtheme.pocketenv.api.GitApi
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.runtime.container.TemplateImport
import cn.qqtheme.pocketenv.runtime.container.UbuntuProcess
import cn.qqtheme.pocketenv.shared.model.GitOps
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Templates
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.statusCheck
import cn.qqtheme.pocketenv.shared.util.Shell
import java.util.function.Consumer

/**
 * 项目台数据源：封装对 guest（UbuntuProcess 脚本）的访问与项目动作脚本。
 *
 * <p>从 ProjectController 抽出的数据访问层，使 Controller/ViewModel 只依赖本接口，
 * 便于测试与后续迁协程。方法当前为同步调用，由调用方在后台线程执行。
 */
open class ProjectRepository(
    private val context: Context,
) : GitApi {
    // ---------------- 查询 ----------------

    /** 扫描工作区下的项目目录。 */
    open fun scanProjects(workspace: String?): String = runScript(Projects.listingScript(Projects.resolveWorkspace(workspace)), 20)

    /** 汇总已安装 AI Agent 的检测输出。 */
    open fun agentsStatus(): String {
        val script = StringBuilder()
        for (tool in Toolbox.aiAgents()) script.append(tool.statusCheck()).append('\n')
        return runScript(script.toString(), 30)
    }

    /** 检测 git 安装状态的输出。 */
    override fun gitInstalledStatus(): String {
        val git = Toolbox.find("git")!!
        return runScript(git.statusCheck(), 15)
    }

    /** git 变更文件清单（porcelain -z）。 */
    override fun gitStatus(dir: String): String = runScript(GitOps.statusScript(dir), 30)

    /** 最近提交流水。 */
    override fun gitLog(dir: String): String = runScript(GitOps.logScript(dir), 30)

    /** 仓库根目录（guest 绝对路径）。 */
    override fun gitTopLevel(dir: String): String = runScript(GitOps.topLevelScript(dir), 15)

    /** 受版本管理文件清单（`git ls-files -z` 原样输出）。 */
    override fun gitListFiles(dir: String): String = runScript(GitOps.listFilesScript(dir), 30)

    /** 内容搜索（`git grep -n -F -z` 原样输出）。 */
    override fun gitGrep(
        dir: String,
        keyword: String,
    ): String = runScript(GitOps.grepScript(dir, keyword), 30)

    // ---------------- 动作 ----------------

    /** 拉取远端更新到当前分支。 */
    override fun gitPull(
        dir: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git pull", 120, onLine)

    /** 推送本地提交到远端。 */
    override fun gitPush(
        dir: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git push", 120, onLine)

    /** 只暂存勾选文件并提交。 */
    override fun commit(
        dir: String,
        files: List<String>,
        message: String,
        onLine: Consumer<String>?,
    ): String = runScript(GitOps.commitScript(dir, files, message), 120, onLine)

    /** 在项目目录初始化 Git 仓库。 */
    override fun gitInit(
        dir: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git init", 30, onLine)

    /** 克隆仓库到工作区。 */
    override fun clone(
        dir: String,
        url: String,
        onLine: Consumer<String>?,
    ): String = runScript("cd " + Shell.quote(dir) + " && git clone " + Shell.quote(url), 120, onLine)

    /** 删除项目目录。 */
    open fun deleteProject(
        dir: String,
        onLine: Consumer<String>? = null,
    ): String = runScript("rm -rf " + Shell.quote(dir), 120, onLine)

    /** 构建 debug APK 并拷贝到 /sdcard/Download/，返回 APK 文件名。 */
    open fun buildDebugApk(
        dir: String,
        onLine: Consumer<String>? = null,
    ): String = runScript(Projects.debugBuildScript(dir), 600, onLine)

    /** 检测 release 签名配置。 */
    open fun checkReleaseSigning(dir: String): String = runScript(Projects.releaseSigningCheckScript(dir), 30)

    /** 返回 Download 中已存在的 release APK 文件名；不存在则为空串。 */
    open fun existingReleaseApk(dir: String): String = runScript(Projects.existingReleaseApkScript(dir), 30)

    /** 构建 release APK 并拷贝到 /sdcard/Download/。 */
    open fun buildReleaseApk(
        dir: String,
        onLine: Consumer<String>? = null,
    ): String = runScript(Projects.releaseBuildScript(dir), 600, onLine)

    /** 安装依赖并启动 Vite 开发服务器（常驻，直到收到 SIGINT 或被终止）。 */
    open fun runViteDev(
        dir: String,
        onLine: Consumer<String>? = null,
    ): String = runScript(Projects.viteDevScript(dir), Int.MAX_VALUE, onLine)

    /** 执行 npm run build 生成 Vue3/Vite 发布产物（dist）。 */
    open fun buildViteRelease(
        dir: String,
        onLine: Consumer<String>? = null,
    ): String = runScript(Projects.viteBuildScript(dir), 600, onLine)

    /** 解压 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
    open fun createVue3(
        rootfs: Rootfs,
        workspace: String?,
        name: String,
        onLine: Consumer<String>? = null,
    ): String = createFromTemplate(Templates.VUE3_ASSET, rootfs, workspace, name, onLine)

    /** 解压 Android 模板到 guest 暂存区，再搬进工作区并 git init。 */
    open fun createAndroid(
        rootfs: Rootfs,
        workspace: String?,
        name: String,
        onLine: Consumer<String>? = null,
    ): String = createFromTemplate(Templates.ANDROID_ASSET, rootfs, workspace, name, onLine)

    /** 模板创建共用流程：宿主解压改名 → 脚本搬进工作区并 git init。 */
    private fun createFromTemplate(
        asset: String,
        rootfs: Rootfs,
        workspace: String?,
        name: String,
        onLine: Consumer<String>?,
    ): String {
        val workspaceDir = Projects.resolveWorkspace(workspace)
        val token = "t" + System.nanoTime()
        val staging = TemplateImport.extract(context, rootfs, asset, token, name)
        return runScript(Templates.createScript(workspaceDir, name, staging), 60, onLine)
    }

    /** 在 guest 中执行脚本并返回输出；[onLine] 非空时改为流式执行并逐行回调。 */
    open fun runScript(
        command: String,
        timeoutMs: Int,
        onLine: Consumer<String>? = null,
    ): String {
        val timeout = UbuntuProcess.timeoutMs(timeoutMs.toLong())
        return if (onLine == null) {
            UbuntuProcess.runScript(context, command, timeout)
        } else {
            UbuntuProcess.runScriptStreaming(context, command, timeout, onLine)
        }
    }
}
