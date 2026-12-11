# 待办

- [ ] 移除仪器化测试（androidTest）
      - 因条件有限（无真机/arm64 模拟器跑 connectedDebugAndroidTest）彻底移除：
        删 4 个 androidTest 源文件 + build.gradle.kts 依赖/testInstrumentationRunner +
        libs.versions.toml 孤儿引用 + .editorconfig 段 + RID 文档小节

## 阶段二：完整 MAD 范式重构（进行中）
- [x] util/Async 移除，Proot/SshManager 改守护线程
- [x] 三个胖 Activity 拆 ViewModel + StateFlow（薄 Activity + UDF；TerminalActivity 剩余为 widget 胶水，判定已达标）
- [x] Repository 抽象数据源（mirror/tool/git/ssh/update 等）
      - 阶段二-I：ProjectRepository 收口扫描/Agent/git/构建/克隆/模板等脚本，项目动作编排下沉 ProjectViewModel
      - 阶段二-I-2：repository 改可替换字段（@JvmField var + open 方法）+ ProjectOrchestrationTest 7 例覆盖动作编排链
      - Onboarding 流式安装脚本已并入 OnboardingRepository（见 D1-A）
- [x] SharedPreferences 替换为 Jetpack DataStore（Preferences 版）
      - 5 处使用点全部迁移：ProjectActivity 工作区 / SettingsActivity gen-image+MCP /
        SshManager / ConsentSection / SafAccess，统一经 Prefs 中枢 suspend 读写
- [x] 补回 Java→Kotlin 迁移删除的测试（已恢复 23 个测试文件，含 ViewModel
      同步状态；本次补回 RootfsSourcesTest 2 例 + RootfsSetupTest 3 例；
      其余旧 Activity/Compose 交互多已由新 ui/compose 结构测试覆盖，Async 已移除，
      Proot 真进程/终端键盘类不适合单测）
- [x] 全量测试 + lint + spotless 绿门（368 用例、lint 0 issue、spotlessCheck 通过）
- [x] jscpd 重复检测扫描（main 源码 8.1% 重复，其中绝大多数为 MulanPSL 版权头样板；
      余下 24 对多为有意惯用/共享前缀异尾/结构相似，未发现需拆的高价值重复）

## brooks-health 修复（分步推进中）
- [x] T1：ProjectGitCommitTest 补 Git 提交/日志校验聚焦单测（已完成并入）
- [x] D2：拆分 SettingsActivity/ProjectActivity 长方法（showConsent 下沉；onCreate 32 行视为达标）
- [x] D1：god class 业务逻辑下沉 ViewModel（后续）
      - D1-A：新建 OnboardingViewModel + OnboardingRepository，安装流程 setup 协程从 OnboardingFlow 迁入
            （tools/opencode 流式安装、源选择/取消/重试/完成；Activity 只留 Compose 挂载、系统意图跳转与薄转发；
             ProjectViewModel 与 OnboardingViewModel 共享 installUi；OnboardingViewModelTest 10 例）
