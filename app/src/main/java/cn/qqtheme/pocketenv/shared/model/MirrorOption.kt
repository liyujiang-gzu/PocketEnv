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
 * 一类软件源（APT/NPM/PyPI/GO）的可选项与匹配逻辑。
 *
 * <p>四套源的「描述 / 匹配当前值」行为完全同构，收敛到这里后，
 * 新增一类源只需声明一个 [MirrorOption] 数组，不再复制方法。
 * 文案渲染（label/dialogLabel/describe）在 UI 层（`ui.MirrorUi`）经 Context 取资源。
 */
class MirrorOption(
    @JvmField val id: String,
    /** 标签的 string 资源 key（如 mirror_tuna），由 UI 层映射到资源 id 取本地化文案。 */
    @JvmField val labelKey: String,
    /** 展示用的第二行文字（域名或 URL）。 */
    @JvmField val detail: String,
    /** 切换脚本参数（ubox-mirror 等）。 */
    @JvmField val value: String,
    /** 切换脚本名：mirror / npm-registry / pypi-mirror / goproxy。 */
    @JvmField val script: String,
) {
    /**
     * 判断本选项是否为当前生效值。
     *
     * <p>兼容两种匹配形态：域名型源（APT）用包含匹配，URL 型源（NPM/PyPI/GO）用前缀匹配，
     * 这里两者都试，命中任一即视为当前值。
     */
    fun isCurrent(current: String?): Boolean {
        if (current.isNullOrEmpty()) return false
        return current.startsWith(value) || current.contains(value)
    }
}
