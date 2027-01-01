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

import android.content.Context
import cn.qqtheme.pocketenv.R
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException

/**
 * 下载 Ubuntu rootfs tarball：内置源（国内高校与云镜像，按国内访问速度排序）逐个尝试，
 * 也可由用户提供自定义绝对下载地址；下载完成后做 SHA256 校验，不匹配则删除并报错，
 * 绝不把损坏的 rootfs 解压进环境。
 *
 * <p>rootfs 外置（不打进 APK），首次启动按需下载一次，归档保存在应用可写目录并导出到
 * 公共 `Download/backups/rootfs.tar.gz`，供重置后本地安装与跨设备复用。
 *
 * <p>自定义地址的 SHA256 由用户按需提供：填写时同样校验，留空则跳过校验和比对，
 * 由界面明确提示风险并信任用户显式提供的来源。
 */
class RootfsDownloader(
    context: Context,
    private val archive: RootfsArchive = RootfsArchive(context),
) {
    /** 下载进度回调：done/total 为当前已下载字节数与 tarball 总大小。 */
    fun interface Progress {
        fun update(
            done: Long,
            total: Long,
        )
    }

    /** 一个内置下载源：显示名资源 + URL + 预期 SHA256（Ubuntu Base 发布时固定）。 */
    class Source(
        /** 显示名的 string 资源 id（如 source_tuna），用 context.getString 取本地化文案。 */
        @JvmField val nameRes: Int,
        @JvmField val url: String,
        @JvmField val sha256: String,
    ) {
        /** 本地化显示名。 */
        fun name(context: Context): String = context.getString(nameRes)
    }

    companion object {
        /** 首选源：使用应用目录里的本地归档，缺失时按全部内置源兜底。 */
        const val LOCAL = -1

        private const val SHA256 =
            "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2"

        /** 内置源：国内高校与云镜像优先，按国内访问体验排序，官方源最后兜底；文件同源同哈希。 */
        @JvmField
        val SOURCES: Array<Source> =
            arrayOf(
                Source(
                    R.string.source_qlu,
                    "https://mirrors.qlu.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
                Source(
                    R.string.source_nju,
                    "https://mirrors.nju.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
                Source(
                    R.string.source_nyist,
                    "https://mirror.nyist.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
                Source(
                    R.string.source_tuna,
                    "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
                Source(
                    R.string.source_huawei,
                    "https://repo.huaweicloud.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
                Source(
                    R.string.source_aliyun,
                    "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
                Source(
                    R.string.source_official,
                    "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/" +
                        "ubuntu-base-24.04.5-base-arm64.tar.gz",
                    SHA256,
                ),
            )

        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000

        /** 自动测速时每个源采样的最大字节数（Range 请求前 256KB）。 */
        internal const val SPEED_TEST_SAMPLE_BYTES = 256 * 1024

        /** 自动测速单源连接/读取超时（毫秒）；超时视为该源不可用。 */
        internal const val SPEED_TEST_TIMEOUT_MS = 2_500

        /**
         * 对单个下载源做轻量测速：Range GET 采样前 [sampleBytes] 字节并返回估算吞吐（字节/秒）；
         * 连接失败、超时或响应异常时返回 null。
         */
        internal fun measureSpeed(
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

        /**
         * 国内镜像按测速结果降序排序：测出速度的在前（快者优先），未测出（null）的排后
         * 并保持原顺序；官方源不参与首选，始终留给 [attempts] 末尾兜底。
         * 返回的下标包含前 [domesticCount] 个国内源各一次。
         */
        internal fun rankMirrors(
            speeds: List<Long?>,
            domesticCount: Int = SOURCES.size - 1,
        ): List<Int> {
            val indices = (0 until minOf(domesticCount, speeds.size)).toList()
            return indices.sortedWith(
                compareBy<Int> { speeds[it] == null }
                    .thenByDescending { speeds[it] ?: 0L }
                    .thenBy { it },
            )
        }

        /** 空白校验值视为未填写；其余去首尾空白后交给校验逻辑。 */
        internal fun normalizeSha256(value: String?): String? {
            if (value == null) return null
            val trimmed = value.trim()
            return if (trimmed.isEmpty()) null else trimmed
        }

        internal class Attempt(
            val url: String,
            val sha256: String?,
        )

        @Throws(IOException::class)
        private fun open(url: String): HttpURLConnection {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "PocketEnv-rootfs")
            return connection
        }

        /** 计算文件整体 SHA256（十六进制小写）。 */
        @Throws(IOException::class)
        internal fun sha256(file: File): String {
            val digest =
                try {
                    MessageDigest.getInstance("SHA-256")
                } catch (impossible: NoSuchAlgorithmException) {
                    throw IOException("缺少 SHA-256")
                }
            FileInputStream(file).use { `in` ->
                val buffer = ByteArray(1 shl 16)
                var n = `in`.read(buffer)
                while (n != -1) {
                    digest.update(buffer, 0, n)
                    n = `in`.read(buffer)
                }
            }
            val hex = StringBuilder()
            for (b in digest.digest()) hex.append(String.format("%02x", b))
            return hex.toString()
        }

        /** 校验已下载文件的整体 SHA256 与预期值一致。 */
        @Throws(IOException::class)
        internal fun verify(
            file: File,
            expected: String,
        ) {
            if (!sha256(file).equals(expected, ignoreCase = true)) {
                throw IOException("SHA256 校验失败（下载源可能被篡改或下载不完整）")
            }
        }

        private fun host(url: String): String =
            try {
                URL(url).host
            } catch (error: IOException) {
                url
            }

        /** 组装待尝试的下载源：自定义地址优先，其次选定源，再按 [mirrorOrder]（测速序）补齐其余源兜底。 */
        internal fun attempts(
            preferredSource: Int,
            customUrl: String?,
            customSha256: String?,
            sources: Array<Source> = SOURCES,
            mirrorOrder: List<Int> = emptyList(),
        ): List<Attempt> {
            val list = ArrayList<Attempt>()
            if (customUrl != null && customUrl.trim().isNotEmpty()) {
                // 用户可自行提供 SHA256；留空表示信任该来源并跳过校验
                list.add(Attempt(customUrl.trim(), normalizeSha256(customSha256)))
            }
            if (preferredSource in sources.indices) {
                val source = sources[preferredSource]
                list.add(Attempt(source.url, source.sha256))
            }
            val orderSet = mirrorOrder.toSet()
            val ordered =
                mirrorOrder.distinct().filter { it in sources.indices } +
                    sources.indices.filter { it !in orderSet }
            for (i in ordered) {
                if (i == preferredSource) continue
                list.add(Attempt(sources[i].url, sources[i].sha256))
            }
            return list
        }
    }

    private val context: Context = context.applicationContext

    /**
     * 下载并校验 rootfs tarball，返回本地文件。
     *
     * <p>优先尝试用户自定义地址（如有），其次用户选定的内置源，再按 [sourceOrder]（测速序）
     * 尝试其余内置源（官方源排在最后兜底）；逐个下载到 .part 临时文件，校验通过后才重命名
     * 为最终文件。所有源均不可达时抛 [IOException]。
     *
     * @param preferredSource 用户选定的内置源下标（[SOURCES]）；越界时从头开始
     * @param customUrl       用户输入的绝对下载地址；非空时优先使用
     * @param customSha256    自定义地址的可选 SHA256；为空时跳过校验
     * @param sourceOrder     测速得到的国内源优先顺序（可含重复或越界值，内部会去重过滤）
     * @param onAttempt       每次切换下载源前的回调，参数为当前源的展示名（内置源名或主机名）
     */
    @Throws(IOException::class)
    suspend fun download(
        preferredSource: Int,
        customUrl: String?,
        customSha256: String?,
        sourceOrder: List<Int> = emptyList(),
        onAttempt: (String) -> Unit = {},
        progress: Progress,
    ): File {
        val target = archive.localFile()
        if (preferredSource == LOCAL) {
            val located = archive.locate()
            if (located != null) {
                archive.verifyIfPossible(located)
                return located
            }
        }
        target.parentFile?.mkdirs()
        val partial = File(target.path + ".part")
        var lastError: IOException? = null

        for (attempt in attempts(preferredSource, customUrl, customSha256, mirrorOrder = sourceOrder)) {
            try {
                onAttempt(attemptLabel(attempt.url))
                downloadOne(attempt.url, partial, progress)
                if (attempt.sha256 != null) verify(partial, attempt.sha256)
                val hash = sha256(partial)
                if (target.exists()) target.delete()
                if (!partial.renameTo(target)) throw IOException("无法保存下载的 rootfs")
                // 记录实际哈希：自定义源未填 SHA 时也能在下次本地安装时校验
                File(target.path + ".sha256").writeText(hash + "  " + target.name + "\n")
                return target
            } catch (error: IOException) {
                lastError = error
                partial.delete() // 换下一个源重新下，不残留半截数据
            }
        }
        throw IOException(
            "下载 Ubuntu rootfs 失败：" + (lastError?.message ?: "所有下载源均不可达"),
        )
    }

    /** 当前下载源的展示名：命中内置源用本地化名称，否则用主机名。 */
    private fun attemptLabel(url: String): String = SOURCES.firstOrNull { it.url == url }?.name(context) ?: host(url)

    /** 下载单个地址到 partial 文件，回调已下载字节数。 */
    @Throws(IOException::class)
    private fun downloadOne(
        url: String,
        partial: File,
        progress: Progress,
    ) {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code 来自 ${host(url)}")
            val total = connection.contentLengthLong
            BufferedInputStream(connection.inputStream, 1 shl 16).use { `in` ->
                FileOutputStream(partial).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    var done = 0L
                    var lastReport = 0L
                    var n = `in`.read(buffer)
                    while (n != -1) {
                        out.write(buffer, 0, n)
                        done += n
                        if (done - lastReport > 256 * 1024) {
                            lastReport = done
                            progress.update(done, total)
                        }
                        n = `in`.read(buffer)
                    }
                    if (total > 0 && done != total) {
                        throw IOException("下载不完整：$done/$total 字节")
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
