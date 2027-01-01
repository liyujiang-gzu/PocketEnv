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

import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 测速探针接口：输入镜像 URL，返回估算吞吐（字节/秒）或 null；可替换以便测试注入 fake。
 */
interface SpeedProbe {
    operator fun invoke(url: String): Long?
}

/**
 * 默认测速实现：Range GET 采样前 [sampleBytes] 字节并返回估算吞吐（字节/秒）；
 * 连接失败、超时或响应异常时返回 null。
 */
class DefaultSpeedProbe(
    private val sampleBytes: Int = SPEED_TEST_SAMPLE_BYTES,
    private val timeoutMs: Int = SPEED_TEST_TIMEOUT_MS,
) : SpeedProbe {
    override fun invoke(url: String): Long? = measureSpeedStatic(url, sampleBytes, timeoutMs)

    companion object {
        /** 自动测速时每个源采样的最大字节数（Range 请求前 256KB）。 */
        const val SPEED_TEST_SAMPLE_BYTES = 256 * 1024

        /** 自动测速单源连接/读取超时（毫秒）；超时视为该源不可用。 */
        const val SPEED_TEST_TIMEOUT_MS = 2_500

        /**
         * 对单个下载源做轻量测速：Range GET 采样前 [sampleBytes] 字节并返回估算吞吐（字节/秒）；
         * 连接失败、超时或响应异常时返回 null。
         */
        fun measureSpeedStatic(
            url: String,
            sampleBytes: Int = SPEED_TEST_SAMPLE_BYTES,
            timeoutMs: Int = SPEED_TEST_TIMEOUT_MS,
        ): Long? {
            if (sampleBytes <= 0 || timeoutMs <= 0) return null
            var connection: HttpURLConnection? = null
            val startNs = System.nanoTime()
            return try {
                connection =
                    (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = timeoutMs
                        readTimeout = timeoutMs
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "PocketEnv-rootfs")
                        // 禁用压缩，避免把解压后字节数当网速，各镜像口径一致
                        setRequestProperty("Accept-Encoding", "identity")
                        setRequestProperty("Range", "bytes=0-${sampleBytes - 1}")
                    }
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    return null
                }
                var read = 0
                BufferedInputStream(connection.inputStream, 8 * 1024).use { input ->
                    val buffer = ByteArray(8 * 1024)
                    while (read < sampleBytes) {
                        val n = input.read(buffer, 0, minOf(buffer.size, sampleBytes - read))
                        if (n == -1) break
                        read += n
                    }
                }
                val elapsedNs = System.nanoTime() - startNs
                if (read <= 0 || elapsedNs <= 0) null else read.toLong() * 1_000_000_000L / elapsedNs
            } catch (error: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
    }
}
