# Material 3 颜色体系

> 与 `app/src/main/java/cn/qqtheme/pocketenv/shared/ui/theme/Color.kt`、`Theme.kt` 同步；改色先改代码，再更新本表。

## 主题入口

- `PocketEnvTheme(useDynamicColor = false, content)` 组装主题（`shared/ui/theme/Theme.kt`）。
- **深色-only**：品牌色板 `PocketDarkColors = darkColorScheme(...)`，项目不提供浅色主题。
- **动态取色默认关闭**：设置中开启且 SDK ≥ 31 时改用 `dynamicDarkColorScheme(context)`，壁纸色覆盖品牌色；该调用需要 Activity Context，非 Activity Context 下会静默回退到品牌色板。
- **警告色经 CompositionLocal 下发**：M3 没有 warning 槽位，`LocalPocketWarning`（默认 `PocketWarning`）供取消/跳过/关闭/暂停等「中断流程但不破坏数据」的操作使用，组件不得直接引用品牌色常量。

## 品牌色板（`darkColorScheme` 角色）

| 角色 | 令牌 | 色值 | 用途 |
| --- | --- | --- | --- |
| `primary` | `pocketCyan` | `#4DD0E1` | 主操作、选中态、进度条、激活的修饰键 |
| `onPrimary` | — | `#001E21` | 主色上的文字/图标 |
| `primaryContainer` | `PocketCyanContainer` | `#004E57` | 当前会话整行反白、键盒激活底色 |
| `onPrimaryContainer` | `OnPocketCyanContainer` | `#B4E8F0` | 主色容器上的文字 |
| `secondary` | `PocketIndigoLight` | `#A5B4FC` | 分区标题、重要标题（不可操作） |
| `onSecondary` | — | `#0A0F2E` | 次色上的文字 |
| `secondaryContainer` | — | `#1B1F3B` | 次色容器 |
| `onSecondaryContainer` | `PocketIndigoLight` | `#A5B4FC` | 次色容器上的文字 |
| `tertiary` | `PocketOk` | `#66BB6A` | 成功态：已安装勾选、运行中圆点 |
| `onTertiary` | — | `#0B1A0B` | 成功色上的文字 |
| `tertiaryContainer` | — | `#17421B` | 成功容器 |
| `onTertiaryContainer` | `PocketOk` | `#66BB6A` | 成功容器上的文字 |
| `error` | `PocketError` | `#EF5350` | 删除等破坏性操作、Git 删除/冲突 |
| `onError` | `PocketOnError` | `#FFFFFF` | 错误色上的文字 |
| `background` | `PocketBackground` | `#000000` | 窗口背景 |
| `onBackground` | `PocketOnSurface` | `#E6E1E5` | 背景上的文字 |
| `surface` | `PocketSurface` | `#1C1B1F` | 顶层 surface：终端按键栏等贴近窗口的层 |
| `onSurface` | `PocketOnSurface` | `#E6E1E5` | 主文字色 |
| `surfaceVariant` | `PocketSurfaceContainer` | `#211F26` | 容器变体 |
| `onSurfaceVariant` | `PocketOnSurfaceVariant` | `#CAC4D0` | 次要文字、说明、元信息、未选中标签 |
| `surfaceContainer` | `PocketSurfaceContainer` | `#211F26` | 卡片与内容容器默认底色（面积最大） |
| `surfaceContainerHigh` | `PocketSurfaceContainerHigh` | `#2B2930` | 选中卡片、抽屉当前会话等「被拿起」层级 |
| `surfaceContainerHighest` | `PocketSurfaceContainerHigh` | `#2B2930` | 与 High 同值 |
| `outline` | `PocketOutlineHigh` | `#7A737C` | 组件边框（增强对比） |
| `outlineVariant` | `PocketOutlineVariant` | `#49454F` | 分隔线、上下文菜单描边、Git 忽略状态 |

## 扩展语义色（M3 无对应槽位）

| 令牌 | 色值 | 用途 |
| --- | --- | --- |
| `PocketWarning` | `#FFB74D` | 经 `LocalPocketWarning` 下发：取消/跳过/关闭/暂停/重启、编辑器未保存提示，以及 Git `M`/`A`/`?` 状态色 |
| `PocketOk` | `#66BB6A` | 同 `tertiary`；Snackbar 成功图标色 |
| `PocketSnackbarSurface` | `#3A3740` | Snackbar 信息/加载底色 |
| `PocketSnackbarSuccess` | `#17421B` | 成功 Snackbar 容器 |
| `PocketOnSnackbarSuccess` | `#B9F6CA` | 成功 Snackbar 正文 |
| `PocketSnackbarWarning` | `#3E2A00` | 警告 Snackbar 容器 |
| `PocketOnSnackbarWarning` | `#FFE0B2` | 警告 Snackbar 正文 |
| `PocketSnackbarError` | `#4A1416` | 错误 Snackbar 容器 |
| `PocketOnSnackbarError` | `#FFDAD6` | 错误 Snackbar 正文 |

**预留未接入**（仅 `Color.kt` 定义，未被任何组件或角色引用）：`PocketCyanDark`（`#008394`）、`OnPocketCyanDark`（`#FFFFFF`）、`PocketOutline`（`#49454F`，`outline` 实际用 `PocketOutlineHigh`）。启用前先确认是否与现有角色重复。

## Git 状态色映射

| 状态字母 | 颜色角色 |
| --- | --- |
| `H` 无变动 | `tertiary` |
| `M` 修改、`A` 新增、`?` 未跟踪 | `LocalPocketWarning` |
| `D` 删除、`U` 冲突 | `error` |
| `R` 重命名、`C` 复制 | `secondary` |
| `!` 忽略 | `outlineVariant`（文件名降为 `onSurfaceVariant`） |

## 使用规则

- **一律取主题角色**：组件从 `MaterialTheme.colorScheme` 取色，警告色取 `LocalPocketWarning`；禁止在组件里硬编码 `#4DD0E1`、`#1E1E1E` 等色值。
- **终端模拟器色板例外**：TerminalView 的颜色由 termux 模拟器索引 256/257/258（默认前景/背景/光标）与 ANSI 16 色决定，集中在 `TerminalPalette` 按深浅切换，不取 M3 角色；画布底色必须与索引 257 同值。
- **One Cyan Rule**：青蓝只用于「可操作」或「已选中」；分区标题用中性色或淡靛蓝，不暗示可点击。
- **Danger**：仅文字与图标使用 `error`，需要分组时加 `HorizontalDivider`，不要整块铺红。
- **新增状态色**：先进入 `darkColorScheme` 或新增 CompositionLocal，再同步 `DESIGN.md` §Colors 与本表；不要直接引用未接入主题的预留色。
