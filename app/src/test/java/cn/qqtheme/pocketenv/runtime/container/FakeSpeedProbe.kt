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
package cn.qqtheme.pocketenv.runtime.container

/** 测试用假测速探针：按 URL 返回预设速度，可配置兜底速度与探测延迟。 */
class FakeSpeedProbe(
    private val speeds: Map<String, Long?> = emptyMap(),
    private val fallback: Long? = null,
    private val delayMs: (String) -> Long = { 0L },
) : SpeedProbe {
    override fun invoke(url: String): Long? {
        val delay = delayMs(url)
        if (delay > 0) Thread.sleep(delay)
        return if (speeds.containsKey(url)) speeds[url] else fallback
    }
}
