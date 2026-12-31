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

/**
 * 中日韩字体目录：可选字体声明、状态检测与安装命令生成。
 *
 * <p>纯数据 + 纯函数，无 Android 依赖。字体统一走 APT 安装（跟随当前软件源），
 * 落到 /usr/share/fonts 后由使用方按需重建字体缓存：基础 rootfs 未预装 fontconfig，
 * 这里不触发也不依赖 fc-cache。文案用 string key，由 UI 层映射到资源 id。
 */
class CjkFonts private constructor() {
    class Font(
        private val id: String,
        /** 字体名的 string 资源 key。 */
        private val titleKey: String,
        /** 覆盖范围的 string 资源 key，作为菜单第二行说明。 */
        private val summaryKey: String,
        /** APT 包名。 */
        private val packageName: String,
    ) {
        fun id(): String = id

        fun titleKey(): String = titleKey

        fun summaryKey(): String = summaryKey

        fun packageName(): String = packageName

        /** 安装命令：走 ubox-install，复用 dpkg 修复与当前 APT 源。 */
        fun installCommand(): String = "ubox-install apt " + packageName
    }

    companion object {
        /** 精选四款，兼顾中日韩覆盖与体积；顺序即菜单展示顺序。 */
        @JvmStatic
        val FONTS =
            arrayOf(
                Font("noto_cjk", "font_noto_cjk", "font_noto_cjk_summary", "fonts-noto-cjk"),
                Font("wqy_microhei", "font_wqy_microhei", "font_wqy_microhei_summary", "fonts-wqy-microhei"),
                Font("lxgw_wenkai", "font_lxgw_wenkai", "font_lxgw_wenkai_summary", "fonts-lxgw-wenkai"),
                Font("arphic_uming", "font_arphic_uming", "font_arphic_uming_summary", "fonts-arphic-uming"),
            )

        @JvmStatic
        fun find(id: String): Font? = FONTS.firstOrNull { it.id() == id }

        /** 状态检测脚本：每个字体一行 `font_<id>=1/0`，与工具状态同格式便于统一解析。 */
        @JvmStatic
        fun statusScript(): String =
            FONTS.joinToString("\n") { font ->
                "n=\$(dpkg-query -W -f='\${db:Status-Status}' " + font.packageName() + " 2>/dev/null); " +
                    "[ \"\$n\" = installed ] && echo " + StatusKeys.FONT_PREFIX + font.id() +
                    "=1 || echo " + StatusKeys.FONT_PREFIX + font.id() + "=0"
            }
    }
}
