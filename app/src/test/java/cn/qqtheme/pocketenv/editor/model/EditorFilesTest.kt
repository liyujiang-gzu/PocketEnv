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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mockConstruction
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets

/** 编辑器文件逻辑：语言识别、读取规范化、路径安全与保存往返。 */
class EditorFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var rootfs: File

    @Before
    fun setUp() {
        rootfs = temp.newFolder("rootfs")
    }

    @Test
    fun 按扩展名识别语言() {
        assertEquals(EditorLanguage.KOTLIN, EditorFiles.languageOf("Main.kt"))
        assertEquals(EditorLanguage.JAVA, EditorFiles.languageOf("Main.java"))
        assertEquals(EditorLanguage.PYTHON, EditorFiles.languageOf("main.py"))
        assertEquals(EditorLanguage.PYTHON, EditorFiles.languageOf("board.mpy"))
        assertEquals(EditorLanguage.TYPESCRIPT, EditorFiles.languageOf("index.ts"))
        assertEquals(EditorLanguage.REACT_TSX, EditorFiles.languageOf("App.tsx"))
        assertEquals(EditorLanguage.GO, EditorFiles.languageOf("main.go"))
        assertEquals(EditorLanguage.RUST, EditorFiles.languageOf("lib.rs"))
        assertEquals(EditorLanguage.YAML, EditorFiles.languageOf("config.yml"))
        assertEquals(EditorLanguage.GRADLE, EditorFiles.languageOf("build.gradle"))
        assertEquals(EditorLanguage.TEXT, EditorFiles.languageOf("LICENSE"))
        assertEquals(EditorLanguage.TEXT, EditorFiles.languageOf("data.xyz"))
    }

    @Test
    fun 兼容扩展名与无扩展名点文件() {
        assertEquals(EditorLanguage.PYTHON, EditorFiles.languageOf("stub.pyi"))
        assertEquals(EditorLanguage.HTML, EditorFiles.languageOf("App.vue"))
        assertEquals(EditorLanguage.CSS, EditorFiles.languageOf("theme.styl"))
        assertEquals(EditorLanguage.JSON, EditorFiles.languageOf("tsconfig.jsonc"))
        assertEquals(EditorLanguage.XML, EditorFiles.languageOf("style.xslt"))
        assertEquals(EditorLanguage.MDX, EditorFiles.languageOf("post.mdx"))
        assertEquals(EditorLanguage.CPP, EditorFiles.languageOf("sketch.ino"))
        assertEquals(EditorLanguage.PHP, EditorFiles.languageOf("view.phtml"))
        assertEquals(EditorLanguage.POWERSHELL, EditorFiles.languageOf("deploy.ps1"))
        // 点文件没有扩展名，按文件名识别；未知点文件与无扩展名文件仍为纯文本
        assertEquals(EditorLanguage.SHELL, EditorFiles.languageOf(".zshrc"))
        assertEquals(EditorLanguage.SHELL, EditorFiles.languageOf(".profile"))
        // .editorconfig 为 INI 风格配置，按 TOML-like 识别
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf(".editorconfig"))
        assertEquals(EditorLanguage.TEXT, EditorFiles.languageOf(".gitignore"))
        // Makefile / justfile 无扩展名，按 TOML-like 语法识别
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("Makefile"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("GNUmakefile"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("justfile"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf(".justfile"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf(".just"))
        // 扩展名大小写不敏感
        assertEquals(EditorLanguage.KOTLIN, EditorFiles.languageOf("MAIN.KT"))
    }

    @Test
    fun 配置文件与C井号等扩展名映射() {
        assertEquals(EditorLanguage.CSHARP, EditorFiles.languageOf("Program.cs"))
        assertEquals(EditorLanguage.JSON, EditorFiles.languageOf("tsconfig.tsbuildinfo"))
        // INI 风格配置（.env/.ini/.properties 等）统一按 TOML-like 识别
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf(".env"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("app.ini"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("gradle.properties"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("nginx.conf"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("service.config"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("setup.cfg"))
        assertEquals(EditorLanguage.TOML_LIKE, EditorFiles.languageOf("x.cnf"))
        // MicroPython 并入 Python
        assertEquals(EditorLanguage.PYTHON, EditorFiles.languageOf("boot.mpy"))
        // 常见扩展名补充
        assertEquals(EditorLanguage.PYTHON, EditorFiles.languageOf("mod.pyx"))
        assertEquals(EditorLanguage.XML, EditorFiles.languageOf("beans.wsdl"))
        assertEquals(EditorLanguage.MARKDOWN, EditorFiles.languageOf("doc.mkdn"))
        assertEquals(EditorLanguage.CPP, EditorFiles.languageOf("impl.ipp"))
        assertEquals(EditorLanguage.PHP, EditorFiles.languageOf("index.phps"))
        assertEquals(EditorLanguage.RUBY, EditorFiles.languageOf("tasks.rake"))
    }

    @Test
    fun 新增语言扩展名自动识别() {
        assertEquals(EditorLanguage.SCSS, EditorFiles.languageOf("a.scss"))
        assertEquals(EditorLanguage.LESS, EditorFiles.languageOf("a.less"))
        assertEquals(EditorLanguage.MDX, EditorFiles.languageOf("a.mdx"))
        assertEquals(EditorLanguage.POWERSHELL, EditorFiles.languageOf("a.ps1"))
        assertEquals(EditorLanguage.BAT, EditorFiles.languageOf("a.bat"))
        assertEquals(EditorLanguage.BAT, EditorFiles.languageOf("a.cmd"))
        assertEquals(EditorLanguage.DOCKERFILE, EditorFiles.languageOf("Dockerfile"))
        assertEquals(EditorLanguage.DOCKERFILE, EditorFiles.languageOf("Dockerfile.dev"))
        assertEquals(EditorLanguage.LUA, EditorFiles.languageOf("init.lua"))
        assertEquals(EditorLanguage.SCALA, EditorFiles.languageOf("Main.scala"))
        assertEquals(EditorLanguage.JULIA, EditorFiles.languageOf("run.jl"))
        assertEquals(EditorLanguage.ELIXIR, EditorFiles.languageOf("app.ex"))
        assertEquals(EditorLanguage.CLOJURE, EditorFiles.languageOf("core.clj"))
        assertEquals(EditorLanguage.PROTOBUF, EditorFiles.languageOf("svc.proto"))
        assertEquals(EditorLanguage.GRAPHQL, EditorFiles.languageOf("schema.graphql"))
        assertEquals(EditorLanguage.HCL, EditorFiles.languageOf("main.tf"))
        assertEquals(EditorLanguage.PERL, EditorFiles.languageOf("run.pl"))
        assertEquals(EditorLanguage.FSHARP, EditorFiles.languageOf("mod.fs"))
        assertEquals(EditorLanguage.VB, EditorFiles.languageOf("Form.vb"))
    }

    @Test
    fun 空文件识别为BLANK() {
        writeText("root/project/empty.kt", "")

        val document = EditorFiles.read(rootfs, "/root/project/empty.kt")

        assertEquals(EditorLanguage.BLANK, document.language)
    }

    @Test
    fun 读取时统一为LF并识别BOM() {
        writeBytes("root/project/Main.kt", BOM + "fun main()\r\nprintln(1)\r\n".toByteArray())

        val document = EditorFiles.read(rootfs, "/root/project/Main.kt")

        assertEquals("fun main()\nprintln(1)\n", document.text)
        assertTrue(document.crlf)
        assertTrue(document.bom)
        assertEquals(EditorLanguage.KOTLIN, document.language)
    }

    @Test
    fun 保存时恢复BOM与CRLF() {
        writeBytes("root/project/Main.kt", BOM + "fun main()\r\n".toByteArray())
        val document = EditorFiles.read(rootfs, "/root/project/Main.kt")

        EditorFiles.write(rootfs, "/root/project/Main.kt", "fun main()\nprintln(1)\n", document.crlf, document.bom)

        assertArrayEquals(
            BOM + "fun main()\r\nprintln(1)\r\n".toByteArray(),
            File(rootfs, "root/project/Main.kt").readBytes(),
        )
    }

    @Test
    fun LF文件保存后仍为LF且无BOM() {
        writeText("root/project/a.txt", "one\ntwo\n")
        val document = EditorFiles.read(rootfs, "/root/project/a.txt")

        EditorFiles.write(rootfs, "/root/project/a.txt", "one\ntwo\nthree\n", document.crlf, document.bom)

        assertFalse(document.crlf)
        assertFalse(document.bom)
        assertArrayEquals("one\ntwo\nthree\n".toByteArray(), File(rootfs, "root/project/a.txt").readBytes())
    }

    @Test
    fun 拒绝路径穿越与越界路径() {
        val traversal =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.resolve(rootfs, "/root/../../etc/passwd")
            }
        assertEquals(EditorFileError.OUTSIDE_ROOTFS, traversal.error)

        val dot =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.resolve(rootfs, "/root/./project/a.kt")
            }
        assertEquals(EditorFileError.OUTSIDE_ROOTFS, dot.error)
    }

    @Test
    fun 拒绝二进制与非法UTF8() {
        writeBytes("root/project/bin.dat", "abc\u0000def".toByteArray())
        val binary =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.read(rootfs, "/root/project/bin.dat")
            }
        assertEquals(EditorFileError.NOT_UTF8, binary.error)

        writeBytes("root/project/bad.txt", byteArrayOf(0xC3.toByte(), 0x28.toByte()))
        val invalid =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.read(rootfs, "/root/project/bad.txt")
            }
        assertEquals(EditorFileError.NOT_UTF8, invalid.error)
    }

    @Test
    fun 深层NUL也判定为二进制() {
        // NUL 出现在前 8 KiB 之后：旧实现只扫描前 8 KiB，会漏判；现全量扫描
        val bytes = ByteArray(EDITOR_MAX_BYTES / 2) { 'a'.code.toByte() }
        bytes[16_384] = 0.toByte()
        writeBytes("root/project/deep.dat", bytes)

        val error =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.read(rootfs, "/root/project/deep.dat")
            }
        assertEquals(EditorFileError.NOT_UTF8, error.error)
    }

    @Test
    fun 拒绝超大文件() {
        writeBytes("root/project/big.txt", ByteArray(EDITOR_MAX_BYTES + 1))

        val error =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.read(rootfs, "/root/project/big.txt")
            }
        assertEquals(EditorFileError.TOO_LARGE, error.error)
    }

    @Test
    fun 读取不存在或非普通文件给出对应错误() {
        val missing =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.read(rootfs, "/root/project/none.kt")
            }
        assertEquals(EditorFileError.NOT_FOUND, missing.error)

        File(rootfs, "root/project/dir.kt").mkdirs()
        val directory =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.read(rootfs, "/root/project/dir.kt")
            }
        assertEquals(EditorFileError.NOT_REGULAR, directory.error)
    }

    @Test
    fun 读写IO错误映射为IO_ERROR而非NOT_FOUND() {
        // 保存到一个「父目录」路径：文件不存在 → NOT_FOUND
        val missing =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.write(rootfs, "/root/project/none.kt", "x\n", false, false)
            }
        assertEquals(EditorFileError.NOT_FOUND, missing.error)

        // 保存到一个「目录」路径：是普通文件检查失败 → NOT_REGULAR
        File(rootfs, "root/project/someDir").mkdirs()
        val dir =
            assertThrows(EditorFileException::class.java) {
                EditorFiles.write(rootfs, "/root/project/someDir", "x\n", false, false)
            }
        assertEquals(EditorFileError.NOT_REGULAR, dir.error)

        // 真实写 IO 失败：mockito 拦截 FileOutputStream 构造器，stub write 抛 IOException，
        // 验证 write 的 catch(IOException) 映射为 IO_ERROR（而非误报 NOT_FOUND）。
        val realFile = File(rootfs, "root/project/real.kt")
        realFile.writeText("x\n")
        val construction =
            mockConstruction(FileOutputStream::class.java) { mock, _ ->
                doThrow(IOException("模拟写盘失败")).`when`(mock).write(any(ByteArray::class.java))
            }
        try {
            val io =
                assertThrows(EditorFileException::class.java) {
                    EditorFiles.write(rootfs, "/root/project/real.kt", "x\n", false, false)
                }
            assertEquals(EditorFileError.IO_ERROR, io.error)
        } finally {
            construction.close()
        }
    }

    private fun writeText(
        path: String,
        text: String,
    ) = writeBytes(path, text.toByteArray(StandardCharsets.UTF_8))

    private fun writeBytes(
        path: String,
        bytes: ByteArray,
    ) {
        val file = File(rootfs, path)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }

    private companion object {
        val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    }
}
