"""用例运行器：适配器 → 确定性评分 → 可选裁判 → 结果。"""
from __future__ import annotations

import os
import subprocess
import time
from concurrent.futures import ThreadPoolExecutor, as_completed

from .adapters import AdapterError, build_adapter
from .config import env_for_adapter
from .graders.code_grader import CodeGrader
from .graders.judge import Judge
from .models import ERROR, FAIL, PASS, SKIP, CaseResult, GradeResult, Metrics


class RunnerError(Exception):
    def __init__(self, message: str, exit_code: int = 3):
        super().__init__(message)
        self.exit_code = exit_code


def _aggregate_status(statuses: list) -> str:
    if not statuses:
        return SKIP
    if all(status == PASS for status in statuses):
        return PASS
    if any(status in (FAIL, ERROR) for status in statuses):
        return ERROR if any(status == ERROR for status in statuses) else FAIL
    return SKIP


class Runner:
    def __init__(
        self,
        root: str,
        suite,
        config: dict,
        adapter_cmd: str | None = None,
        judge_override: bool | None = None,
        timeout_override: int | None = None,
        repeats_override: int | None = None,
        parallel_override: int | None = None,
        fail_fast_override: bool | None = None,
    ):
        self.root = os.path.abspath(root)
        self.suite = suite
        self.config = config
        self.adapter_cmd = adapter_cmd or None
        self.grader = CodeGrader(self.root)
        self.judge = Judge(config)
        if judge_override is not None:
            self.judge.enabled = bool(judge_override)
        run = config.get("run", {}) or {}
        self.timeout_override = timeout_override
        self.repeats_override = repeats_override
        self.parallel = int(parallel_override if parallel_override is not None else run.get("parallel", 1))
        self.fail_fast = bool(fail_fast_override if fail_fast_override is not None else run.get("fail_fast", False))
        self.stopped = False

    # ------------------------------------------------------------------
    def run(self, cases: list) -> list:
        self._run_hook("setup")
        try:
            if self.parallel > 1 and not self.fail_fast:
                results = self._run_parallel(cases)
            else:
                results = self._run_sequential(cases)
        finally:
            self._run_hook("teardown")
        order = {case["id"]: index for index, case in enumerate(cases)}
        results.sort(key=lambda r: order.get(r.case_id, 0))
        return results

    def _run_sequential(self, cases: list) -> list:
        results = []
        for case in cases:
            if self.stopped:
                break
            result = self.run_case(case)
            results.append(result)
            if self.fail_fast and result.status != PASS:
                self.stopped = True
        return results

    def _run_parallel(self, cases: list) -> list:
        results = []
        with ThreadPoolExecutor(max_workers=max(1, self.parallel)) as pool:
            futures = {pool.submit(self.run_case, case): case for case in cases}
            for future in as_completed(futures):
                try:
                    results.append(future.result())
                except Exception as exc:  # noqa: BLE001
                    case = futures[future]
                    results.append(
                        CaseResult(
                            case_id=case["id"],
                            type=case.get("type", "regression"),
                            risk=case.get("risk", "low"),
                            tags=case.get("tags", []),
                            status=ERROR,
                            error=f"runner crashed: {exc}",
                            results=[
                                GradeResult(
                                    status=ERROR,
                                    reason=f"runner crashed: {exc}",
                                    assertion={"type": "runner"},
                                )
                            ],
                        )
                    )
        return results

    # ------------------------------------------------------------------
    def _workspace_path(self, case: dict) -> str:
        raw = str(case.get("workspace") or "").strip()
        if not raw:
            return self.root
        return raw if os.path.isabs(raw) else os.path.normpath(os.path.join(self.root, raw))

    def _run_case_command(self, case: dict, hook: str, workspace: str) -> tuple:
        command = str(case.get(hook) or "").strip()
        if not command:
            return 0, "", ""
        run = self.config.get("run", {}) or {}
        timeout = int(case.get(f"{hook}_timeout_ms") or run.get(f"{hook}_timeout_ms") or 60000)
        env = env_for_adapter(
            self.config,
            {**case, "workspace": workspace, "_root": self.root},
            1,
            self.suite.name,
        )
        try:
            proc = subprocess.run(
                command,
                shell=True,
                cwd=self.root,
                env=env,
                capture_output=True,
                text=True,
                timeout=max(1, timeout) / 1000,
            )
            return proc.returncode, proc.stdout or "", proc.stderr or ""
        except subprocess.TimeoutExpired as exc:
            stdout = (exc.stdout or "") if isinstance(exc.stdout, str) else ""
            return 124, stdout, "timeout"
        except Exception as exc:  # noqa: BLE001
            return 127, "", str(exc)

    def _prepare_workspace(self, case: dict, workspace: str) -> GradeResult | None:
        """执行 setup 并确认 workspace 存在；返回错误结果或 None。"""
        setup_code, setup_out, setup_err = self._run_case_command(case, "setup", workspace)
        if setup_code != 0:
            self._run_case_command(case, "teardown", workspace)
            return GradeResult(
                status=ERROR,
                reason=f"setup command failed with exit {setup_code}",
                assertion={"type": "setup", "command": str(case.get("setup", ""))},
                actual={"stdout": setup_out[-2000:], "stderr": setup_err[-2000:]},
                hint="Fix the case setup command or workspace path.",
            )
        if not case.get("setup") and not os.path.isdir(workspace):
            os.makedirs(workspace, exist_ok=True)
        if not os.path.isdir(workspace):
            self._run_case_command(case, "teardown", workspace)
            return GradeResult(
                status=ERROR,
                reason=f"workspace does not exist after setup: {workspace}",
                assertion={"type": "workspace"},
                hint="Make the setup command create the workspace, or remove case.workspace.",
            )
        return None

    def _run_attempt(self, case_run: dict, attempt: int, workspace: str) -> tuple:
        """执行一次 attempt；返回 (status, results, metrics, adapter, error)。"""
        metrics = {"latency_ms": 0, "tokens": 0, "cost_usd": 0.0, "steps": 0}
        adapter_description = ""
        try:
            adapter = build_adapter(self.config, self.root, self.suite.name, case_run)
            adapter_description = adapter.description
            if self.timeout_override:
                adapter.timeout_ms = self.timeout_override
            result = adapter.invoke(attempt)
            out = result.output
            metrics = {
                "latency_ms": int(out.get("latency_ms") or result.latency_ms or 0),
                "tokens": int(out.get("tokens") or 0),
                "cost_usd": float(out.get("cost_usd") or 0.0),
                "steps": int(out.get("steps") or 0),
            }

            # 评分前准备 hidden tests / fixtures
            after_code, after_out, after_err = self._run_case_command(case_run, "after", workspace)
            if after_code != 0:
                return (
                    ERROR,
                    [GradeResult(
                        status=ERROR,
                        reason=f"after command failed with exit {after_code}",
                        assertion={"type": "after", "command": str(case_run.get("after", ""))},
                        actual={"stdout": after_out[-2000:], "stderr": after_err[-2000:]},
                        hint="Fix the after command; hidden tests or fixtures were not prepared.",
                    )],
                    metrics,
                    adapter_description,
                    f"after command failed with exit {after_code}",
                )

            grader = CodeGrader(workspace)
            results = grader.grade(case_run, out)
            results.extend(self.judge.grade(case_run, out))
            status = _aggregate_status([r.status for r in results])
            return status, results, metrics, adapter_description, ""
        except AdapterError as exc:
            return (
                ERROR,
                [GradeResult(
                    status=ERROR,
                    reason=f"adapter error: {exc.message}",
                    assertion={"type": "adapter", "kind": exc.kind},
                    expected="valid AgentOutput JSON",
                    actual=None,
                    evidence=exc.to_dict(),
                    hint="Fix the adapter command/output; a broken adapter is not a passing case.",
                    severity="high" if case_run.get("risk") == "high" else "major",
                )],
                metrics,
                adapter_description,
                exc.message,
            )
        except Exception as exc:  # noqa: BLE001
            return (
                ERROR,
                [GradeResult(
                    status=ERROR,
                    reason=f"case crashed: {exc}",
                    assertion={"type": "runner"},
                    expected="case completes",
                    actual=None,
                )],
                metrics,
                adapter_description,
                str(exc),
            )

    def _cleanup_workspace(self, case_run: dict, workspace: str) -> None:
        code, _, err = self._run_case_command(case_run, "teardown", workspace)
        if code != 0:
            import sys
            print(f"[warn] case {case_run.get('id')} teardown failed: {err[-500:]}", file=sys.stderr)

    def run_case(self, case: dict) -> CaseResult:
        started = time.time()
        case_id = case["id"]
        workspace = self._workspace_path(case)
        attempts = int(
            self.repeats_override
            if self.repeats_override is not None
            else (case.get("repeats") or (self.config.get("run", {}) or {}).get("repeats", 1))
        )
        attempts = max(1, attempts)

        def finish(status: str, results: list, attempts_run: int = 0, error: str = "") -> CaseResult:
            return CaseResult(
                case_id=case_id,
                type=case.get("type", "regression"),
                risk=case.get("risk", "low"),
                tags=list(case.get("tags") or []),
                difficulty=case.get("difficulty", ""),
                adapter="",
                workspace=workspace,
                status=status,
                results=results,
                attempts=attempts_run,
                pass_at_k=status == PASS,
                pass_all_k=status == PASS,
                error=error,
                duration_ms=int((time.time() - started) * 1000),
            )

        setup_error = self._prepare_workspace(case, workspace)
        if setup_error:
            return finish(ERROR, [setup_error], 0, "setup failed")

        case_run = {**case, "workspace": workspace, "_root": self.root}
        statuses, all_results, metrics_list = [], [], []
        adapter_description = ""
        adapter_error = ""
        try:
            for attempt in range(1, attempts + 1):
                status, results, metrics, description, error = self._run_attempt(case_run, attempt, workspace)
                statuses.append(status)
                all_results.extend(results)
                metrics_list.append(metrics)
                adapter_description = description or adapter_description
                adapter_error = error or adapter_error
        finally:
            self._cleanup_workspace(case_run, workspace)

        pass_at_k = any(status == PASS for status in statuses)
        pass_all_k = bool(statuses) and all(status == PASS for status in statuses)
        status = PASS if pass_all_k else (ERROR if any(s == ERROR for s in statuses) else (FAIL if any(s == FAIL for s in statuses) else SKIP))
        if attempts > 1:
            all_results.append(
                GradeResult(
                    status=PASS if pass_all_k else FAIL,
                    reason=(
                        f"pass@{attempts}={pass_at_k}, pass^{attempts}={pass_all_k}; "
                        f"attempt statuses={statuses}"
                    ),
                    assertion={"type": "repeats", "k": attempts},
                    expected={"pass_all_k": True},
                    actual={"statuses": statuses},
                )
            )

        def avg(key: str) -> float:
            return sum(m[key] for m in metrics_list) / len(metrics_list) if metrics_list else 0

        return CaseResult(
            case_id=case_id,
            type=case.get("type", "regression"),
            risk=case.get("risk", "low"),
            tags=list(case.get("tags") or []),
            difficulty=case.get("difficulty", ""),
            adapter=adapter_description,
            workspace=workspace,
            status=status,
            results=all_results,
            metrics=Metrics(
                latency_ms=int(avg("latency_ms")),
                tokens=int(avg("tokens")),
                cost_usd=round(avg("cost_usd"), 6),
                steps=int(avg("steps")),
            ),
            attempts=attempts,
            pass_at_k=pass_at_k,
            pass_all_k=pass_all_k,
            error=adapter_error,
            duration_ms=int((time.time() - started) * 1000),
        )

    # ------------------------------------------------------------------
    def _run_hook(self, name: str) -> None:
        run = self.config.get("run", {}) or {}
        command = str(run.get(name) or "").strip()
        if not command:
            return
        timeout = int(run.get(f"{name}_timeout_ms") or 60000)
        proc = subprocess.run(
            command,
            shell=True,
            cwd=self.root,
            env=env_for_adapter(self.config, {"id": f"__{name}__"}, 1, self.suite.name),
            capture_output=True,
            text=True,
            timeout=max(1, timeout) / 1000,
        )
        if proc.returncode != 0:
            raise RunnerError(
                f"{name} command failed with exit {proc.returncode}: {command}\n"
                f"{(proc.stderr or proc.stdout)[-2000:]}",
                exit_code=3,
            )
