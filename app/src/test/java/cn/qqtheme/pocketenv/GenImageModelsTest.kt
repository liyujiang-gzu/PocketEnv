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
package cn.qqtheme.pocketenv

import cn.qqtheme.pocketenv.shared.model.GenImageModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gen Image 模型列表：guest 脚本拼装与输出解析。 */
class GenImageModelsTest {
    @Test
    fun `列表脚本转义地址与密钥`() {
        val script = GenImageModels.listScript(" https://x/ ", "a'b\$c`d")
        assertTrue(script.contains("export GEN_IMAGE_BASE_URL='https://x/'"))
        assertTrue(script.contains("export GEN_IMAGE_API_KEY='a'\\''b\$c`d'"))
        assertTrue("未带版本段时追加 /v1", script.contains("base + '/v1'"))
        assertTrue("已带版本段时原样使用", script.contains("[a-z0-9]*") && script.contains("/i.test(base) ? base : base + '/v1'"))
        assertTrue(script.contains("api + '/models'"))
        assertTrue(script.contains("Authorization"))
        assertFalse(script.contains("GEN_IMAGE_MODEL="))
    }

    @Test
    fun `解析输出去空白去重保序`() {
        assertEquals(
            listOf("m1", "m2", "m3"),
            GenImageModels.parse(" m1 \n\nm2\r\nm1\n m3 \n"),
        )
    }

    @Test
    fun `空输出返回空列表`() {
        assertTrue(GenImageModels.parse(null).isEmpty())
        assertTrue(GenImageModels.parse(" \n\t").isEmpty())
    }
}
