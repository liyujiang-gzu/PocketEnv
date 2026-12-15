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
package cn.qqtheme.pocketenv.runtime.container

import android.content.Context
import cn.qqtheme.pocketenv.shared.model.Templates
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * 把 APK assets 里的项目模板 zip 解压到 guest 可见的暂存目录，供创建脚本搬进工作区。
 *
 * <p>基础 rootfs 只带 {@code tar}、不带 {@code unzip}，故不能靠 guest 侧解压；改由宿主
 * Java 直接解压到 rootfs 内的 {@code /root/.pocketenv-new/<token>}（guest 路径），创建
 * 脚本再把内容 {@code cp} 进工作区。解压时顺带改名：Vue 3 改 package.json 的 name；
 * Android 按项目名生成包名，迁移源码目录并替换 namespace / applicationId / 项目名。
 */
class TemplateImport private constructor() {
    companion object {
        /** 暂存目录（相对 rootfs 根，即 guest 的 /root/.pocketenv-new）。 */
        private const val STAGING_ROOT = "root/.pocketenv-new"

        /**
         * 解压 assets/asset 到暂存目录，返回 guest 可见的暂存路径（如 /root/.pocketenv-new/t1）。
         *
         * @param token 唯一标识（调用方生成），避免并发同名
         * @param projectName 项目名，用于替换模板内的占位名/包名
         */
        @JvmStatic
        @Throws(IOException::class)
        fun extract(
            context: Context,
            rootfs: Rootfs,
            asset: String,
            token: String,
            projectName: String,
        ): String {
            val staging = File(rootfs.rootfs, "$STAGING_ROOT/$token")
            Rootfs.deleteRecursively(staging)
            if (!staging.mkdirs() && !staging.isDirectory) {
                throw IOException("无法创建模板暂存目录")
            }

            val androidPackage = if (asset == Templates.ANDROID_ASSET) Templates.androidPackageName(projectName) else null

            try {
                context.assets.open(asset).use { raw ->
                    ZipInputStream(raw).use { zip ->
                        var entry: ZipEntry? = zip.nextEntry
                        while (entry != null) {
                            val entryName = Rootfs.normalize(entry.name)
                            if (entryName != null) {
                                // 拒绝 .. 与绝对路径，防御性校验
                                val relative =
                                    if (androidPackage == null) {
                                        entryName
                                    } else {
                                        Templates.androidEntryPath(entryName, androidPackage)
                                    }
                                val target = File(staging, relative)
                                if (entry.isDirectory) {
                                    target.mkdirs()
                                } else {
                                    target.parentFile?.mkdirs()
                                    if (androidPackage != null && !entryName.endsWith(".jar", ignoreCase = true)) {
                                        // 文本条目改包名/项目名；gradle-wrapper.jar 等二进制保持原样
                                        val text = zip.readBytes().toString(StandardCharsets.UTF_8)
                                        write(target, Templates.androidContentWithName(text, projectName, androidPackage))
                                    } else {
                                        FileOutputStream(target).use { out -> copy(zip, out) }
                                    }
                                }
                            }
                            entry = zip.nextEntry
                        }
                    }
                }

                val pkg = File(staging, "package.json")
                if (pkg.isFile) {
                    val content = read(pkg)
                    write(pkg, Templates.packageJsonWithName(content, projectName))
                }
                // assets 的 zip 不保留 Unix 权限位，gradlew 需显式补可执行
                File(staging, "gradlew").takeIf { it.isFile }?.setExecutable(true)
            } catch (e: Exception) {
                // 解压失败清掉半成品暂存目录，避免残留
                Rootfs.deleteRecursively(staging)
                throw e
            }
            return "/$STAGING_ROOT/$token"
        }

        @Throws(IOException::class)
        private fun copy(
            `in`: InputStream,
            out: OutputStream,
        ) {
            val buffer = ByteArray(8192)
            var read = `in`.read(buffer)
            while (read != -1) {
                out.write(buffer, 0, read)
                read = `in`.read(buffer)
            }
        }

        @Throws(IOException::class)
        private fun read(file: File): String {
            FileInputStream(file).use { `in` ->
                val out = ByteArrayOutputStream()
                copy(`in`, out)
                return out.toString(StandardCharsets.UTF_8.name())
            }
        }

        @Throws(IOException::class)
        private fun write(
            file: File,
            text: String,
        ) {
            FileOutputStream(file).use { out -> out.write(text.toByteArray(StandardCharsets.UTF_8)) }
        }
    }
}
