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
package dev.ubox.pocketenv.data

import android.content.Context
import dev.ubox.pocketenv.model.GitOps
import dev.ubox.pocketenv.model.Projects
import dev.ubox.pocketenv.model.Templates
import dev.ubox.pocketenv.model.Toolbox
import dev.ubox.pocketenv.runtime.Rootfs
import dev.ubox.pocketenv.runtime.TemplateImport
import dev.ubox.pocketenv.runtime.UbuntuProcess
import dev.ubox.pocketenv.util.Shell

/**
 * 项目台数据源：封装对 guest（UbuntuProcess 脚本）的访问与项目动作脚本。
 *
 * <p>从 ProjectActivity 抽出的数据访问层，使 Activity/ViewModel 只依赖本接口，
 * 便于测试与后续迁协程。方法当前为同步调用，由调用方在后台线程执行。
 */
class ProjectRepository(
    private val context: Context,
) {
    // ---------------- 查询 ----------------

    /** 扫描工作区下的项目目录。 */
    fun scanProjects(workspace: String?): String = runScript(Projects.listingScript(Projects.resolveWorkspace(workspace)), 20)

    /** 汇总已安装 AI Agent 的检测输出。 */
    fun agentsStatus(): String {
        val script = StringBuilder()
        for (tool in Toolbox.aiAgents()) script.append(tool.statusCheck()).append('\n')
        return runScript(script.toString(), 30)
    }

    /** 检测 git 安装状态的输出。 */
    fun gitInstalledStatus(): String {
        val git = Toolbox.find("git")!!
        return runScript(git.statusCheck(), 15)
    }

    /** git 变更文件清单（porcelain -z）。 */
    fun gitStatus(dir: String): String = runScript(GitOps.statusScript(dir), 30)

    /** 最近提交流水。 */
    fun gitLog(dir: String): String = runScript(GitOps.logScript(dir), 30)

    // ---------------- 动作 ----------------

    /** 在项目目录执行一条 git 命令（拉取/推送等）。 */
    fun git(
        dir: String,
        command: String,
    ): String = runScript("cd " + Shell.quote(dir) + " && " + command, 120)

    /** 只暂存勾选文件并提交。 */
    fun commit(
        dir: String,
        files: List<String>,
        message: String,
    ): String = runScript(GitOps.commitScript(dir, files, message), 120)

    /** 克隆仓库到工作区。 */
    fun clone(
        dir: String,
        url: String,
    ): String = runScript("cd " + Shell.quote(dir) + " && git clone " + Shell.quote(url), 120)

    /** 删除项目目录。 */
    fun deleteProject(dir: String): String = runScript("rm -rf " + Shell.quote(dir), 120)

    /** 构建 debug APK 并拷贝到 /sdcard/Download/，返回 APK 文件名。 */
    fun buildDebugApk(dir: String): String =
        runScript(
            "cd " + Shell.quote(dir) + "\n" +
                "source /etc/profile.d/ubox-android-sdk.sh 2>/dev/null\n" +
                "./gradlew assembleDebug -q &&\n" +
                "APK=\"\$(find . -path '*/build/outputs/apk/debug/*.apk' | head -1)\"\n" +
                "[ -n \"\$APK\" ] || { echo '构建失败：未找到 APK'; exit 1; }\n" +
                "cp \"\$APK\" /sdcard/Download/ && echo '已拷贝到 /sdcard/Download/' &&\n" +
                "basename \"\$APK\"",
            600,
        )

    /** 检测 release 签名配置。 */
    fun checkReleaseSigning(dir: String): String = runScript(Projects.releaseSigningCheckScript(dir), 30)

    /** 构建 release APK 并拷贝到 /sdcard/Download/。 */
    fun buildReleaseApk(dir: String): String = runScript(Projects.releaseBuildScript(dir), 600)

    /** 解压 Vue 3 模板到 guest 暂存区，再搬进工作区并 git init。 */
    fun createVue3(
        rootfs: Rootfs,
        workspace: String?,
        name: String,
    ): String {
        val workspaceDir = Projects.resolveWorkspace(workspace)
        val token = "t" + System.nanoTime()
        val staging = TemplateImport.extract(context, rootfs, Templates.VUE3_ASSET, token, name)
        return runScript(Templates.createScript(workspaceDir, name, staging), 60)
    }

    /** 在 guest 中执行脚本并返回输出。 */
    fun runScript(
        command: String,
        timeoutMs: Int,
    ): String = UbuntuProcess.runScript(context, command, UbuntuProcess.timeoutMs(timeoutMs.toLong()))
}
