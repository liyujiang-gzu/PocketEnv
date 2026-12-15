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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** TemplateImport 单测：Android 模板解压时按项目名迁移包名、替换文本、补 gradlew 权限。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TemplateImportTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val rootfs = Rootfs(context)

    @Before
    fun cleanStaging() {
        Rootfs.deleteRecursively(File(rootfs.rootfs, "root/.pocketenv-new"))
    }

    @Test
    fun `Android 模板按项目名迁移包名并补 gradlew 可执行`() {
        val staging = TemplateImport.extract(context, rootfs, Templates.ANDROID_ASSET, "t-android", "demo-app")
        val dir = File(rootfs.rootfs, staging.removePrefix("/"))

        val activity = File(dir, "app/src/main/java/com/example/demoapp/MainActivity.kt")
        assertTrue("源码应随包名迁移到 com/example/demoapp，实际：$dir", activity.isFile)
        assertTrue(activity.readText().startsWith("package com.example.demoapp"))
        assertFalse("占位包名目录应消失", File(dir, "app/src/main/java/com/example/hello").exists())
        assertTrue(File(dir, "app/build.gradle.kts").readText().contains("namespace = \"com.example.demoapp\""))
        assertTrue(File(dir, "settings.gradle.kts").readText().contains("rootProject.name = \"demo-app\""))
        assertTrue("assets 的 zip 不带 Unix 权限位，gradlew 需补可执行", File(dir, "gradlew").canExecute())
    }
}
