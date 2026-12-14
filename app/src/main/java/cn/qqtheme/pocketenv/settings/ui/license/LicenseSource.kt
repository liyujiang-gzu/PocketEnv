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
package cn.qqtheme.pocketenv.settings.ui.license

/**
 * 许可清单数据源：UI 只依赖该接口，不感知具体实现（assets 读取、缓存策略等）。
 *
 * 由 `cn.qqtheme.pocketenv.ui.LicenseSection` 实现；接口留在本包内，避免 UI 反向依赖宿主包。
 */
interface LicenseSource {
    /** 组件清单；实现方负责解析与缓存，失败时返回空列表。 */
    fun components(): List<LicenseComponent>

    /** 清单加载失败的提示；null 表示加载成功。 */
    fun loadError(): String?
}
