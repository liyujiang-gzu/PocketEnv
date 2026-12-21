"""eval-scaffold 引擎：一个轻量、低依赖的评测运行器。

引擎会随脚手架复制到目标项目的 ``evals/eval_engine/``，因此编程智能体无需安装
本仓库的任何东西就能跑门禁。唯一第三方依赖是 PyYAML（见
``evals/requirements.txt``）。
"""

__version__ = "2.1.0"
