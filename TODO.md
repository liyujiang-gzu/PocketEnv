# 待办

## 阶段一：全部 Java 主代码迁 Kotlin ✅（已全量绿门通过）
- [x] util 层 11 个 / runtime 层 7 个 / ui 层 3 个 / provider 1 个 / 入口 2 个
- [x] 全量测试 + lint + spotless 绿门通过（103 测试全绿）
- [x] 恢复 main 合并时丢失的隐私同意弹窗功能

## 阶段二：完整 MAD 范式重构（进行中）
- [x] util/Async 移除，Proot/SshManager 改守护线程
- [ ] 三个胖 Activity 拆 ViewModel + StateFlow（薄 Activity + UDF）
- [ ] Repository 抽象数据源（mirror/tool/git/ssh/update 等）
- [ ] SharedPreferences 替换为 Jetpack DataStore（Preferences 版）
      - 现有 5 处使用点：ProjectActivity 工作区 / SettingsActivity gen-image+MCP /
        SshManager / ConsentSection / SafAccess
      - 方案：dataStore 扩展 + Flow + edit{}，依赖 datastore-preferences
- [ ] 补回 Java→Kotlin 迁移删除的测试（已恢复 23 个测试文件，含 ViewModel
      同步状态；剩余为旧 Activity/Compose 交互，多已由新 ui/compose 结构测试覆盖）
- [ ] 全量测试 + lint + spotless 绿门
