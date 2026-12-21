#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`python3 -m evals` 入口：与具体编程智能体无关。"""
import sys

from .eval_engine.cli import main

if __name__ == "__main__":
    sys.exit(main())
