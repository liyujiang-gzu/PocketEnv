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
package cn.qqtheme.pocketenv.shared.model

import java.util.Locale
import java.util.regex.Pattern

/**
 * 「新建项目」的纯逻辑：模板定位、项目名称校验、创建脚本与模板内 package.json 改名。
 *
 * <p>纯函数，无 Android 依赖，可单元测试。模板 zip 打进 APK assets，由调用方在宿主侧
 * 解压到 guest 可见的 staging 目录后，再执行本类生成的脚本把内容搬进工作区并 git init。
 */
class Templates private constructor() {
    companion object {
        /** Vue 3 模板在 assets 下的相对路径。 */
        @JvmField
        val VUE3_ASSET = "template/hello-vue3.zip"

        /** 模板 package.json 里写死的项目名，创建时替换为用户输入。 */
        @JvmField
        val VUE3_PLACEHOLDER_NAME = "hello-vue3"

        /** Android 模板在 assets 下的相对路径。 */
        @JvmField
        val ANDROID_ASSET = "template/hello-android.zip"

        /** Android 模板里写死的项目名（settings.gradle.kts 的 rootProject.name 与 README 标题）。 */
        @JvmField
        val ANDROID_PLACEHOLDER_NAME = "hello-android"

        /** Android 模板里写死的包名（namespace / applicationId / 源码目录）。 */
        @JvmField
        val ANDROID_PLACEHOLDER_PACKAGE = "com.example.hello"

        /** 包名中不合法标识符字符。 */
        private val PACKAGE_INVALID = Pattern.compile("[^a-z0-9]")

        /** 合法项目名：字母/数字开头，只含字母数字与 . _ -。 */
        private val NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]*$")

        /** HyperFrames 可执行文件名（全局 npm 工具，设置页「超帧视频渲染」安装）。 */
        const val HYPERFRAMES_BIN = "hyperframes"

        /** HyperFrames 新建项目的默认目录名。 */
        const val HYPERFRAMES_DEFAULT_NAME = "hello-video"

        /** 项目名称是否合法（用作目录名，兼作 shellQuote 之外的显式防呆）。 */
        @JvmStatic
        fun isValidName(name: String?): Boolean = name != null && NAME.matcher(name).matches()

        /**
         * 生成把 staging 内容搬进工作区的 guest 脚本：建目标目录、拷入 staging 全部内容
         * （含隐藏文件）、删 staging、进目录 {@code git init}。不自动首次提交。
         */
        @JvmStatic
        fun createScript(
            workspaceDir: String,
            name: String,
            stagingGuestDir: String,
        ): String {
            val target = Shell.quote(workspaceDir + "/" + name)
            val staging = Shell.quote(stagingGuestDir)
            // 目标目录已存在则报错退出（防覆盖），并清掉暂存目录，避免残留
            val failIfExists =
                "[ -e " +
                    target +
                    " ] && { echo " +
                    Shell.quote("创建失败：目标目录已存在 " + workspaceDir + "/" + name) +
                    "; rm -rf " +
                    staging +
                    "; exit 1; }; "
            return failIfExists +
                "mkdir -p " +
                target +
                " && cp -a " +
                Shell.quote(stagingGuestDir + "/.") +
                " " +
                Shell.quote(workspaceDir + "/" + name + "/") +
                " && rm -rf " +
                staging +
                " && cd " +
                target +
                " && git init"
        }

        /**
         * 生成 HyperFrames 项目创建脚本：在工作区执行 `hyperframes init <name>`。
         * 目标目录已存在则报错退出（防覆盖）。
         */
        @JvmStatic
        fun hyperframesInitScript(
            workspaceDir: String,
            name: String,
        ): String {
            val target = Shell.quote(workspaceDir + "/" + name)
            val workspace = Shell.quote(workspaceDir)
            val failIfExists =
                "[ -e " +
                    target +
                    " ] && { echo " +
                    Shell.quote("创建失败：目标目录已存在 " + workspaceDir + "/" + name) +
                    "; exit 1; };\n"
            return failIfExists +
                "mkdir -p " +
                workspace +
                " && cd " +
                workspace +
                " && " +
                HYPERFRAMES_BIN +
                " init " +
                Shell.quote(name)
        }

        /**
         * 由项目名生成 Android 包名：`com.example.<小写字母数字>`。
         *
         * <p>项目名允许 `.` `_` `-`，但不是合法的 Java 标识符，故只保留字母数字并转小写；
         * 为空或数字开头时补 `app` 前缀，保证包名合法。
         */
        @JvmStatic
        fun androidPackageName(projectName: String): String {
            val segment = PACKAGE_INVALID.matcher(projectName.lowercase(Locale.ROOT)).replaceAll("")
            val fixed = if (segment.isEmpty() || Character.isDigit(segment[0])) "app$segment" else segment
            return ANDROID_PLACEHOLDER_PACKAGE.substringBeforeLast('.') + "." + fixed
        }

        /** Android 模板条目在生成项目中的新路径：源码目录随包名迁移，其余原样。 */
        @JvmStatic
        fun androidEntryPath(
            entryName: String,
            packageName: String,
        ): String {
            val from = "/" + ANDROID_PLACEHOLDER_PACKAGE.replace('.', '/')
            val to = "/" + packageName.replace('.', '/')
            return entryName.replace(from, to)
        }

        /** 把 Android 模板文本里的占位包名与项目名替换为实际值。 */
        @JvmStatic
        fun androidContentWithName(
            text: String,
            projectName: String,
            packageName: String,
        ): String = text.replace(ANDROID_PLACEHOLDER_PACKAGE, packageName).replace(ANDROID_PLACEHOLDER_NAME, projectName)

        /** 把模板 package.json 里写死的 name 字段替换为用户项目名。 */
        @JvmStatic
        fun packageJsonWithName(
            json: String,
            name: String,
        ): String = json.replace("\"name\": \"" + VUE3_PLACEHOLDER_NAME + "\"", "\"name\": \"" + name + "\"")
    }
}
