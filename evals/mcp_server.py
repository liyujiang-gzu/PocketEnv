#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""MCP stdio 服务入口；供任意支持 MCP 的客户端注册。"""
import os
import sys

# 固定项目根，避免 MCP 客户端从其他工作目录启动时找不到 evals/tasks.yaml
PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, PROJECT_ROOT)

from evals.eval_engine.mcp_server import serve

if __name__ == "__main__":
    sys.exit(serve(PROJECT_ROOT))
