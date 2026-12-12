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
package dev.ubox.pocketenv.model

import android.content.Context
import dev.ubox.pocketenv.R

/**
 * 一类软件源（APT/NPM/PyPI/GO）的可选项与匹配逻辑。
 *
 * <p>四套源的「描述 / 匹配当前值」行为完全同构，收敛到这里后，
 * 新增一类源只需声明一个 [MirrorOption] 数组，不再复制方法。
 * 弹窗展示由 [dev.ubox.pocketenv.activity.SettingsController] 用 Compose 的 DialogState.Menu 呈现。
 */
class MirrorOption(
    @JvmField val id: String,
    /** 标签的 string 资源 id（如 mirror_tuna），用 context.getString 取本地化文案。 */
    @JvmField val labelRes: Int,
    /** 展示用的第二行文字（域名或 URL）。 */
    @JvmField val detail: String,
    /** 切换脚本参数（ubox-mirror 等）。 */
    @JvmField val value: String,
    /** 切换脚本名：mirror / npm-registry / pypi-mirror / goproxy。 */
    @JvmField val script: String,
) {
    /** 弹窗条目：名称 + 域名两行。 */
    fun dialogLabel(context: Context): String = label(context) + "\n" + detail

    /** 本地化标签。 */
    fun label(context: Context): String = context.getString(labelRes)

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

    companion object {
        /** 按包含关系匹配选项（域名型源，如 APT），未匹配时返回原值。 */
        @JvmStatic
        fun describe(
            context: Context,
            options: Array<MirrorOption>,
            value: String,
        ): String {
            if (value.isEmpty()) return context.getString(R.string.mirror_unknown)
            for (option in options) {
                if (value.contains(option.value)) return option.label(context) + " · " + option.detail
            }
            return value
        }

        /** 按前缀匹配（URL 型源），未配置时返回 fallback 文案。 */
        @JvmStatic
        fun describeByPrefix(
            context: Context,
            options: Array<MirrorOption>,
            value: String,
            emptyRes: Int,
        ): String {
            if (value.isEmpty()) return context.getString(emptyRes)
            for (option in options) {
                if (value.startsWith(option.value)) return option.label(context) + " · " + option.detail
            }
            return value
        }
    }
}
