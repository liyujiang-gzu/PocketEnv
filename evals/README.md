# Evals —— 规格 / 评测 / 门禁 / 审查

> 由 eval-scaffold 生成并本地化。模式：**执行者**，语言：**Kotlin / Android**。

集成面遵循行业标准：

- **`AGENTS.md`**：指令入口（agents.md 开放标准），末尾引用 `EVALS.md`。
- **`EVALS.md`**：评测、门禁与质量检查约定。
- **MCP**：`evals/mcp.json` + `python3 evals/mcp_server.py`，把门禁暴露成工具。

另有一个与智能体无关的通用 CLI：`python3 -m evals`。

## 目录

- `tasks.yaml`：领域回归用例，断言定向跑 `app/src/test` 里的既有单测。
- `config.yaml`：echo 适配器、门禁阈值、确定性质量检查。
- `spec.lock`：规格指纹；防止智能体为过门禁而弱化评测集。
- `eval_engine/`：随项目 vendored 的评测引擎（评分/裁判/门禁/报告/MCP）。
- `__main__.py`：`python3 -m evals` 入口。
- `mcp_server.py` / `mcp.json`：MCP stdio 服务与清单。

> MCP 客户端命令用 `python3 evals/mcp_server.py`；不要指向 `eval_engine/mcp_server.py`（内部模块，不能直接启动）。

## 怎么用

1. 智能体改完代码，跑 `python3 -m evals gate`；`exit 0` 才算完成。
2. 门禁先跑质量检查（spotless / 许可清单 / 全量单测），再跑领域回归用例。
3. 新增真实失败场景时，在 `tasks.yaml` 加一条用例，人工批准后跑
   `python3 -m evals spec update` 更新规格锁。

## 常用命令

```bash
python3 -m evals gate                 # 门禁：exit 0 才算完成
python3 -m evals gate --no-quality    # 只跑领域回归用例
python3 -m evals gate --id R01-rootfs-download
python3 -m evals quality              # lint/test/许可/风格
python3 -m evals doctor               # 体检
python3 -m evals spec verify          # 校验规格未被改动
python3 -m evals spec update          # 人工批准规格变更后更新锁
python3 -m evals review               # 失败分诊
python3 -m evals mcp                  # 启动 MCP stdio 服务
```

## 关键原则

- 判定全部来自代码（`test_pass`），不使用 LLM 裁判。
- regression 掉分立即修；`risk: high` 一票否决。
- 生产/线上失败 → 沉淀为新的 regression 用例 → 同类错误不再复发。
