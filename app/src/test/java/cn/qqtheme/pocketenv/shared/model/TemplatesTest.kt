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
    fun `包描述文件的 name 被替换`() {
        val json = "{\n  \"name\": \"hello-vue3\",\n  \"version\": \"0.0.0\"\n}"
        assertEquals(
            "{\n  \"name\": \"web\",\n  \"version\": \"0.0.0\"\n}",
            Templates.packageJsonWithName(json, "web"),
        )
    }
}
