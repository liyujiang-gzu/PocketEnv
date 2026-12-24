---
name: PocketEnv
description: 手机就是开发机，把智能体编程环境放进口袋。
colors:
  primary: "#4DD0E1"
  on-primary: "#001E21"
  primary-container: "#004E57"
  on-primary-container: "#B4E8F0"
  background: "#000000"
  surface: "#1C1B1F"
  surface-container: "#211F26"
  surface-container-high: "#2B2930"
  surface-snackbar: "#3A3740"
  on-surface: "#E6E1E5"
  on-surface-variant: "#CAC4D0"
  outline: "#49454F"
  error: "#EF5350"
  on-error: "#FFFFFF"
  tertiary: "#66BB6A"
  secondary: "#A5B4FC"
typography:
  title-large:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "22sp"
    fontWeight: 400
    lineHeight: "28sp"
  title-medium:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "24sp"
  title-small:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
  body-large:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
  body-medium:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
  body-small:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
  label-large:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
  label-medium:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
rounded:
  card: "16dp"
  action: "8dp"
  key: "4dp"
  field: "4dp"
  dialog: "28dp"
  pill: "9999dp"
spacing:
  screen: "16dp"
  list-gap: "8dp"
  card-padding: "16dp"
  card-padding-y: "14dp"
  section-top: "8dp"
  section-bottom: "2dp"
  key-height: "48dp"
components:
  card-item:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    typography: "{typography.title-medium}"
    rounded: "{rounded.card}"
    padding: "14dp 16dp"
  card-content:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    typography: "{typography.body-small}"
    rounded: "{rounded.card}"
    padding: "16dp"
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.label-large}"
    rounded: "{rounded.pill}"
    padding: "8dp 24dp"
    height: "40dp"
  button-text:
    backgroundColor: "transparent"
    textColor: "{colors.primary}"
    typography: "{typography.label-large}"
    rounded: "{rounded.pill}"
    padding: "8dp"
    height: "40dp"
  button-danger-text:
    backgroundColor: "transparent"
    textColor: "{colors.error}"
    typography: "{typography.label-large}"
    rounded: "{rounded.pill}"
    padding: "8dp"
    height: "40dp"
  input-outlined:
    backgroundColor: "transparent"
    textColor: "{colors.on-surface}"
    typography: "{typography.body-large}"
    rounded: "{rounded.field}"
    padding: "16dp"
  section-header:
    backgroundColor: "transparent"
    textColor: "{colors.on-surface-variant}"
    typography: "{typography.label-large}"
    padding: "8dp 4dp 2dp 4dp"
  tab-active:
    backgroundColor: "transparent"
    textColor: "{colors.primary}"
    typography: "{typography.title-small}"
  terminal-key:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.on-surface}"
    typography: "{typography.label-medium}"
    rounded: "{rounded.key}"
    height: "48dp"
  terminal-key-active:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.primary}"
    typography: "{typography.label-medium}"
    rounded: "{rounded.key}"
    height: "48dp"
---

# Design System: PocketEnv

## Overview

**Creative North Star: "The Field Kit"**

PocketEnv 的界面是一套深色、模块化的随身工具包：每张卡片是一个独立零件，分区标题是工具包隔层上的标签，青蓝只在需要动手的地方亮起。它服务于「在手机上继续开发」这一件事，因此密度、扫描速度与可预期的 Material 3 行为优先于表现欲。视觉反参考很明确：不做消费级社交 App 的圆润多彩，不做玻璃拟态或渐变营销页，也不做游戏化、拟物皮革或过度装饰的极客风。

这套系统的「安静」来自纯黑背景与大块石墨色卡片之间的层级，而不是阴影；「明确」来自文字按钮、整卡点击和错误色危险项。用户应当先看到内容，再看到操作。

**Key Characteristics:**
- 深色-only，纯黑窗口背景，石墨色内容层。
- 16dp 卡片圆角与 16dp 屏幕边距构成稳定的工具包网格。
- Material 3 默认字体阶梯，无自定义字体或展示型排版。
- 纯色调分层，无卡片阴影；选中态用高一层容器色 + 实心 RadioButton。
- 主操作是实心按钮，行内操作是文字按钮，危险操作使用 error 色。

## Colors

调色板以青蓝为唯一强调色，黑色与石墨灰承担绝大部分面积；在 Android 12+ 上，动态取色会用壁纸色替换品牌色板，因此品牌青蓝是确定性的回退，而不是每个用户都会看到的固定色。完整角色映射与扩展语义色见 `docs/design/material-colors.md`。

### Primary
- **Pocket Cyan** (#4DD0E1): 主操作、选中态、进度条与关键状态的唯一强调色。冷静科技感，在深色背景上清晰可辨。
- **Cyan Container** (#004E57) / **Light Cyan** (#B4E8F0): 主色容器与其上的文字，用于需要整块青色语义的场合；当前主要作为主题角色保留。

### Tertiary
- **Material Green** (#66BB6A): 成功反馈色，用于已安装状态的勾选图标与文字；动态取色开启时会被壁纸色替换。它不是第二个品牌色，不要把它扩展成装饰色。

### Secondary
- **Pale Indigo** (#A5B4FC): section 标题与重要标题文字，在深色背景上提供淡冷调层次；不作为可操作色。


### Neutral
- **Case Black** (#000000): 窗口背景。纯黑不是「深灰」，它让卡片边界与终端画布保持最高对比。
- **Graphite Surface** (#1C1B1F): 顶层 surface，用于终端按键栏等贴近窗口的背景。
- **Graphite Panel** (#211F26): 卡片与内容容器的默认底色，是界面中面积最大的「工具包隔层」。
- **Raised Graphite** (#2B2930): 选中卡片、抽屉里的当前会话等「被拿起」的层级。
- **Warm Ash** (#E6E1E5): 主文字色，带一点暖调，避免纯白在 OLED 上过刺。
- **Soft Steel** (#CAC4D0): 次要文字、说明、元信息与未选中标签。
- **Dark Outline** (#49454F): 分隔线与低对比边界。
- **Error** (#EF5350) / **On-Error** (#FFFFFF): 危险橙红，用于删除等破坏性操作；仅文字与图标使用 error 色，不整块铺红。
- **Warning** (#FFB74D): 警告琥珀，用于取消、跳过、关闭、暂停/停止、重启等会中断当前流程但不破坏数据的操作，以及 Git 状态「修改 M」的标记色；Material3 无 warning 槽位，经 `LocalPocketWarning` 下发，组件不得直接引用常量。

### Named Rules
**The One Cyan Rule.** 品牌青蓝只用于「可操作」或「已选中」的信号：主按钮、选中卡片高亮、进度条与激活的修饰键。分区标题使用中性色（`onSurfaceVariant` 或 `secondary` 淡靛蓝）保持结构感而不暗示可点击。不要将青蓝用作大面积背景或纯装饰。

**The Dynamic Fallback Rule.** 所有界面颜色必须从 `MaterialTheme.colorScheme` 取；`#4DD0E1` 只存在于回退色板。Android 12+ 的动态取色默认关闭以保证品牌一致性；用户可在设置中手动开启，此时壁纸色优先级高于品牌色。

## Typography

**Display Font:** 无（本系统不使用展示型字号）
**Body Font:** Roboto（Android 系统回退 Noto Sans CJK / 系统无衬线）
**Label/Mono Font:** Roboto；终端正文与 SSH 命令使用平台等宽字体

**Character:** 完全使用 Material 3 默认字体阶梯，不引入品牌字体。中文与拉丁文都落在系统无衬线里，语气是「工具说明书」而不是「品牌画册」。截图中的衬线外观来自拍摄设备的系统字体，不是本项目的排版决策。

### Hierarchy
- **Title Large** (400, 22sp/28sp): TopAppBar 标题、抽屉标题。长标题先省略再跑马灯。
- **Title Medium** (500, 16sp/24sp): 卡片标题、列表主行。
- **Title Small** (500, 14sp/20sp): Tab 标签。
- **Body Large** (400, 16sp/24sp): 安装源卡片主标签、输入框内容。
- **Body Medium** (400, 14sp/20sp): 正文、对话框主体、终端抽屉行。
- **Body Small** (400, 12sp/16sp): 卡片副标题、说明、元信息、错误提示、许可正文。
- **Label Large** (500, 14sp/20sp): 分区标题、主要文字按钮。
- **Label Medium** (500, 12sp/16sp): 额外按键、抽屉行内动作、表单字段标签。

### Named Rules
**The No Display Type Rule.** 不使用 Display/Headline 字号，也不引入衬线或装饰字体；层级靠 Title/Body/Label 与颜色建立。

**The One-Line Title Rule.** 顶栏标题只占一行：先 `Ellipsis`，再用跑马灯展示全文；不要让标题换行挤压操作区。

## Layout

界面是单列、边到边的 Material 3 结构：`Scaffold` + `CenterAlignedTopAppBar`（全部页面标题栏标题水平垂直居中），内容区水平边距 16dp，卡片之间 8dp，分区标题上 8dp / 下 2dp。设置页在顶栏下加 `PrimaryTabRow`（基础 / 环境 / 智能 / 关于），内容区继续使用同一套 16dp/8dp 节奏。

首装向导是可滚动的单列表单，外层 16dp 内边距并消费 IME inset；设置页内容区独立滚动；项目台与许可列表使用 `LazyColumn`。终端页把剩余高度留给 `TerminalView`（画布底色跟随界面深浅：明亮模式深灰 `#1E1E1E`，暗夜模式深黑 `#000000`），底部固定两行 48dp 额外按键，键盘弹出时由 `imePadding` 收缩终端而不是遮住输入行。

抽屉宽度固定 280dp；抽屉内命令/会话卡片左右 8dp、上下 4dp，行高不小于 56dp；分区标签左右 16dp、上 20dp / 下 8dp。所有页面遵循 edge-to-edge，状态栏、导航栏、刘海与 IME inset 必须被消费。

## Elevation & Depth

本系统不使用卡片阴影，也不使用任意 drop shadow。深度完全由 Material 3 的色调表面层级表达：`background`（纯黑）→ `surface`（终端按键栏）→ `surfaceContainer`（卡片）→ `surfaceContainerHigh`（选中卡片 / 当前会话）。弹窗、菜单与抽屉沿用 Material 3 组件自身的浮层处理，这是系统行为，不是额外的阴影语言。

选中态用高一层容器色（`surfaceContainerHigh`）+ `RadioButton` 实心点表达。禁止用阴影弥补层级不清；先检查是否用错了 surface 角色。

Snackbar 是临时浮层：用比卡片更高的 `surfaceSnackbar` 色、12dp 阴影与细描边从页面中浮起，以**模态遮罩**承载（与全部对话框一致）：遮罩期间下层不可交互，点遮罩或返回键即收起，倒计时归零或点操作/关闭结束。等待模式（loading）用转圈代替图标，不显示倒计时与关闭按钮，遮罩与返回键均不响应，只能由代码在操作结束后收起。

### Named Rules
**The Tonal-Only Rule.** 卡片与列表永远扁平；层级只允许通过 `surface` / `surfaceContainer` / `surfaceContainerHigh` 表达，不使用描边。

## Shapes

形状语言是「圆角工具零件」：卡片与内容容器统一 16dp 圆角，行内动作与抽屉动作 8dp，终端额外按键 4dp，输入框沿用 Material 3 默认 4dp，对话框沿用 28dp，按钮为 Material 3 全圆角胶囊。没有切角、斜边、拟物倒角或装饰性边框。

边框只出现在 Material 组件自带的分隔线与输入框描边。卡片默认无边框，选中态通过容器色层级表达。

## Components

### Buttons
- **Shape:** 胶囊形（Material 3 默认全圆角，约 9999dp），高度 40dp，触控目标扩展到 48dp。
- **Primary:** 实心 `primary` 背景 + `onPrimary` 文字，水平 24dp / 垂直 8dp；用于屏幕级提交（安装、继续、重试）。
- **Hover / Focus:** 使用 Material 3 默认 ripple 与焦点指示；不自定义发光或位移。
- **Secondary / Ghost:** `TextButton` 承担行内动作、取消、跳过与配置；默认 `primary` 文字，危险动作（退出/拒绝/删除/放弃）用 `error`，取消/跳过/关闭/暂停/重启等用 `LocalPocketWarning`。卡片尾部的文字按钮使用 8dp 水平内边距，但依赖 Material 最小触控尺寸保证 48dp。设置页工具卡（环境页与智能页）的操作统一放在标题行右侧并与标题垂直居中，描述独立占满整行置于其下，与技能包卡一致。MCP 连接器的动作按本体是否就绪切换：Gen Image 以启动器 `/usr/local/bin/gen-image-mcp-run` 是否存在为准，缺失显示「安装」（按已保存配置重写启动器），存在显示「配置」。

### Cards / Containers
- **Corner Style:** 16dp。
- **Background:** 默认 `surfaceContainer`；选中/当前项 `surfaceContainerHigh`。
- **Shadow Strategy:** 无阴影，见 Elevation & Depth。
- **Border:** 默认无；选中态通过容器色层级表达，不加描边。
- **Internal Padding:** 条目卡 16dp 水平 / 14dp 垂直；内容卡 16dp；安装源卡 12dp 水平 / 6dp 垂直（因为内含 RadioButton 的自身留白）。

### Status Chips（项目台环境状态条）
- **布局:** 项目台首项为环境状态条，用 `FlowRow`：每个状态 chip 自带全圆角（`RoundedCornerShape(50)`）`surfaceContainer` 背景，不共用整条背景；超宽自动换行，chip 间距 8dp（横/纵）。
- **chip 结构:** 行首 6dp 状态圆点（`CircleShape`）+ `labelSmall` 文案；圆点色表状态——就绪/运行中 `tertiary`、检测中/未运行 `onSurfaceVariant`、异常 `error`，文案统一 `onSurfaceVariant`。
- **发现新版本徽标:** 启动后台检查到新版本时在 chip 序列末尾追加一枚可点击徽标：`errorContainer` 圆角底 + 6dp 红点 + 「发现新版本」文案，点击打开更新详情弹窗；打开弹窗即视为已读，徽标本次启动内不再渲染。

### Inputs / Fields
- **Style:** `OutlinedTextField`，4dp 圆角，1dp outline，透明/表面底色；label 常驻，placeholder 只作示例。
- **Label:** 全应用输入框一律「label + 输入框」组合，label 走在款内（浮动标签）。页面输入同首装页自定义下载地址；弹窗 `Input` 需显式传字段名 label（不用标题代替），`Form` 的字段名直接作为 label，`Checklist` 的文本输入框用其提示作为 label，不再在校外另起小标题。
- **Focus:** Material 3 默认主色描边与光标。
- **Error / Disabled:** `isError` + `bodySmall` error 文案；错误文案紧贴字段下方 4dp。禁用态沿用 Material 默认透明度。

### Navigation
- **Top app bar:** 一级页面标题 + 可选返回箭头 + 右侧图标动作（更多、会话）。系统 Back 始终可用。
- **Tabs:** 设置页四项 `PrimaryTabRow`，选中项主色文字与指示条；不把 Tab 做成卡片或底部导航。离开设置页再回来（如去终端执行安装后返回）沿用上次分区与滚动位置，只有 Git 未安装引导等显式入口才定位到指定分区。
- **About tab:** 顶部身份卡（居中：应用图标 + 名称 + 版本号，图标随界面深浅反色，卡内「检查更新」动作），随后是「官方渠道 → 用户条款 → 开源许可」三分区的卡片流；版权小字作为无分区头的页脚收尾。「源码许可协议」行点击在当前页弹出许可详情半屏底部弹窗（纯内容展示，见 Overlays 选型），「第三方开源许可」行进入独立列表页（114 项 `LazyColumn`），点条目同样弹详情半屏弹窗，不再导航到独立全页。
- **Basics tab:** 根文件系统分区在「软件源」之后提供「中日韩字体」行：副标题列出已安装字体（未装时提示中文可能显示为方块），行尾「安装」按钮弹锚定上下文菜单选字体（思源黑体 / 文泉驿微米黑 / 霞鹜文楷 / AR PL UMing 明体，已装项打 ✓），选中后跳终端走 `ubox-install apt` 安装，返回设置页刷新状态。按「外观 → 根文件系统 → 局域网访问 → 应用权限 → 数据管理」五分区排列；重置 Ubuntu 环境是破坏性操作，固定在数据管理末位并用 error 色标题提示风险。外观分区提供「主题」行：行尾箭头指示可点击，点击弹锚定上下文菜单三选一（暗夜模式/明亮模式/跟随系统，当前项打 ✓），选择经 DataStore 持久化并即时换肤（不重建页面）；浅色板由品牌青蓝按 M3 色调规则推导；状态栏/导航栏系统图标随解析深浅翻转（浅色主题深图标）。
- **Environment tab:** 按「常用工具 → 语言运行时 → 构建与包管理 → 客户端开发 → Web 服务器 → 数据库 → 其他」七分区排列，分区与顺序来自 `Toolbox.SECTIONS`；常用工具依次为常用命令、网络命令、编辑器与 Git，Git 用可展开的配置卡替代普通工具卡（安装/卸载 + 提交署名/默认分支/HTTPS 凭据）。构建与包管理含 uv、GNU Make、Composer、Maven、Gradle 与 Garble，Make 独立安装/卸载（Task 曾走 Cloudsmith apt 源，因国内常被重置已整体移除）。客户端开发合并原移动/桌面/跨平台：含 Android SDK 36/37、Android NDK 31、MinGW-w64 与 Flutter；多版本工具（OpenJDK 17/21、Android SDK 36/37）折叠为一张分组卡，默认折叠，标题显示版本数与已安装摘要，点击展开后逐个显示版本卡；Android NDK 31 保持独立卡片。Web 服务器含 nginx、Apache、Caddy；数据库含 MySQL、PostgreSQL、Redis 与 Neo4j（Neo4j 为占位条目）；其他含 RustFS、OpenSearch、RabbitMQ。占位条目（`COMING_SOON`）点击安装提示「开发中，敬请期待」，安装按钮使用深灰（`outline`）。
- **Drawer:** 统一侧边栏抽屉，280dp，由终端页与项目台共用，内部为一条整体滚动的列表，按「会话列表 → 源码控制」两个分组排列，不再使用页签切换。项目台顶栏前置位、终端页顶栏返回箭头右侧紧挨的侧边栏图标（Material `ViewSidebar`，RTL 自动镜像，无障碍文案「打开侧边栏」）与右滑均为纯打开入口：无会话只展示会话空态抽屉，不新建会话、不进入终端；新建会话只由抽屉内「＋ 新建会话」触发。会话分组：标题右侧 ⓘ 信息弹层（轮廓 Info 图标，锚定弹出「长按列表条目可弹出操作菜单」，两页均提供）与「＋ 新建会话」，当前会话用 `primaryContainer` 整行反白、单击无动作但可长按，点击其他会话整行直接切换、行尾用箭头提示可点；所有会话条目支持长按弹出「结束会话」上下文菜单（警告色，运行中先弹确认，已退出直接结束；项目台结束最后一个会话后关闭抽屉并留在项目台，不自动进入终端；终端页按回车关闭已退出会话或结束最后一个会话时，收起抽屉并返回项目台，不再自动新建会话）；运行状态用 8dp 圆点（运行中 `tertiary`、已退出 `onSurfaceVariant`）表示。Git 分组（分组标题「Git 源码控制」）：设置齿轮已移除，分组标题动作区提供 ⓘ「文件列表说明」弹层（先给长按操作菜单提示，再按已跟踪 `H/M/A/D/R/C/U` 与未跟踪 `?/!` 两组列出字母+英文全称+中文含义）与刷新图标（仓库已加载时可用，点击重新加载文件树），拉取/推送/历史工具栏之下是搜索框与提交栏，二者同位置二选一：文件树存在非 `H`/`!` 状态（含未跟踪 `?`）时显示 44dp 椭圆角（完全圆角）提交栏（提交按钮内嵌右端，显示「暂存数/总数」，仍只在有暂存内容时可用），否则显示 44dp 椭圆角搜索框；其下为文件树/搜索命中。抽屉保持可见时，页面重新可见（如从编辑器或设置返回、应用回到前台）会自动静默刷新 Git 分组，文件树跟上编辑后的状态。紧凑高度（IME 弹出或横屏矮屏）下聚焦 Git 搜索/提交时收起会话分组，把空间让给当前输入与结果。项目台未挂载 TerminalView，故不标记当前会话。Git 文件树的文件与目录行都在行首 18dp 槽位展示状态字母并按状态着色：`M` 修改、`A` 新增与 `?` 未跟踪琥珀（Warning）、`H` 无变动绿（tertiary）、`D` 删除与 `U` 冲突红（error）、`R` 重命名/`C` 复制靛（secondary）、`!` 忽略深灰（`outlineVariant`，文件图标随之、文件名 `onSurfaceVariant`）；目录携带子树聚合状态，优先级 `U > D > M > A > R > C > ? > ! > H`，文件与目录图标按状态字母同色渲染。状态未加载（`statusKnown=false`）时不显示字母。长按任意文件或目录条目均支持重命名/删除（未跟踪、忽略与目录同样适用），文件另按状态提供暂存/取消暂存/放弃，`M` 修改的文件在菜单首位提供「查看差异」（有工作区改动看未暂存差异，否则看已暂存差异）。文件树目录箭头在行尾，折叠向右、展开向下。Git 搜索框输入即按文件名/路径过滤，停顿 300ms 自动 `git grep` 搜内容，命中按「路径:行号 + 行内容」列出，清空恢复文件树与展开状态。工作目录非 Git 仓库或仓库内无受版本管理文件时，Git 分组空态改为列出工作区（`~/work/`）一级子目录，点击即把 Git 分组切到该目录（仓库展示文件树，非仓库沿用未初始化提示）。
- **Menus:** 顶栏更多菜单与项目操作均使用锚定触发点的 `DropdownMenu` 上下文菜单；所有上下文菜单（元素锚定 `AnchoredDropdownMenu` 与长按按压点 `DropdownMenu`）统一 1dp `outlineVariant` 描边 + 8dp 投影，深色终端画布上提供边界与浮起感；元素锚定菜单宽度收敛在 140–200dp，菜单右缘对齐触发元素右缘（贴屏幕右缘展示），超出窗口时夹回窗口内；抽屉内两个 ⓘ 说明使用同款锚定弹层 `AnchoredInfoPopup`（点击外部或返回关闭，无关闭按钮，另提供「关闭」无障碍动作；右上角展示 5s 倒计时，到点自动收起），文件列表说明弹层固定 220dp 以容纳字符/英文全称/中文含义三列，会话长按提示弹层 200dp；命名对照：项目菜单与抽屉分组统称「Git 源码控制」，设置页常用工具里的 Git 卡覆盖 Git 及版本相关工具，抽屉总标题「会话与源码控制」为组合简称；项目操作删除项以 error 色 + 分隔线与普通项分开；项目条目取消行内 MoreVert 按钮，行尾改为纯指示右箭头（不可点击/长按），「打开方式」菜单统一由点击或长按整个条目触发（不再区分单/多 Agent 直开）；Git 项目提供「源码控制」打开侧边栏，非 Git 项目提供「Git 初始化」（确认后执行 git init）。Android、Vite 与 Maven 项目的菜单首两位固定为「运行」「生成发布包」：Android 构建 debug/release APK 并在成功后安装，Vite 起 dev server / 构建 dist 并打包 `<项目名>-<时间戳>.tar.gz` 到 `/sdcard/Download`，Maven 的「运行」对 Spring Boot 执行 `spring-boot:run`、其余执行 `package`，「生成发布包」执行 `clean package -DskipTests` 并把 jar 拷到 `/sdcard/Download`。Maven/Gradle 项目在开终端前预检 JDK 与构建工具：项目缺 `mvnw`/`gradlew` 时先用已装的 mvn/gradle 生成 wrapper 再执行；缺 JDK 或既无 wrapper 又未装工具时弹「构建环境未就绪」，正文列出缺失项，确认后带环境 Tab 打开设置页。「重命名」之前提供「导出」：点击先弹锚定的格式菜单（tar.gz / zip），选中后把项目打包到 `/sdcard/Download/backups/<项目名>-<时间戳>.<后缀>`，排除 `.git`、`node_modules`、`build`、`target`、`.gradle`、`.idea`、`dist`，归档内保留项目目录名；zip 依赖 CLI 常用工具，缺失时终端给出安装指引。智能体检测中/失败/未安装时，菜单顶部给出状态提示并提供「重试检测」或「设置」项。项目台「新建」按钮弹出锚定的项目模板上下文菜单：已实现的 Vue 3 / Android 正常色，其余模板 warning 色并以分隔线分组，点击未实现模板提示「开发中，敬请期待」；模板多于一屏，菜单限高 360dp 并纵向滚动（上下边缘显示可点击的翻页箭头，滚到该方向尽头自动隐藏；箭头视觉条 20dp、命中区 48dp），不再使用居中弹窗。设置页的列表类选择统一为锚定触发元素的上下文菜单：软件源（APT 行、Node/Python/Go 配置按钮）、工具下载源（安装/重装按钮）、Gen Image 配置（模型/智能体）、有用户数据的卸载（保留/清理）以及项目缺签名（放弃/先生成签名），不再使用居中列表弹窗；「自定义地址」仍走表单弹窗。设置页 Git 配置不再使用锚定菜单，改为环境页常用工具里的 Git 卡（位于编辑器之后）：可折叠卡片，展开后提供「提交署名 / 默认分支 / HTTPS 凭据」三个入口，选中项进入对应表单/凭据流程。终端页顶栏更多菜单提供「结束会话」（warning 色，结束当前会话，运行中先弹确认），重启/退出仍仅在项目台菜单。Git 差异与提交补丁弹窗复用 `DiffLogView`：文件头与提交元信息加粗、`@@` hunk 头用靛（`secondary`）、新增行绿（`tertiary`）、删除行红（`error`），其余保持默认色，差异从顶部开始阅读。Git 历史列表、提交补丁/文件差异与全部命令输出弹窗为半屏底部弹窗 `BottomSheetDialog`（可复用组件，M3 `ModalBottomSheet` 封装）：初始约半屏（内容矮则按内容高），上拉最大 80% 屏高、到顶拉不动，弹窗底对齐——底端贴屏幕底（内容经 navigationBars inset 避让系统导航栏），高度空隙全部留在顶部，下拽把手（或点遮罩、系统返回）收起关闭，无文字关闭按钮；执行中的输出弹窗禁止关闭（下滑/遮罩/返回均无效）并保留「停止」入口。
- **Editor:** 代码编辑器：顶栏容器透明（与页面背景色连续，无自身底色，布局占位不变）；标题栏与工具栏之间一条 `outlineVariant` 分隔线，标题栏下方一条编辑工具栏，顺序固定为只读切换、保存、撤销/重做、菜单，保存与菜单显示文字；菜单贴工具栏右缘，与前置动作之间用权重留白。字号与缩进调节收进末尾菜单并显示当前值（如「字号 14」「缩进 4」），菜单开关类含行号、缩进参考线、自动补全、空格缩进，只读切换不再在菜单重复。编辑器底部固定两行八列快捷符号栏（第一行 `/`、`-`、`_`、`=`、反引号、`'`、`"`、`,`，第二行 `;`、`:`、`<`、`>`、`()`、`[]`、`{}`、`?`），沿用终端额外按键的 surface 背景与 surfaceContainer 键盒，点击在光标处插入符号，成对符号插入后光标停在中间，只读模式下整栏禁用。回顶/回底两个图标按钮竖排悬浮在编辑器右下角、位于快捷符号栏之上，两按钮独立、各配半透明圆背景（不透明度与弹窗滚动捷径共用 0.7f），通过语义树 ScrollBy 驱动内部滚动容器；已到位即隐藏（顶部无回顶、底部无回底，内容不满一屏时不显示），找不到滚动节点时保持可见并安全降级。文件每次打开默认只读——只读是会话级临时态，不持久化；只读激活时切换按钮以 primary 高亮并显示锁定图标，编辑态弱化为次要色。打开文件时按扩展名自动选择语法高亮（Kotlin、Java、Python、MicroPython、JS/TS/JSX/TSX、HTML、CSS、JSON、XML、Markdown、C/C++、Rust、Go、Swift、Dart、PHP、Ruby、Shell、SQL、YAML、TOML、Gradle），空文件不启用高亮；`.bashrc`/`.zshrc` 等无扩展名点文件按 Shell 高亮，`.vue`/`.svelte`/`.astro`/`.erb` 按 HTML 高亮，未知扩展名与无扩展名文件按纯文本。菜单末尾提供「配色方案」与「语法方案」两个带当前值的入口，点击在同一弹层内切换到二级列表（首项「返回」回主菜单，列表限高滚动）：配色方案默认随界面深浅而定（界面呈浅色时 VS Code Light，暗夜时 Dracula，含跟随系统解析结果；用户选过则保持其选择），列出 Nemo 内置主题（深色在前、浅色在后，当前项打勾），选择后写回偏好并持久化；语法方案显示当前语言（扩展名未匹配时为 Text），选择后只作用于当前文件，文件有未保存修改时拒绝切换并提示先保存。

### Overlays（浮层选型）
- **需要等待:** 使用 Snackbar 的 loading 模式（转圈代替图标，无倒计时与关闭按钮，遮罩与返回均不响应，只能由代码在操作结束后收起），不用阻塞式居中弹窗或页内 spinner 占位。
- **纯内容展示（无任何操作）:** 使用半屏底部弹窗 `BottomSheetDialog`（见上「Menus」的形态约定），如许可详情、Git 历史/提交补丁/文件差异与命令输出；此类内容不做成独立导航全页，在所在页之上弹出。
- **少量列表且仅点击操作:** 使用锚定触发元素的上下文菜单（`AnchoredDropdownMenu`/`DropdownMenu`），不再使用居中列表弹窗；列表超一屏时保留独立列表页（如 114 项第三方开源许可清单仍走 `LazyColumn` 列表页，点条目再弹详情半屏弹窗）。
### Web Pages
- **App 内 WebView:** 官网首页、隐私政策与用户服务协议在应用内以 WebView 加载；官网地址常量集中在 `shared/state/OfficialSite`，地址按界面实际深浅补 `theme=light|dark` 查询参数，站内导航同样保留该参数，站点 `assets/js/theme.js` 据此切换浅色变量。外部网站不追加参数，保持原样。
- **浏览模式顶栏:** 返回箭头兼后退，前进箭头紧挨其右（不可前进时禁用）；标题居中，更多菜单留在右缘。菜单三项（刷新 / 用浏览器打开 / 复制 URL）文字前带同色前置图标，禁用项随文字一起变灰。
- **主题切换:** WebView 生命周期只跟初始地址；主题变化只通过脚本改 `data-theme`（`themeScript`），不销毁或重载页面，保留滚动位置与页面内状态。
- **静态页防缓存:** 官网域名下的页面（首页、隐私政策、用户协议）禁用缓存，正文更新后应用内立即生效；缓存策略在每次页面开始时按 URL 判定（`cacheModeFor`），返回、前进与重定向同样生效，离开官网恢复默认缓存。
- **WebView 外观:** 背景透明、关闭系统强制深色（`isForceDarkAllowed=false`），配色完全由页面自身的 `data-theme` 决定；应用内深浅经 `?theme=` 强制，普通浏览器没有该参数时跟随系统深浅（`prefers-color-scheme`），禁用 JS 时回退深色。

### Terminal Extra Keys
两行、每行八键、行高 48dp，键宽平分，键间 1dp 间隙，4dp 圆角；窄屏或大字号时每键保底 48dp 并横向滚动。标签使用 `labelMedium`，默认 `onSurface`；CTRL/ALT/SHIFT 激活时转 `primary`。行背景使用 `surface`，键盒铺 `surfaceContainer` 底色（激活时 `primaryContainer`），上下各留 2dp 让两行边界清晰，点击区仍为整行 48dp，不硬编码终端黑。

### Icons
尺寸统一 24dp、Material 图形。操作类优先用 `Icons.Default.*`（填充），说明类 ⓘ 使用轮廓的 `Icons.Outlined.Info`；图标清单见 `docs/design/material-icons.md`。确需自带矢量时，`Icon` 必须显式 `tint = LocalContentColor.current`，跟随主题内容色，不得固定内联白色。无引用的旧 drawable 及时删除。

**品牌标（Brand Mark）** 例外：不参与动态取色，固定「深底浅图形 / 浅底深图形」两套反色。暗夜界面用浅底 `#F4FAFB` + 深图形 `#0A0B0C`，明亮界面用黑底 + 白图形；应用名字标在浅底上加深为 `#00666E`、在深底上用品牌青蓝。关于页身份卡由 `ic_logo_mark` + `ic_logo_wordmark` 叠放，经 `ColorFilter.tint` 按 `pocketLogoColors(LocalPocketDarkTheme.current)` 着色；官网导航与页脚同规则切换 `logo-inverse.svg` / `logo.svg`；favicon 按 `prefers-color-scheme` 取对应一版（标签栏跟随系统深浅，不受页面 `data-theme` 控制）；通知栏小图标用 `ic_logo_mark` 白色剪影，由系统按通知底色着色；启动器图标保持固定黑底；闪屏底色**跟随内容主题**（应用内明亮：浅青白 `#F4FAFB`、暗夜：纯黑，与首帧内容背景无缝衔接，经 `values-night` 切换 `window_background`，深浅偏好经 SharedPreferences 镜像 + attachBaseContext 覆盖 uiMode 按应用内选择解析）；logo 为**徽章式**——自带与窗口底色反差的圆形徽章底（直径约 169dp，落在 192dp 安全区）：明亮模式黑徽章 + 白图形与品牌青文字（与启动器一致），暗夜模式浅青白徽章 + 深图形 `#0A0B0C` 与深青文字 `#00666E`，两版 `splash_logo` 经 `drawable-night` 切换，品牌青辉光保留在徽章外圈。

### Status & Selection
- **Installed:** 16dp Check 图标 + `labelMedium` 文案，使用 `tertiary`；整卡仍承担安装/更新入口。
- **Selected:** `surfaceContainerHigh` + 实心 `RadioButton`，不加描边。
- **Danger:** 仅文字与图标使用 `error`，需要分组时加 `HorizontalDivider`；不要整块铺红。
- **Warning:** 跳过/关闭/暂停/停止/重启类操作使用 `LocalPocketWarning`，同样只染文字与图标；确认弹窗用 `DialogState.Confirm.warning`，菜单项用 `ProjectContextMenu.warningKeys`。

## Do's and Don'ts

### Do:
- **Do** 从 `MaterialTheme.colorScheme` 取色；品牌青蓝只作为回退色板中的 `primary`。
- **Do** 复用 `ItemCard`、`ContentCard`、`SectionHeader`、`PageScaffold`，保持 16dp 卡片圆角与 16dp 屏幕边距。
- **Do** 用 `surface` → `surfaceContainer` → `surfaceContainerHigh` 建立层级，选中态用实心 RadioButton 表达。
- **Do** 保持 48×48dp 最小触控目标；终端按键行固定 48dp。
- **Do** 用 Title/Body/Label 的 Material 角色排版，正文与说明优先 `bodySmall` + `onSurfaceVariant`。
- **Do** 让顶栏标题单行省略并可跑马灯，操作区永远可见。

### Don't:
- **Don't** 引入浅色主题、玻璃拟态、渐变背景或装饰性阴影。
- **Don't** 在组件里硬编码 `#4DD0E1`、`#1E1E1E` 等颜色；动态取色会把它们变成孤岛。
- **Don't** 使用 Display/Headline 字号、衬线字体或自定义展示字体。
- **Don't** 把行内动作做成整宽实心按钮；实心按钮只留给屏幕级主操作。
- **Don't** 用颜色作为危险操作的唯一信号；保留文字说明与分隔线。
- **Don't** 依赖 `PocketOk` 等未接入主题的预留色；新增状态色必须先进入 `darkColorScheme`。
