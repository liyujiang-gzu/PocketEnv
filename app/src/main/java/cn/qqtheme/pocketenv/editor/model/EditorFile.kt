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
package cn.qqtheme.pocketenv.editor.model

import io.ma7moud3ly.nemo.model.Language
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale

/** 编辑器可处理的文件上限：超过后编辑体验与内存都不划算。 */
const val EDITOR_MAX_BYTES: Int = 1 shl 20

/** 打开/保存文件失败的原因；UI 据此展示本地化提示。 */
enum class EditorFileError {
    OUTSIDE_ROOTFS,
    NOT_FOUND,
    NOT_REGULAR,
    TOO_LARGE,
    NOT_UTF8,
}

/** 已知文件错误；其余 IO 异常由调用方按通用失败处理。 */
class EditorFileException(
    val error: EditorFileError,
) : IOException(error.name)

/** 编辑器打开的文件：正文统一为 `\n` 换行，保存时按原样恢复 BOM / CRLF。 */
data class EditorDocument(
    val text: String,
    val language: Language,
    val crlf: Boolean = false,
    val bom: Boolean = false,
)

/**
 * 编辑器文件纯逻辑：把 guest 绝对路径安全映射到 rootfs 文件，并做大小/编码校验。
 *
 * <p>不依赖 Android，可直接单测。路径必须落在 rootfs 内；含 `.`/`..` 的路径一律拒绝，
 * 避免经由文件树打开到容器外。读取时统一换行为 `\n` 并剥离 UTF-8 BOM，写入时恢复。
 */
object EditorFiles {
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private const val NUL_SCAN_BYTES = 8192

    /** 打开文件；失败抛 [EditorFileException]。 */
    fun read(
        rootfs: File,
        guestPath: String,
    ): EditorDocument {
        val file = resolve(rootfs, guestPath)
        if (!file.exists()) throw EditorFileException(EditorFileError.NOT_FOUND)
        if (!file.isFile) throw EditorFileException(EditorFileError.NOT_REGULAR)
        if (file.length() > EDITOR_MAX_BYTES) throw EditorFileException(EditorFileError.TOO_LARGE)
        val bytes =
            try {
                file.readBytes()
            } catch (error: IOException) {
                throw EditorFileException(EditorFileError.NOT_FOUND)
            }
        val bom = bytes.size >= UTF8_BOM.size && UTF8_BOM.indices.all { bytes[it] == UTF8_BOM[it] }
        val body = if (bom) bytes.copyOfRange(UTF8_BOM.size, bytes.size) else bytes
        if (body.take(NUL_SCAN_BYTES).any { it == 0.toByte() }) {
            throw EditorFileException(EditorFileError.NOT_UTF8)
        }
        val decoded = decodeUtf8(body) ?: throw EditorFileException(EditorFileError.NOT_UTF8)
        val crlf = decoded.contains("\r\n")
        val text = decoded.replace("\r\n", "\n").replace('\r', '\n')
        return EditorDocument(text, languageOf(file.name), crlf, bom)
    }

    /** 写回文件；保留读取时记录的 BOM 与 CRLF。 */
    fun write(
        rootfs: File,
        guestPath: String,
        text: String,
        crlf: Boolean,
        bom: Boolean,
    ) {
        val file = resolve(rootfs, guestPath)
        if (!file.exists() && file.parentFile?.isDirectory != true) {
            throw EditorFileException(EditorFileError.NOT_FOUND)
        }
        if (!file.exists() || !file.isFile) throw EditorFileException(EditorFileError.NOT_REGULAR)
        val normalized = text.replace("\r\n", "\n")
        val output = if (crlf) normalized.replace("\n", "\r\n") else normalized
        val body = output.toByteArray(StandardCharsets.UTF_8)
        val total = body.size + (if (bom) UTF8_BOM.size else 0)
        if (total > EDITOR_MAX_BYTES) {
            throw EditorFileException(EditorFileError.TOO_LARGE)
        }
        try {
            FileOutputStream(file).use { stream ->
                if (bom) stream.write(UTF8_BOM)
                stream.write(body)
                stream.fd.sync()
            }
        } catch (error: IOException) {
            throw EditorFileException(EditorFileError.NOT_FOUND)
        }
    }

    /** 把 guest 绝对路径映射为 rootfs 内的规范文件；越界或非法路径抛异常。 */
    fun resolve(
        rootfs: File,
        guestPath: String,
    ): File {
        val relative = guestPath.trim().removePrefix("/")
        if (relative.isEmpty()) throw EditorFileException(EditorFileError.NOT_REGULAR)
        val parts = relative.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) {
            throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
        }
        val root =
            try {
                rootfs.canonicalFile
            } catch (error: IOException) {
                throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
            }
        val file =
            try {
                File(root, relative).canonicalFile
            } catch (error: IOException) {
                throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
            }
        if (file != root && !file.path.startsWith(root.path + File.separator)) {
            throw EditorFileException(EditorFileError.OUTSIDE_ROOTFS)
        }
        return file
    }

    /** 按扩展名推断 Nemo 编辑器语言；未知扩展名按纯文本处理。 */
    fun languageOf(fileName: String): Language {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (extension) {
            "kt", "kts" -> Language.KOTLIN
            "java" -> Language.JAVA
            "py" -> Language.PYTHON
            "js", "mjs", "cjs" -> Language.JAVASCRIPT
            "jsx" -> Language.REACT_JSX
            "ts", "mts", "cts" -> Language.TYPESCRIPT
            "tsx" -> Language.REACT_TSX
            "html", "htm" -> Language.HTML
            "css", "scss", "sass", "less" -> Language.CSS
            "json", "json5" -> Language.JSON
            "xml", "svg", "plist" -> Language.XML
            "md", "markdown" -> Language.MARKDOWN
            "c" -> Language.C
            "h" -> Language.C_HEADER
            "cpp", "cc", "cxx", "hpp", "hh", "hxx" -> Language.CPP
            "rs" -> Language.RUST
            "go" -> Language.GO
            "swift" -> Language.SWIFT
            "dart" -> Language.DART
            "php" -> Language.PHP
            "rb" -> Language.RUBY
            "sh", "bash", "zsh", "fish", "ksh" -> Language.SHELL
            "sql" -> Language.SQL
            "yml", "yaml" -> Language.YAML
            "toml" -> Language.TOML
            "gradle" -> Language.GRADLE
            else -> Language.TEXT
        }
    }

    private fun decodeUtf8(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return ""
        return try {
            StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (error: CharacterCodingException) {
            null
        }
    }
}
