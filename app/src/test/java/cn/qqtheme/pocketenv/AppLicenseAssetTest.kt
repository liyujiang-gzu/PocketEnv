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
package cn.qqtheme.pocketenv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

/**
 * 应用内「源码许可协议」页读取的是 {@code assets/licenses/MulanPSL-2.0.txt}，
 * 该文件是从仓库根 {@code LICENSE} 拷贝来的。此测试防止两份文本漂移。
 */
class AppLicenseAssetTest {
    @Test
    fun `应用许可资产与仓库 LICENSE 一致`() {
        val asset = find("src/main/assets/licenses/MulanPSL-2.0.txt", "app/src/main/assets/licenses/MulanPSL-2.0.txt")
        val license = find("../LICENSE", "LICENSE")

        assertTrue("缺少应用许可资产 assets/licenses/MulanPSL-2.0.txt", asset.isFile)
        assertTrue("缺少仓库根 LICENSE", license.isFile)

        val assetText = read(asset)
        val licenseText = read(license)
        assertTrue("许可文本不应为空", assetText.trim().isNotEmpty())
        assertEquals("assets 中的许可文本与仓库 LICENSE 不一致，请重新拷贝", licenseText, assetText)
    }

    /** 读文本并把行尾统一成 LF：两文件的行尾可能因 git 规范化不同而不同。 */
    private fun read(file: File): String = String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n")

    /** 单元测试工作目录可能是模块目录或仓库根，按候选路径依次查找。 */
    private fun find(vararg candidates: String): File {
        for (path in candidates) {
            val file = File(path)
            if (file.isFile) return file
        }
        return File(candidates[0])
    }
}
