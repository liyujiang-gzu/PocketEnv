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
package cn.qqtheme.pocketenv.acp

import java.io.File
import java.lang.ProcessBuilder

/**
 * 进程启动器接口：解耦 ACP 层与具体的运行时环境（proot / 桌面 / 测试）。
 *
 * <p>ACP 层只关心 stdio JSON-RPC 连接，不应关心 proot / cortex / tawcroot 等
 * 运行时的启动细节。各运行时实现此接口，ACP 层仅依赖接口。
 */
interface ProcessStarter {
    /**
     * 在指定工作目录启动命令，返回已启动的进程（stdin/stdout/stderr 已连接管道）。
     *
     * @param command  完整 shell 命令（含参数），如 `"dsh --profile acp"` 或 `"/path/to/opencode acp"`
     * @param cwd      工作目录（guest 绝对路径，如 `/workspace/project`）
     * @return 已启动的进程，stdin/stdout/stderr 已重定向到管道
     * @throws IOException 启动失败
     */
    fun start(command: String, cwd: String): Process
}