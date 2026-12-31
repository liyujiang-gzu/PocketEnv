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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Templates 纯逻辑单测：名称校验、创建脚本、package.json 改名。 */
class TemplatesTest {
    @Test
    fun `合法名称`() {
        assertTrue(Templates.isValidName("web"))
        assertTrue(Templates.isValidName("my-app_2"))
        assertTrue(Templates.isValidName("v1.0"))
    }

    @Test
    fun `非法名称`() {
        assertFalse(Templates.isValidName(null))
        assertFalse(Templates.isValidName(""))
        assertFalse(Templates.isValidName(".."))
        assertFalse(Templates.isValidName(".hidden"))
        assertFalse(Templates.isValidName("a/b"))
        assertFalse(Templates.isValidName("a b"))
        assertFalse(Templates.isValidName("-x"))
    }

    @Test
    fun `创建脚本先拒绝已存在目标再拷贝并初始化 Git`() {
        val script = Templates.createScript("/root/work", "web", "/root/.pocketenv-new/t1")
        assertTrue(script.contains("-e '/root/work/web'"))
        assertTrue(script.contains("目标目录已存在"))
        assertTrue(script.contains("cp -a '/root/.pocketenv-new/t1/.' '/root/work/web/'"))
        assertTrue(script.contains("rm -rf '/root/.pocketenv-new/t1'"))
        assertTrue(script.contains("cd '/root/work/web' && git init"))
    }

    @Test
    fun `HyperFrames 创建脚本拒绝已存在目录并在工作区执行 init`() {
        val script = Templates.hyperframesInitScript("/root/work", "hello-video")
        assertTrue(script.contains("-e '/root/work/hello-video'"))
        assertTrue(script.contains("目标目录已存在"))
        assertTrue(script.contains("mkdir -p '/root/work' && cd '/root/work' && hyperframes init 'hello-video'"))
    }

    @Test
    fun `包描述文件的 name 被替换`() {
        val json = "{\n  \"name\": \"hello-vue3\",\n  \"version\": \"0.0.0\"\n}"
        assertEquals(
            "{\n  \"name\": \"web\",\n  \"version\": \"0.0.0\"\n}",
            Templates.packageJsonWithName(json, "web"),
        )
    }

    @Test
    fun `Android 包名由项目名生成`() {
        assertEquals("com.example.web", Templates.androidPackageName("web"))
        assertEquals("com.example.myapp2", Templates.androidPackageName("My-App_2"))
        assertEquals("com.example.v10", Templates.androidPackageName("v1.0"))
        assertEquals("com.example.app123app", Templates.androidPackageName("123app"))
        assertEquals("com.example.app", Templates.androidPackageName("我的"))
    }

    @Test
    fun `Android 源码目录随包名迁移`() {
        val pkg = "com.example.myapp"
        assertEquals(
            "app/src/main/java/com/example/myapp/MainActivity.kt",
            Templates.androidEntryPath("app/src/main/java/com/example/hello/MainActivity.kt", pkg),
        )
        assertEquals(
            "app/src/test/java/com/example/myapp",
            Templates.androidEntryPath("app/src/test/java/com/example/hello", pkg),
        )
        assertEquals("settings.gradle.kts", Templates.androidEntryPath("settings.gradle.kts", pkg))
    }

    @Test
    fun `Android 模板文本替换占位项目名与包名`() {
        val content = "rootProject.name = \"hello-android\"\nnamespace = \"com.example.hello\""
        assertEquals(
            "rootProject.name = \"web\"\nnamespace = \"com.example.web\"",
            Templates.androidContentWithName(content, "web", "com.example.web"),
        )
    }
}
