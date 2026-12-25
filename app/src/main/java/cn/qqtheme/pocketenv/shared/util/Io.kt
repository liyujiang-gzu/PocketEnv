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
package cn.qqtheme.pocketenv.shared.util

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * 流读写工具，命名与签名对齐 API 33 才加入的
 * `InputStream.transferTo(OutputStream)` 和 `InputStream.readAllBytes()`。
 *
 * <p>项目 minSdk 29，直接调用原生方法会在 Android 10–12（API 29–32）抛
 * `NoSuchMethodError`，故统一走这里的手动缓冲实现（全版本可用）。调用点写
 * `Io.transferTo(in, out)` / `Io.readAllBytes(in)`，与原生 API 读法一致，
 * 仅多一个 `Io.` 前缀。
 */
object Io {
    private const val BUFFER_SIZE = 1 shl 16 // 64 KiB

    /** 等价于 `InputStream.transferTo(OutputStream)`；不关闭任何一个流，返回复制的字节数。 */
    @JvmStatic
    @Throws(IOException::class)
    fun transferTo(
        input: InputStream,
        out: OutputStream,
    ): Long {
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        var n: Int
        while (input.read(buffer).also { n = it } != -1) {
            out.write(buffer, 0, n)
            total += n
        }
        return total
    }

    /** 等价于 `InputStream.readAllBytes()`；不关闭流。 */
    @JvmStatic
    @Throws(IOException::class)
    fun readAllBytes(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        transferTo(input, out)
        return out.toByteArray()
    }

    /** 使用兼容所有支持 Android 版本的标准实现解码 UTF-8 文本。 */
    @JvmStatic
    fun decodeUtf8(bytes: ByteArray): String = String(bytes, StandardCharsets.UTF_8)
}
