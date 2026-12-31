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
 * 授权态：社区版（未激活）与专业版（已激活）。
 *
 * <p>社区版与专业版为同一 APK 的两种授权态；未激活时全部 Pro 能力被 [Pro] 守卫拦截。
 * 激活码的校验与持久化属于闭源 Pro 模块（pro-license），开源仓只保留接口与默认实现。
 */
enum class LicenseState {
    /** 社区版：未激活，Pro 能力全部拦截。 */
    OSS,

    /** 专业版：已激活（经激活码解锁），Pro 能力放行。 */
    PRO_ACTIVATED,
}

/**
 * Pro 能力接口：业务层只依赖它，不直接引用 Pro 实现类。
 *
 * <p>OSS 仓提供默认实现（[OSSProFeature]：未激活拦截）；闭源 Pro 模块在 P4 经 includeBuild
 * 注入真实现（校验授权态、激活码输入与验签），业务守卫随 [Pro.impl] 切换。
 */
fun interface ProFeature {
    /** 是否已激活专业版（同步读，供业务守卫判断）。 */
    fun isActivated(): Boolean
}

/**
 * 全局 Pro 守卫：五处入口与 Pro 能力检查统一从这里同步读授权态。
 *
 * <p>默认 [impl] 为 [OSSProFeature]（未激活拦截）；启动时由 Pro 模块注入已激活实现。
 */
object Pro {
    @Volatile
    var impl: ProFeature = OSSProFeature

    /** 是否已激活专业版（同步读，加载前返回 false）。 */
    fun isActivated(): Boolean = impl.isActivated()
}

/** 社区版默认实现：未激活，一律拦截；未激活时由 UI 引导「了解专业版」。 */
object OSSProFeature : ProFeature {
    override fun isActivated(): Boolean = false
}
