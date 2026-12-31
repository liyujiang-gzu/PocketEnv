# 待办

> PocketEnv OpenCore 落地实施清单。方案见 `docs/reports/android-open-core.md`（单 APK + 接口隔离 + 激活码 + proot 默认/按需下载 + 可插拔引擎，tawcroot 优先候选）；调研见 `docs/reports/android-linux-runtimes.md` v2。
> 归属：**OSS 仓**只含接口与 OSS 默认实现；**激活码（校验/公钥/持久化/输入 UI）归闭源 Pro 模块 `pro-license`**，不写进开源仓。
> 完成项在 `git commit` 前移除。

## 代码审查修复（Brooks-Lint Review Fixes）

- [x] R5 Critical: Dependency Disorder — ACP 层依赖 runtime 容器层，引入 `ProcessStarter` 接口解耦
- [x] R1 Warning: `onDispatchStart` 拆分为私有函数（验证、创建会话、收集事件、错误处理）
- [x] R1 Warning: `DispatchContent` 拆分为独立 composable（项目选择器、智能体选择器、动作栏、事件列表、事件行）
- [x] R4 Suggestion: 删除未使用的 `AcpAgentSession.spawn()`（仅保留 `spawn` with ProcessStarter）
- [x] R3 Warning: `ACP_AGENT_IDS` 去重复化，改为从 `TOOL_COMMAND_SPECS` 派生
- [ ] R6 Warning: 引入 `DispatchController` 封装状态机（Idle/Spawning/Running/Finished/Error），`ProjectController` 仅委托
- [ ] T5 Suggestion: 新增 `AcpAgentSessionTest`（正常握手、prompt 事件、握手失败、进程异常、close 释放）
- [ ] T4 Suggestion: `RecordingCallbacks` 改用 `mockk` 验证调用次序（可选）

## 派活 tab 接入 opencode / dsh 的 ACP ✅

## P1 激活码校验（闭源 Pro：`pro-license`，P4 建仓后落地）

- [ ] 1.1 离线签名验签：激活码 = `payload + Ed25519/ECDSA 签名`，公钥内嵌（私钥在签发机）
- [ ] 1.2 签发工具（仅私钥机可用，不入库、不提交）
- [ ] 1.3 在线校验可选分支（网络 + 吊销/过期策略）
- [ ] 1.4 测试：合法/篡改/过期/错误 product/重复激活
- [ ] 1.5 激活码输入 UI + 校验入口（Pro 实现 `ProFeature` 时提供；OSS 侧只弹「看专业版」引导）
- [ ] 1.6 DataStore 持久化：授权态 + 激活码 SHA-256 哈希 + 激活时间（不存明文、不引 `EncryptedSharedPreferences`）

## P2 proot 升级 + 按需下载（现单 APK，GPL 合规 B 已定）

- [ ] 2.1 proot `.91→.105`：可复现构建（NDK clang + talloc + `libandroid-shmem`，pin tag + 源码；顺带落实 GPL 源码提供义务）
- [ ] 2.2 真机基准：`find`/`tar`/`git status`/`apt install`/Gradle 构建，同机 `.91` vs `.105`
- [ ] 2.3 proot 从 `jniLibs` 移出 → 按需下载：`filesDir` 专用目录 + SHA256 + `chmod` + 缓存；`bin`+`loader` 成对下载（同 `.deb`，`LOADER_ADDRESS` 匹配）
- [ ] 2.4 seccomp 自检：`PROOT_VERBOSE=1` 抓 `ptrace acceleration` 一行，未生效提示/上报（防静默降级）
- [ ] 2.5 回归：退出码 `128+N`（`ensureSuccess`/UI Ctrl+C 别误报错误）、`--link2symlink`、`.l2s` 备份
- [ ] 2.6 真机 SELinux 应用域 exec 复核（`untrusted_app → app_data_file`）
- [ ] 2.7 `RuntimeEngine` 注册表 + 各引擎下载器框架（镜像 `RootfsDownloader`）

## P2b tawcroot spike（并行，优先于 Cortex）

- [ ] 2b.1 tawcroot 下载 + argv 适配（`Proot.kt` 指向 tawcroot 试跑 Node/apt）
- [ ] 2b.2 真机门禁：JDK/Gradle/aapt2/apt/sshd + 16KB 页 + **`close_range`（NR 436）坑**（Android 11 静默杀进程，`wmww/tawc` #14）
- [ ] 2b.3 同机横评 tawcroot vs proot `.105`（`find`/`tar`/`git`/`apt install`/Gradle）
- [ ] 2b.4 通过才把 tawcroot 开放为专业版候选；否则 Cortex 后备（P3）

## P3 Cortex 后备 + 引擎切换（现单 APK）

- [ ] 3.1 `Runtime` 抽象 + `CortexRuntime`（仅当 2b 失败才启动；真机验 `javac`+Gradle+`aapt2`+`apt`+`sshd`+16KB）
- [ ] 3.2 `RuntimeProvider`（默认 PROOT，DataStore）+ 失败回退（所选引擎探测失败 → 自动回退 proot）
- [ ] 3.3 Cortex 接入（63–100 人日）——**仅当 tawcroot 不达标**才做

## P4 接口隔离 + 双仓 + 最终 APK

- [ ] 4.1 抽 `:core`/`:runtime`（`ProFeature`/能力接口 + `RuntimeEngine` + OSS 默认实现；无闭源实现）
- [ ] 4.2 建 `pocketenv-pro` 仓：`includeBuild("../pocketenv-oss")` 源码依赖 + `pro-license`/`pro-runtime`/`pro-features`
- [ ] 4.3 组装最终 APK（同 AppId）+ 防泄漏 Checklist（OSS CI 断言无 `pro-*`、R8 混淆、AAR/闭源码不上传开源仓）

## P5 占位 APK + 发布（可选）

- [ ] 5.1 OSS 仓独立构建无闭源代码占位 APK（开源校验/纯开源分发）
- [ ] 5.2 发布说明（开源版 vs 专业版，侧载 Gitee/GitHub）

## 跨任务约束

- **aapt2 公共约束**：任何引擎跑 Gradle 需 arm64 aapt2 覆盖（`android.aapt2FromMavenOverride`），与运行时无关，进 2.2/2b.2/3.1 的 P0。
- **versionCode**：单 APK 维持 8 位；拆双 APK 才扩 9 位（`YY·MM·RRRR·V`）。
- **文案同步**（随相关任务）：`PRODUCT.md` Star 解锁 → 激活码；proot ptrace 取舍 → 可切换引擎；`pro_guide_message` 阈值 → 激活码；专业版「运行时引擎」设置项。
