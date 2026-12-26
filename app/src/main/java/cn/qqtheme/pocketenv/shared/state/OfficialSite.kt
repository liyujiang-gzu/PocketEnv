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
package cn.qqtheme.pocketenv.shared.state

/**
 * 官网地址常量：App 内 WebView 的深浅参数注入、禁缓存判定与隐私/协议入口共用同一来源。
 *
 * <p>站点源码在仓库 `site/`，部署到 [BASE_URL]；`?app=1` 为纯净阅读标记，
 * 站点据此隐藏顶部导航（见 `site/assets/js/theme.js` 与页面内联脚本）。
 * 域名或路径变更时只需改这里，避免三处常量漂移。
 */
object OfficialSite {
    /** 官网域名：WebView 据此决定是否注入主题参数、是否禁用缓存。 */
    const val HOST = "pocketenv.qqtheme.cn"

    /** 官网首页。 */
    const val BASE_URL = "https://$HOST"

    /** 官网首页（应用内嵌「应用主页」）：带 `app=1` 让站点隐藏顶部栏，且按纯净阅读处理。 */
    const val HOME_URL = "$BASE_URL/index.html?app=1"

    /** 专业版介绍与下载引导页：与开源版下载地址分开，App 内引导统一跳这里。 */
    const val PRO_URL = "$BASE_URL/professional.html"

    /** 便携环境（PortableEnv）规划页：关于页「看桌面版」经内置网页打开。 */
    const val DESKTOP_URL = "$BASE_URL/desktop.html"

    /** 隐私政策（App 内纯净阅读）。 */
    const val PRIVACY_URL = "$BASE_URL/privacy.html?app=1"

    /** 用户服务协议（App 内纯净阅读）。 */
    const val AGREEMENT_URL = "$BASE_URL/agreement.html?app=1"
}
