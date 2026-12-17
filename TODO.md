# 待办

- [ ] 决策：Android 运行时路线——升级后的 proot 是否够用，还是要启动 Cortex 替换评估（63–100 人日）；proroot 仅作旁路验证（闭源/停更/许可）。调研见 `docs/reports/android-linux-runtimes.md` 与 `docs/reports/proot-replacement.md`
- [ ] 真机回归：proot `.105` 的 `128+N` 退出码、`/.l2s` 硬链接、`sshd` 启停、`apt`/`git clone`（容器内只能验证 ELF 头与 `--version`）
