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
package cn.qqtheme.pocketenv.shared.ui

/**
 * Git 抽屉动作键：生产端（抽屉按钮）与消费端（项目台/终端 Controller 的 `when`）共用。
 *
 * <p>键值同时用于测试标识 `git_action_<key>`，改名会牵动 UI 测试，故只集中定义、不改值。
 */
internal object GitDrawerAction {
    const val REFRESH = "refresh"

    /** 进入设置页环境分区并展开 Git 配置卡。 */
    const val SETTINGS = "settings"
    const val COMMIT = "commit"
    const val PULL = "pull"
    const val PUSH = "push"
    const val LOG = "log"
}
