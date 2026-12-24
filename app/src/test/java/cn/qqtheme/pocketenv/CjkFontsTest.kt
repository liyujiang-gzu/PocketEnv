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

import cn.qqtheme.pocketenv.shared.model.CjkFonts
import cn.qqtheme.pocketenv.shared.model.Toolbox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 中日韩字体目录：安装命令、状态检测脚本与解析。 */
class CjkFontsTest {
    @Test
    fun `字体安装命令走 ubox-install apt`() {
        assertEquals("ubox-install apt fonts-noto-cjk", CjkFonts.find("noto_cjk")!!.installCommand())
        assertEquals("ubox-install apt fonts-wqy-microhei", CjkFonts.find("wqy_microhei")!!.installCommand())
        assertEquals("ubox-install apt fonts-lxgw-wenkai", CjkFonts.find("lxgw_wenkai")!!.installCommand())
        assertEquals("ubox-install apt fonts-arphic-uming", CjkFonts.find("arphic_uming")!!.installCommand())
        assertNull("未知字体应返回 null", CjkFonts.find("missing"))
    }

    @Test
    fun `状态检测脚本按字体输出键值对并可解析`() {
        val script = CjkFonts.statusScript()
        for (font in CjkFonts.FONTS) {
            assertTrue("应检测 ${font.id()} 的包 ${font.packageName()}", script.contains(font.packageName()))
            assertTrue("应输出 font_${font.id()} 键", script.contains("echo font_" + font.id() + "="))
        }
        assertTrue("检测不应依赖 awk", !script.contains("awk"))
        val installed = Toolbox.parseInstalled("font_noto_cjk=1\nfont_wqy_microhei=0")
        assertEquals(true, installed["font_noto_cjk"])
        assertEquals(false, installed["font_wqy_microhei"])
    }
}
