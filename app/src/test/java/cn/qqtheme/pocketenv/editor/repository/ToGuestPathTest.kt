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
package cn.qqtheme.pocketenv.editor.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/** 路径拼接助手：「仓库根 + 相对路径 → guest 绝对路径」的唯一出口。 */
class ToGuestPathTest {
    @Test
    fun 拼接规则() {
        // 常规：根与相对路径均不带斜杠
        assertEquals("/root/work/demo/src/main.kt", ToGuestPath.join("/root/work/demo", "src/main.kt"))
        // 根带尾斜杠
        assertEquals("/root/work/demo/src/main.kt", ToGuestPath.join("/root/work/demo/", "src/main.kt"))
        // 相对路径带前导斜杠
        assertEquals("/root/work/demo/src/main.kt", ToGuestPath.join("/root/work/demo", "/src/main.kt"))
        // 两端都带斜杠
        assertEquals("/root/work/demo/src/main.kt", ToGuestPath.join("/root/work/demo/", "/src/main.kt"))
        // 多级嵌套
        assertEquals("/a/b/c/d.txt", ToGuestPath.join("/a/b", "c/d.txt"))
    }
}
