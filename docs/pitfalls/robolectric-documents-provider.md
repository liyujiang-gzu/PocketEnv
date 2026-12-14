# 四、Robolectric 测 DocumentsProvider（SAF）的隐式契约 ★ 测试最坑

> 返回 [index.md](index.md)
>
> 背景：给 `RootfsProvider`（authority `cn.qqtheme.pocketenv.rootfs`，一个 `DocumentsProvider`）写单测，验证「授权访问 Ubuntu」开关对 SAF 暴露的控制（关闭时隐藏 root、读不到内容）。Robolectric 下直接 `new Provider()` + `attachInfo()` 就崩，或查询结果「看着成功」却读不到列。逐条记录其隐式契约。

**坑 1：`attachInfo` 前必须补全 `ProviderInfo`，否则抛 `SecurityException`。**

- 现象：`provider.attachInfo(context, info)` 抛 `SecurityException`，报 `Provider ... must be exported` / `must grantUriPermissions` / `must be protected by android.permission.MANAGE_DOCUMENTS` 之一。
- 根因：`DocumentsProvider.attachInfo` 会校验 `ProviderInfo` 的几个字段，**它们在真实运行时由 manifest 的 `<provider>` 声明自动填充，但测试里手 `new ProviderInfo()` 是空的**，校验直接失败。Robolectric 不会替你从 manifest 合并这些属性。
- 解法：按 manifest 逐字段补齐再 `attachInfo`：
  ```java
  ProviderInfo info = new ProviderInfo();
  info.authority = RootfsProvider.AUTHORITY;
  info.exported = true;                              // 缺 → "must be exported"
  info.grantUriPermissions = true;                   // 缺 → "must grantUriPermissions"
  info.readPermission  = "android.permission.MANAGE_DOCUMENTS"; // 缺 → "must be protected by ..."
  info.writePermission = "android.permission.MANAGE_DOCUMENTS";
  provider.attachInfo(context, info);
  ```
  且这几项必须**与 manifest 一致**——不一致就是测了另一个 provider，没意义。

**坑 2：`queryChildDocuments` 第三参 `null` 有重载歧义，需 `(String) null`。**

- 现象：`provider.queryChildDocuments(id, projection, null)` 编译不过，报对 `null` 的引用不明确（ambiguous）。
- 根因：该方法有 `queryChildDocuments(String, String[], String)` 与 `queryChildDocuments(String, String[], CancellationSignal)` 两个重载，裸 `null` 落在 `String` 与 `CancellationSignal` 之间无法判定。
- 解法：显式转型 `queryChildDocuments(id, projection, (String) null)`。

**坑 3：`queryChildDocuments` 的 `projection` 传 `null` 才用默认列，传空数组会建出「无列」cursor。**

- 现象：查询不报错，但 `cursor.getColumnIndexOrThrow(COLUMN_DISPLAY_NAME)` 拿到 `-1` 或抛 `IllegalArgumentException`，明明子文件存在却读不到任何列。
- 根因：`DocumentsProvider` 只在 `projection == null` 时回退到默认的 `DOCUMENT_COLUMNS`；传 `new String[0]`（空数组，非 null）会被当成「就要这些列」，于是建出一个**零列** cursor——行在、列没有。
- 解法：想要全部标准列就传 `null`；确需裁剪列时传明确的列名数组，别传空数组。

**验证**：`RootfsProviderTest` 6 用例（关闭时 queryRoots 空 / queryDocument 拒 / queryChildDocuments 拒；开启时暴露 root / 开关状态可回读 / 真实建 rootfs 子文件后枚举到 `hello.txt`）全过；全量 `testDebugUnitTest` 无回归。

> 教训：
> 1. **Robolectric 不会从 manifest 合并组件配置**。手 `new` 的 `ProviderInfo` / `ActivityInfo` 是空壳，framework 在 `attachInfo` / `onCreate` 里的隐式校验（exported、permission、grantUriPermissions）会直接炸。测试框架组件前，先把 manifest 里对应 `<provider>`/`<activity>` 声明的属性逐字段落到位——这些是 framework 的隐式契约，不点破很难定位（得翻 framework 源码）。
> 2. **「查询成功」≠「结果可用」**。projection 语义类的坑（null vs 空数组）不会抛异常，只会在你读列时以 `-1` / 无列的形式暴露，极易误判成「业务逻辑没生效」。断言 cursor 前先确认列存在。
> 3. 测 SAF/ContentProvider 这类有严格框架契约的组件，**优先对着 framework 源码核对默认行为**（哪些入参走默认分支、attachInfo 校验什么），别靠猜。
