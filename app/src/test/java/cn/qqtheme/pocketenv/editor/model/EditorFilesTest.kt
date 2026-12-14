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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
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
        assertEquals(Language.KOTLIN, EditorFiles.languageOf("Main.kt"))
        assertEquals(Language.JAVA, EditorFiles.languageOf("Main.java"))
        assertEquals(Language.PYTHON, EditorFiles.languageOf("main.py"))
        assertEquals(Language.TYPESCRIPT, EditorFiles.languageOf("index.ts"))
        assertEquals(Language.REACT_TSX, EditorFiles.languageOf("App.tsx"))
        assertEquals(Language.GO, EditorFiles.languageOf("main.go"))
        assertEquals(Language.RUST, EditorFiles.languageOf("lib.rs"))
        assertEquals(Language.YAML, EditorFiles.languageOf("config.yml"))
        assertEquals(Language.GRADLE, EditorFiles.languageOf("build.gradle"))
        assertEquals(Language.TEXT, EditorFiles.languageOf("LICENSE"))
    }

    @Test
    fun 读取时统一为LF并识别BOM() {
        writeBytes("root/project/Main.kt", BOM + "fun main()\r\nprintln(1)\r\n".toByteArray())

        val document = EditorFiles.read(rootfs, "/root/project/Main.kt")

        assertEquals("fun main()\nprintln(1)\n", document.text)
        assertTrue(document.crlf)
        assertTrue(document.bom)
        assertEquals(Language.KOTLIN, document.language)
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
