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
package cn.qqtheme.pocketenv.shared.ui

import android.content.Context
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.shared.model.MirrorOption
import cn.qqtheme.pocketenv.shared.model.ToolSource

/**
 * 按资源名 key 映射到 string 资源 id；未知 key 回退 mirror_unknown。
 *
 * <p>软件源选项的 UI 文案渲染（原 model 层方法，因需 Context 取资源 label 拆到 UI 层）。
 * model 层保持纯数据 + 纯逻辑、无 Android 依赖；label 用 string key 映射到资源 id。
 */
private fun Context.stringRes(key: String): String =
    getString(
        when (key) {
            "mirror_aliyun" -> R.string.mirror_aliyun
            "mirror_go_goproxy" -> R.string.mirror_go_goproxy
            "mirror_npm_alibaba" -> R.string.mirror_npm_alibaba
            "mirror_npm_huawei" -> R.string.mirror_npm_huawei
            "mirror_official" -> R.string.mirror_official
            "mirror_tencent" -> R.string.mirror_tencent
            "mirror_tuna" -> R.string.mirror_tuna
            "mirror_ustc" -> R.string.mirror_ustc
            "source_aliyun" -> R.string.source_aliyun
            "source_android_google" -> R.string.source_android_google
            "source_ghproxy" -> R.string.source_ghproxy
            "source_ghproxy_backup" -> R.string.source_ghproxy_backup
            "source_go_cn" -> R.string.source_go_cn
            "source_huawei" -> R.string.source_huawei
            "source_official" -> R.string.source_official
            "source_rsproxy" -> R.string.source_rsproxy
            else -> R.string.mirror_unknown
        },
    )

/** 本地化标签。 */
fun MirrorOption.label(context: Context): String = context.stringRes(labelKey)

/** 弹窗条目：名称 + 域名两行。 */
fun MirrorOption.dialogLabel(context: Context): String = label(context) + "\n" + detail

/**
 * 按包含关系匹配选项（域名型源，如 APT），未匹配时返回原值。
 * 兼容两种匹配形态：域名型源（APT）用包含匹配，URL 型源（NPM/PyPI/GO）用前缀匹配。
 */
fun Array<MirrorOption>.describe(
    context: Context,
    value: String,
): String {
    if (value.isEmpty()) return context.getString(R.string.mirror_unknown)
    for (option in this) {
        if (value.contains(option.value)) return option.label(context) + " · " + option.detail
    }
    return value
}

/** 按前缀匹配（URL 型源），未配置时返回 fallback 文案。 */
fun Array<MirrorOption>.describeByPrefix(
    context: Context,
    value: String,
    emptyRes: Int,
): String {
    if (value.isEmpty()) return context.getString(emptyRes)
    for (option in this) {
        if (value.startsWith(option.value)) return option.label(context) + " · " + option.detail
    }
    return value
}

/** 直装工具下载源的本地化标签。 */
fun ToolSource.label(context: Context): String = context.stringRes(labelKey)
