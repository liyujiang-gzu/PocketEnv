# Evals

> 由 eval-scaffold 生成并本地化。模式：**执行者**，语言：**Kotlin / Android**。

评测、门禁、质量检查的约定与全部命令以仓库根 **`EVALS.md`** 为唯一来源，这里只记安装与目录。

## 安装

```bash
python3 -m pip install -r evals/requirements.txt   # 唯一依赖 PyYAML
```

## 目录

- `tasks.yaml`：领域回归用例，读取全量单测的 JUnit XML（不重复执行 Gradle）。
- `config.yaml`：echo 适配器、门禁阈值、确定性质量检查。
- `spec.lock`：规格指纹；防止智能体为过门禁而弱化评测集。
- `check_test_report.py`：领域用例的结果读取与过期校验脚本（附 `tests/` 自测）。
- `eval_engine/`：vendored 评测引擎 2.1.0。
- `__main__.py`：`python3 -m evals` 入口。
- `mcp_server.py` / `mcp.json`：MCP stdio 服务与清单。

> MCP 客户端命令用 `python3 evals/mcp_server.py`；不要指向 `eval_engine/mcp_server.py`（内部模块，不能直接启动）。

## 引擎本地补丁

vendored 引擎在上游基础上只有一处行为修正：`capability_pass_rate` 在**没有 capability 用例**时返回 `null`，
报告显示 `—`（上游会显示 100%，把“未评估”误读成“全通过”）。
升级引擎时需保留该补丁，或同步给上游。
