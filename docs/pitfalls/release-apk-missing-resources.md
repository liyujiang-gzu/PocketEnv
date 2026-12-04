# 一、Release APK 静默丢资源（ARM64 aapt2 bug）★ 最坑

> 返回 [index.md](index.md)

**现象**：`assembleRelease` 报 **BUILD SUCCESSFUL**，但产物 APK 缺 `AndroidManifest.xml`、全部 `res/`、`resources.arsc`——只剩 classes.dex、lib/*.so、assets。这种 APK 装不上或一启动就闪退。`assembleDebug` 一切正常。

**根因**：AGP 9.x 默认对 release 启用**资源优化**（resource path shortening），会跑 `optimizeReleaseResources` 任务。而本机离线工具链用的是 **ARM64 aapt2**（`android.aapt2FromMavenOverride` 指向 build-tools 里的 aarch64 版本），它在优化路径上有 bug：

- `optimizeReleaseResources` 声称成功、耗时约 200ms，但**从未真正调起 `aapt2 optimize`**；
- 它声明的产物 `resources-release-optimize.ap_` **根本不存在**（只有 output-metadata.json）；
- `packageRelease` 消费这个空产物，于是打出没有 manifest/资源的空壳 APK。

debug 没有 `optimizeDebugResources` 任务，直接消费 `processDebugResources` 输出，所以正常。

**佐证**：
- Google IssueTracker [#184666005](https://issuetracker.google.com/issues/184666005)：AGP 9 改了资源优化默认值；
- [revanced/aapt2 issue #36](https://github.com/revanced/aapt2/issues/36)：「optimizeReleaseResources succeeds but writes no resource APK (**ARM64**)」——与本环境完全吻合；
- 受控实验：git stash 掉 build.gradle 的全部改动后，release 依旧丢资源 → **上游既有问题，非本地改动引入**。

**解法**：`gradle.properties` 关闭 release 资源优化：

```properties
android.enableResourceOptimizations=false
```

代价仅是放弃 release 的资源路径混淆；代码压缩/混淆由 R8 独立完成（`minifyEnabled true`），资源压缩（`shrinkResources true`）也不依赖该优化。修复后资源全部恢复。

> 开启 R8/资源压缩后，keep 规则只需覆盖 JNI 等按名称查找的入口：termux 的 `com.termux.terminal.JNI` 已显式保留；proot 是原生 ELF，不经过 JVM，无需 keep。详见 `app/proguard-rules.pro`。

> 教训：
> 1. **BUILD SUCCESSFUL ≠ 产物正确**。签名/打包类任务可能「成功」却产出残缺 APK，务必用 `apksigner verify` + 检查 zip 条目验证产物。
> 2. ARM64 上很多 x86 工具链的「理所当然」会失效，aapt2 这类原生工具尤甚。
> 3. 增量构建会掩盖问题，排查产物异常先 `clean`。

---

## 状态更新（2026-12-04）

**bug 未复现，资源优化已重新开启。** 在当前工具链（build-tools 36.0.0 aapt2 + AGP 9.3.3 / Gradle 9.9.3）上：

- `android.r8.optimizedResourceShrinking=true` 跑 `./gradlew clean :app:assembleRelease` 通过；
- 产物验证：`resources.arsc`（约 450KB）、`AndroidManifest.xml`、`classes.dex`、`lib/arm64-v8a/*.so` 齐全，zip 完整性 OK；`aapt2 dump badging` / `dump resources` 解析正常，`apksigner verify` 通过；
- 资源路径短化已生效（`res/-L.xml` 一类），为优化后的预期行为。

`gradle.properties` 已恢复开启状态，「解法」一节的历史操作随之失效。本文保留作为 bug 历史记录；若未来升级 aapt2/AGP 版本后再次出现空壳 APK，按现象、根因与上表验证步骤重新排查。
