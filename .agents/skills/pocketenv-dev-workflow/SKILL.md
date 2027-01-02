---
name: pocketenv-dev-workflow
description: "Use when 在 PocketEnv 仓库中处理需要修改代码、配置或文档的任务，尤其是新功能、缺陷修复、重构、UI/持久化/依赖变更，或用户要求按仓库流程完成开发、审查、提交、合入时；不适用于纯只读问答。"
---

# PocketEnv 完整开发闭环

## 概述

每次任务走完规格驱动闭环：**澄清确认 → 工作树 → 测试先行 → 最少实现 → 验证门禁 → 提交 → 审查修复 → 合入清理**。证据优先、最小 diff、长期行为契约；违反字面即违反精神。用户明确指令优先，但不得以“很急/简单/已手动测/下次补”跳过质量门禁、混入无关改动或擅自推送。权威规则见 `AGENTS.md`、`docs/RID.md`、`EVALS.md`；冲突时上报用户。

## 0. 判定档位与登记待办

1. **豁免判定**：纯文档/配置、单文件且不涉逻辑的小改可跳过“计划确认”和“TDD/工作树”，仍须「实现 → 验证 → 提交」；其余功能、缺陷、重构、多文件改动不得走豁免。
2. **需求拿不准先问**：存在不可逆操作、新重型依赖、核心数据模型变化、系统架构影响或外部接口/兼容性影响时，必须用 `question` 工具澄清，展示选项与影响后再决定。
3. **待办**：实质性代码修改、复杂分析或长任务前，在 `TODO.md` 记录未完成项；`git commit` 前移除已完成项，`TODO.md` 只保留未完成项。

## 1. 需求澄清与计划确认

- 先读规格、架构与现有代码，用证据摸清现状；查 `docs/HLD.md`、`docs/RID.md`、`EVALS.md` 及目标模块测试。
- 涉及新功能或需求不清时，产出并请求确认：目标/非目标与可观察行为；DDD 领域边界/模型归属；测试契约（含错误/边界）；影响文件、验证命令与风险；界面先给文字草图。
- **用户确认计划后**再写代码（文档豁免除外）。用户一次性明确授权自主完成时，可复述计划后连续执行不再逐步打断，但不得借此跳过隔离、TDD、验证或审查门禁。

## 2. 工作树隔离

- 需要写代码时，开始修改前在 `.agents/worktrees/<name>` 创建独立工作树与分支，例如：
  ```sh
  git worktree add .agents/worktrees/<name> -b feat/<scope> main
  ```
- 不在主工作区直接改代码；绝不覆盖、暂存或提交用户已有的未提交改动。动手前与提交前都用 `git status --short` 逐项核对。
- 工作树内所有 Gradle 命令必须加 `--no-configuration-cache`，否则会复用主仓库配置缓存并产生假绿。

## 3. 测试先行（TDD）

1. **先写失败测试**：从长期行为契约命名/断言（不按本次 diff）；确认实现前失败。禁止墓碑断言：删功能就删用例，负向断言仅用于契约要求“不允许出现”的约束。测试不得访问外部服务，数据库用内存/嵌入式实现（如 Room `inMemoryDatabaseBuilder`）；遵循金字塔（大量单元 + 适量集成 + 少量 E2E），覆盖主要路径、错误、边界与恢复/并发风险。
2. **写最少实现**：决策阶梯 YAGNI → 复用 → 标准库 → 原生平台 → 已有依赖 → 一行 → 最少可工作代码。
3. **约束**：魔法数字/字符串用常量或枚举；注释跟随文件风格（无则中文）；按关注点拆分，单文件近 800 行警惕过载；不引入未要求抽象/依赖；删除优于添加。
4. **同步活文档**：涉及架构/命令/测试约定时更新 `docs/HLD.md`、`docs/RID.md`、`PRODUCT.md` 等。

## 4. 验证门禁

- OS 命令：Linux/WSL/macOS 用 Bash `&&`；Windows 用 PowerShell `;` 并检查 `$LASTEXITCODE`。
- **在改动所在工作树内执行**；先定向，再跑改动模块检查；`--tests` 子包写完整包路径。全量或 >5 分钟慢验证先征得用户同意。
- 本仓门禁（以 `docs/RID.md`、`EVALS.md` 为准）：
  ```sh
  ./gradlew --no-configuration-cache :app:testDebugUnitTest --tests '<完整包名或模式>'
  ./gradlew --no-configuration-cache :app:spotlessCheck :app:verifyLicenseReport
  ```
  - 依赖变化提交更新后的 `app/gradle.lockfile`（`./gradlew --no-configuration-cache :app:dependencies --write-locks`）。
  - `site/` 改动跑 `cd site && npm run lint`（pre-commit 亦检查）；按 `docs/RID.md` 补前端测试/构建。跨子项目逐一校验，提交前跑完整门禁。
- 禁止跳过校验、静默忽略错误、用 TODO/注释掩盖报错；确定性失败不盲目重试（瞬时最多 1 次并记录）。失败报告证据、根因与下一步。

## 5. 提交与审查

1. **提交前自检**：`git status --short`、`git diff --check`、`git diff` 无调试残留；只显式 `git add <path...>`，禁止 `git add -A`/`.`；不扫入用户改动、secrets、`.env`、`site/node_modules` 等无关文件。
2. **格式**：Conventional Commits `type(scope): 20 字以内中文描述`；按可独立编译的最粗边界拆分；完成项移出 `TODO.md`。提交须通过 `.githooks/pre-commit`（spotless + site lint）。
3. **审查**：验证后主动询问是否触发可用审查（`/brooks-review` 或等价审查；不可用则显式标注并请用户确认手动审查 diff）。
4. **审查闭环**：发现逐条修复 → 重跑相关测试与门禁 → 复审确认关闭；未闭环不得宣称完成，按审查技能记录报告/历史。

## 6. 合入主分支与清理

- **push 必须用户明确确认**；合并也需用户确认，优先 `git merge --no-ff`，不用 `rebase`。
- 主工作区有用户未提交改动：仅 `git stash push -m "..." -- <相关文件>` → merge → `git stash pop`；冲突最小解决（保留用户语义与合并所需 import）并跑测试；确认用户改动仍以未提交修改存在，绝不混入提交。
- 合并后清理：
  ```sh
  git worktree remove .agents/worktrees/<name>
  git branch -d feat/<scope>
  ```
  未跟踪软链等先核归属再清理；未经确认禁止 `rm -rf` 或破坏性清理用户数据/生产数据。
- 最终汇报提交/合并 hash、验证命令与结果、审查闭环、清理结果与推送状态（未确认=未推送）。

## 常见借口与反驳

| 借口 | 现实 |
|---|---|
| “太急/很简单，先写代码后补测试” | 先写测试再实现是门禁；后写测试只是描述现有实现，无法证明契约。 |
| “我已经手动测过了” | 手工证据不可回归；必须留下可重复自动测试与门禁回执。 |
| “直接改 main 省得开工作树” | 非豁免改动必须隔离 worktree，避免污染用户现场与产生不可追溯提交。 |
| “worktree 里跑测试不用加参数” | 不加 `--no-configuration-cache` 会复用主仓库缓存，测试的是主仓库源码，出现假绿。 |
| “用户未提交文件顺手一起提交/清掉” | 用户现场是禁区；只显式 add 本次文件，合并需 stash-merge-pop 并还原用户改动。 |
| “审查意见先欠着，下次再修” | 审查发现未修完并复审不得算完成；修复后必须重跑门禁。 |
| “先 push 再说，用户会理解的” | 未经确认严禁 push；推送前必须征求明确同意。 |
| “清理时 `rm -rf` 最快” | 破坏性操作需确认；worktree 用 `git worktree remove` + `git branch -d`。 |

## 红线：停下来重新开始

- 非豁免改动未确认计划就实现，或未建工作树直接改主分支。
- 先写实现再补测试、测试访问外部服务、按本次改动命名或写墓碑断言。
- 跳过 spotless/许可校验/测试门禁，或把“局部通过”当“全部验证”。
- `git add -A`/`git add .`、把用户未提交改动或无关文件纳入提交。
- 审查发现未修复/未复审就宣称完成。
- 未经确认 push、force push、rebase 合入或破坏性清理。

详细逐步清单与交付报告模板见 [references/checklist.md](references/checklist.md)。
