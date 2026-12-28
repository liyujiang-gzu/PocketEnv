<!-- eval-scaffold:evals -->
# EVALS.md — PocketEnv 的评测与门禁约定

> 本文件是编程智能体的评测与门禁约定，由仓库根 `AGENTS.md` 引用。
> 不维护任何智能体专属规则文件；工具入口统一走 MCP 或通用 CLI。

## 模式：执行者

PocketEnv 采用**执行者模式**：编程智能体改代码，然后跑门禁自证没弄坏东西。
被测对象不是智能体本身，而是这份代码库；断言直接复用 `app/src/test` 里的既有单测。

门禁由两部分组成：

1. **确定性质量检查**（`evals/config.yaml` 的 `quality.checks`）
   - `python3 -m unittest discover -s evals/tests -t . -q`：门禁自身单测（结果读取与汇总口径）；
   - `./gradlew :app:spotlessCheck`：Mulan PSL 版权头 + ktlint 风格；
   - `./gradlew :app:verifyLicenseReport`：第三方许可清单与打包依赖一致；
   - `./gradlew :app:testDebugUnitTest`：全量单元测试（JUnit + Robolectric）。
   任一 blocker 失败即停，不再跑用例。
2. **领域回归用例**（`evals/tasks.yaml`）
   - 每条用例对应一个领域（rootfs、Git、设置、许可、引导、终端/项目）；
   - **全量单测只执行一次**：用例不重复跑 Gradle，而是由
     `evals/check_test_report.py` 读取上面那次运行的 JUnit XML，校验指定测试类
     确实执行且通过；源码比结果新时判为过期并失败，防止 `--no-quality` 时读到陈旧结果；
   - 失败时能直接看出是哪个领域掉分，而不是「全量单测红了」；
   - `risk: high` 的用例一票否决，回归通过率必须 100%。

## 测试金字塔（分层说明）

`app/src/test` 当前约 108 个测试类 / 983 个 `@Test`，分为两层：

- **单测**：非 Robolectric 的纯 JVM 测试类，约 45 类，覆盖 model / 纯逻辑 / 脚本契约；
- **集成**：Robolectric（含 Compose UI）约 63 类，在 JVM 上跑 Android 框架，不碰真实设备/网络。

**E2E 层为 0，属有意缺口**：`app/src/androidTest` 无仪器化测试。原因与约束——

1. 全量单测冷启动已约 10 分钟（见上），真机/模拟器 E2E 会显著加时；
2. EVALS 门禁基于 `testDebugUnitTest` 的 JUnit XML 判读，**仪器化结果不在判读口径内**，补 E2E 对门禁贡献为 0，需另立通道；
3. 关键用户链路（引导安装 → 建项目 → 运行；浏览器×下载源配置 → 启动服务）目前无端到端保护，若后续确需端到端回归，按「只保留关键链路」补 1–2 条，并先解决上述两条约束。

## 完成定义（Definition of Done）

**你没“完成”，除非门禁退出码为 0。不许自报完成。**

```bash
python3 -m evals gate
echo "exit=$?"   # 0=可交付，非 0=不许停
```

`python3 -m evals` 等价于 `python3 -m evals gate`（默认命令）。
如果客户端支持 MCP，优先调用 `eval_gate` 工具。

冷启动（首次编译 + 全量 841 个单测）约 10 分钟；热运行（Gradle 守护进程已就绪）实测约 79 秒，
领域用例本身只读结果，合计约 2 秒。

## 工作循环

1. 先读规格：`evals/tasks.yaml`，理解每条用例守护的行为。
2. 只改被测代码（`app/src/...` 等）；不碰 `evals/` 下的规格文件。
3. 跑门禁。
4. `exit 0` → 可提交；`exit 1` → 按失败用例/检查项修；`exit 3` → 先修适配器/环境；`exit 4` → 规格被改动，停下找人确认。
5. 连续 5 轮仍不过 → 停止，报告失败用例、改动、卡点。不要硬凑。

### 接线：构建 debug 强制触发门禁

`assembleDebug` 已接线 `evalGate` 任务（见 `app/build.gradle.kts`）：构建 debug 前先跑
`python3 -m evals gate`，退出码非 0 即中断构建，不产出未过门禁的 debug 包。
因此**不能再用 `./gradlew assembleDebug` 绕过门禁**——它本身就是门禁的一部分。
本地手动跑门禁的命令不变（见「常用命令」）；门禁前置条件见 `docs/RID.md`。

迭代小技巧（**提交前仍必须跑完整门禁**）：

```bash
python3 -m evals gate --no-quality            # 只读上次全量结果跑领域用例（源码改动后会判过期）
python3 -m evals gate --id R03-git-workspace  # 只跑一条
python3 -m evals quality                      # 只跑确定性质量检查
```

## 铁律

1. **规格只读**：`evals/tasks.yaml`、`evals/config.yaml`、`evals/spec.lock`。
   - 不许删用例、放宽断言、改测试、mock 被测行为、硬编码期望输出。
   - 新增/调整用例属于规格变更，须人工批准后跑 `python3 -m evals spec update`。
2. **测试不可篡改**：不许为了让门禁变绿而修改/删除 `app/src/test` 下的断言；
   修 bug 应改被测代码，测试失败先确认是回归还是用例本身过时。
3. **高风险零违规**：`risk: high` 一票否决。
4. **不绕过门禁**：不许用 `--no-spec-check`、`--allow-spec-change` 或改 GitHub Actions 流水线过关。

## 适配器说明

`evals/config.yaml` 的 `agent.mode` 为 `echo`：执行者模式不需要调用外部 Agent，
echo 适配器只回显 `case.input` 以满足 7 字段契约（`text/tool_calls/trace/steps/tokens/latency_ms/cost_usd`）。
所有判定都来自 `assertions` 里的 `test_pass`，不依赖适配器输出。

## 新版引擎能力（coding profile）

当前引擎（`eval_engine/`，2.1.0）在保留执行者模式的同时，补上了被测系统模式所需的用例生命周期。
PocketEnv 目前仍走执行者模式，不启用下面这些能力；需要时可在 `evals/tasks.yaml` 里按 case 声明。

- **被测系统模式**：把编程智能体本身当被测对象，每个 case 一个独立 workspace，
  隐藏测试、diff 范围、sandbox、pass@k 决定它到底能不能写对代码。
- **case 生命周期**：
  - `setup`：在 Agent 运行前创建工作区（`git worktree` 或临时副本）；
  - `after`：Agent 结束后、评分前放入 hidden tests 或 fixtures；
  - `teardown`：清理工作区，失败只告警，不改变评分；
  - `test_pass`、`file_exists`、`file_contains` 默认在该 case 的 workspace 里执行；
  - 环境变量：`EVAL_WORKSPACE`、`EVAL_ROOT`、`EVAL_CASE_ID`。
- **diff 范围**：`git_diff_scope` 检查改动文件，越界或改测试直接失败。
- **hidden tests**：不放进 Agent 可见的 workspace，Agent 结束后才放入。
- **安全护栏**：用容器或沙箱跑被测智能体，关网络、非 root、限 CPU/内存/时间、不挂密钥；
  禁止 `git push`、`rm -rf`、发布包、改 CI。
- **`check_test_report.py` 新参数**：默认适配 Android/Gradle，其他测试栈可用
  `--results` 指定 JUnit XML 目录、`--source` 指定源码路径（可重复），用于判断结果是否过期。

## 与 GitHub Actions 的关系

`.github/workflows/build.yml`（GitHub Actions）在 push 到 `main` 与 PR 时执行：
Lint → 全量单测 → 构建 debug APK。构建 debug 时 `assembleDebug` 已强制触发评测门禁
（`python3 -m evals gate`），门禁失败即中断构建，故流水线不再单独执行门禁 step。
Gitea / Forgejo 使用同内容的 `.gitea/workflows/build.yml`，runner 要求写在文件头注释里。

- 门禁由 `assembleDebug → evalGate` 触发，复用流水线早先的全量单测结果（Gradle 判
  UP-TO-DATE），额外覆盖 spotless、许可清单、门禁自测与领域回归用例；
- 两条流水线都用 `actions/setup-python` 固定 Python 3.12，再安装 `evals/requirements.txt` 的 PyYAML；
- 报告以 `eval-report` artifact 上传（`eval_reports/`），上传步骤在构建 debug APK 之后，
  确保拿到门禁刚产出的报告；
- 改动 `evals/tasks.yaml` 或 `evals/config.yaml` 的 PR 必须带 **`spec-change` 标签**
  才能通过 Spec change guard，防止智能体自改用例后重算 `spec.lock` 绕过门禁。
  标签由维护者审查后添加；若 Gitea 版本不提供 PR 标签上下文，用仓库审批规则替代。

## 常用命令

```bash
python3 -m evals gate                  # 门禁（默认跑全部）
python3 -m evals gate --type regression    # 只跑回归
python3 -m evals run --type capability     # 只跑能力用例（当前没有）
python3 -m evals doctor                # 体检：配置/适配器/规格锁
python3 -m evals review                # 失败分诊
python3 -m evals quality               # lint/test/许可/风格
python3 -m evals spec verify           # 校验规格未被改动
python3 -m evals spec update           # 仅人工批准后更新规格锁
python3 -m evals mcp                   # 启动 MCP stdio 服务
```

## MCP 工具

客户端注册 `evals/mcp.json` 后可直接调用：

> MCP 入口是 `python3 evals/mcp_server.py`；不要指向 `eval_engine/mcp_server.py`（内部模块）。

- `eval_gate`、`eval_run`、`eval_quality`、`eval_list_cases`、`eval_explain`、`eval_review`、`eval_spec_verify`、`eval_doctor`。

`eval_gate` 返回 `ok=false` 时，按失败明细修复，不要声称完成。

## 目录

```text
evals/
├── tasks.yaml        # 规格：领域回归用例（读取全量单测的 JUnit XML）
├── config.yaml       # 适配器(echo)、门禁阈值、质量检查
├── spec.lock         # 规格指纹（只读）
├── check_test_report.py  # 领域用例的结果读取与过期校验
├── tests/            # 门禁自身单测（stdlib unittest）
├── eval_engine/      # vendored 评测引擎 2.1.0（capability 空集显示 — 的本地补丁）
├── __main__.py       # python3 -m evals 入口
├── mcp_server.py     # MCP stdio 服务
└── mcp.json          # MCP 清单
eval_reports/         # 门禁报告（JSON/Markdown/JUnit/SARIF，已 gitignore）
```

## 门禁本身坏了怎么办

先跑 `python3 -m unittest discover -s evals/tests -t . -q` 看门禁自身是否完好，
再跑 `python3 -m evals doctor`，把输出和失败用例如实报告给人。
不要删门禁、改 GitHub Actions 流水线、改规格锁来绕过。修门禁是人的决定，不是智能体的捷径。
