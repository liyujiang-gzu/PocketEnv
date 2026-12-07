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

import dev.ubox.pocketenv.R

/**
 * 软件源的可选项集合。
 *
 * <p>设置页与首次安装初始化共用同一份配置，避免两处选项漂移。目前只抽出
 * APT 源；未来若初始化流程也需要 npm/PyPI/Go 源，可继续在此扩充。
 */
class Mirrors private constructor() {
    companion object {
        /** APT 源：切换走 ubox-mirror。 */
        @JvmField
        val APT =
            arrayOf(
                MirrorOption("official", R.string.mirror_official, "ports.ubuntu.com", "ports.ubuntu.com", "mirror"),
                MirrorOption("tuna", R.string.mirror_tuna, "mirrors.tuna.tsinghua.edu.cn", "mirrors.tuna.tsinghua.edu.cn", "mirror"),
                MirrorOption("ustc", R.string.mirror_ustc, "mirrors.ustc.edu.cn", "mirrors.ustc.edu.cn", "mirror"),
                MirrorOption("aliyun", R.string.mirror_aliyun, "mirrors.aliyun.com", "mirrors.aliyun.com", "mirror"),
            )
    }
}
