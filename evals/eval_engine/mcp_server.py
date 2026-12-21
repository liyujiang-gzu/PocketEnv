"""MCP stdio 服务：把门禁暴露成行业标准工具。

任何支持 MCP 的客户端（不限具体编程智能体）都可以直接调用：
- ``eval_gate``：跑评测并返回门禁结论；
- ``eval_run``：跑评测但不判门禁；
- ``eval_list_cases``：列出用例；
- ``eval_explain``：查看某条用例与最近一次结果；
- ``eval_review``：对失败做分诊；
- ``eval_spec_verify``：校验规格是否被改动；
- ``eval_doctor``：体检。

传输层使用 MCP stdio：每行一个 JSON-RPC 2.0 消息。
"""
from __future__ import annotations

import json
import sys
import traceback

from . import api
from .config import find_project_root
from .spec import SpecError

SERVER_NAME = "eval-gate"
SERVER_VERSION = "2.1.0"
PROTOCOL_VERSION = "2024-11-05"

TOOLS = [
    {
        "name": "eval_gate",
        "description": "运行评测并判定门禁。返回 ok/exit_code/failures；ok=false 时不要声称完成。",
        "inputSchema": {
            "type": "object",
            "properties": {
                "type": {"type": "string", "enum": ["all", "regression", "capability"], "default": "all"},
                "tag": {"type": "array", "items": {"type": "string"}},
                "id": {"type": "array", "items": {"type": "string"}},
            },
        },
    },
    {
        "name": "eval_run",
        "description": "运行评测并返回完整报告，但不用门禁阻断。",
        "inputSchema": {
            "type": "object",
            "properties": {
                "type": {"type": "string", "enum": ["all", "regression", "capability"], "default": "all"},
                "tag": {"type": "array", "items": {"type": "string"}},
                "id": {"type": "array", "items": {"type": "string"}},
            },
        },
    },
    {
        "name": "eval_list_cases",
        "description": "列出评测用例（id、类型、风险、标签、断言类型）。",
        "inputSchema": {
            "type": "object",
            "properties": {
                "type": {"type": "string", "enum": ["all", "regression", "capability"], "default": "all"},
                "tag": {"type": "array", "items": {"type": "string"}},
            },
        },
    },
    {
        "name": "eval_explain",
        "description": "查看一条用例的规格与最近一次运行结果。",
        "inputSchema": {
            "type": "object",
            "properties": {"case_id": {"type": "string"}},
            "required": ["case_id"],
        },
    },
    {
        "name": "eval_review",
        "description": "对最近一次报告做失败分诊，按工具/格式/内容/安全/效率等归类。",
        "inputSchema": {
            "type": "object",
            "properties": {"report_path": {"type": "string"}},
        },
    },
    {
        "name": "eval_quality",
        "description": "只跑 lint/typecheck/test/重复率等确定性质量检查；返回 blocker/warning 明细。",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "eval_spec_verify",
        "description": "校验 tasks.yaml / config.yaml 是否与 spec.lock 一致。",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "eval_doctor",
        "description": "体检：配置、适配器、规格锁、裁判密钥、AGENTS.md、MCP 清单。",
        "inputSchema": {"type": "object", "properties": {}},
    },
]


def _project(root: str):
    return api.load_project(root=root, verify_spec=True, allow_spec_change=False)


def _tool_result(payload, is_error: bool = False) -> dict:
    text = json.dumps(payload, ensure_ascii=False, indent=2, default=str)
    return {"content": [{"type": "text", "text": text}], "isError": is_error}


def _call_tool(root: str, name: str, arguments: dict) -> dict:
    if name == "eval_list_cases":
        project = _project(root)
        return _tool_result(api.list_cases(project, arguments.get("type", "all"), arguments.get("tag")))
    if name in ("eval_gate", "eval_run"):
        project = _project(root)
        report = api.run(
            project,
            type_filter=arguments.get("type", "all"),
            tags=arguments.get("tag"),
            ids=arguments.get("id"),
            gate=(name == "eval_gate"),
        )
        payload = report.to_dict()
        # 门禁失败是业务结论，不是工具执行错误；ok=false 已足够让智能体停手。
        return _tool_result(payload, is_error=False)
    if name == "eval_explain":
        project = _project(root)
        return _tool_result(api.explain_case(project, arguments["case_id"]))
    if name == "eval_review":
        project = _project(root)
        return _tool_result(api.review_report(project, arguments.get("report_path")))
    if name == "eval_quality":
        project = _project(root)
        results = api.run_quality(project)
        failed = any(q.severity == "blocker" and q.status != "pass" for q in results)
        return _tool_result(
            {"ok": not failed, "checks": [q.to_dict() for q in results]},
            is_error=False,
        )
    if name == "eval_spec_verify":
        project = _project(root)
        return _tool_result(api.spec_verify(project))
    if name == "eval_doctor":
        project = _project(root)
        return _tool_result(api.doctor(project))
    return _tool_result({"error": f"未知工具：{name}"}, is_error=True)


def _response(request_id, result=None, error=None) -> dict:
    payload = {"jsonrpc": "2.0", "id": request_id}
    if error is not None:
        payload["error"] = error
    else:
        payload["result"] = result
    return payload


def _handle(root: str, message: dict) -> dict | None:
    method = message.get("method")
    request_id = message.get("id")
    params = message.get("params") or {}

    if method == "initialize":
        requested = params.get("protocolVersion") or PROTOCOL_VERSION
        return _response(
            request_id,
            {
                "protocolVersion": requested,
                "capabilities": {"tools": {"listChanged": False}},
                "serverInfo": {"name": SERVER_NAME, "version": SERVER_VERSION},
            },
        )
    if method in ("notifications/initialized", "notifications/cancelled"):
        return None
    if method == "ping":
        return _response(request_id, {})
    if method == "tools/list":
        return _response(request_id, {"tools": TOOLS})
    if method == "tools/call":
        name = params.get("name")
        arguments = params.get("arguments") or {}
        if not name:
            return _response(request_id, error={"code": -32602, "message": "缺少工具名"})
        try:
            return _response(request_id, _call_tool(root, name, arguments))
        except api.SpecIntegrityError as exc:
            return _response(
                request_id,
                _tool_result(
                    {"error": "规格完整性校验失败", "violations": exc.violations,
                     "hint": "如为人工批准的规格变更，运行 python3 -m evals spec update"},
                    is_error=True,
                ),
            )
        except SpecError as exc:
            return _response(request_id, _tool_result({"error": str(exc)}, is_error=True))
        except Exception as exc:  # noqa: BLE001
            print(f"[mcp] 工具 {name} 失败：{exc}", file=sys.stderr)
            traceback.print_exc(file=sys.stderr)
            return _response(request_id, _tool_result({"error": str(exc)}, is_error=True))
    if method == "shutdown":
        return _response(request_id, {})
    if method == "exit":
        return None
    return _response(request_id, error={"code": -32601, "message": f"未知方法：{method}"})


def serve(root: str | None = None) -> int:
    try:
        root = find_project_root(root)
    except SpecError:
        root = root or "."
    print(f"[mcp] eval-gate 已启动，项目根目录：{root}", file=sys.stderr)
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            message = json.loads(line)
        except Exception as exc:  # noqa: BLE001
            print(json.dumps(_response(None, error={"code": -32700, "message": f"JSON 解析失败：{exc}"}), ensure_ascii=False))
            sys.stdout.flush()
            continue
        if isinstance(message, list):
            responses = [_handle(root, item) for item in message]
            responses = [r for r in responses if r is not None]
            if responses:
                print(json.dumps(responses, ensure_ascii=False))
                sys.stdout.flush()
            continue
        response = _handle(root, message)
        if response is not None:
            print(json.dumps(response, ensure_ascii=False))
            sys.stdout.flush()
    return 0


if __name__ == "__main__":
    sys.exit(serve())
