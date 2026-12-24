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

> 本文档是**设计规范与行为约束**：色彩、排版、形状、组件与交互模式必须遵循的规则。
> 它规定「任何界面应该长什么样、如何表现」，不记录页面级功能清单与实现细节（功能行为见 `docs/PRD.md` 与源码，构建命令见 `docs/RID.md`）。
> 新增或修改界面时：先查本文的模式与规则；发现规则缺失，先补充规则再写界面。

## 1. Design North Star

**"The Field Kit"** —— PocketEnv 的界面是一套深色、模块化的随身工具包：每张卡片是一个独立零件，分区标题是隔层标签，青蓝只在需要动手的地方亮起。密度、扫描速度与可预期的 Material 3 行为优先于表现欲。视觉反参考：不做消费级社交的圆润多彩，不做玻璃拟态、渐变营销页，不做游戏化拟物。

「安静」来自纯黑背景与大块石墨色卡片的层级差，不靠阴影；「明确」来自整卡点击、文字按钮与错误色危险项。用户先看到内容，再看到操作。

**Key Characteristics:**
- 深色-only，纯黑窗口背景，石墨色内容层。
- 16dp 卡片圆角与 16dp 屏幕边距构成稳定的工具包网格。
- Material 3 默认字体阶梯，无自定义字体或展示型排版。
- 纯色调分层，无卡片阴影；选中态用高一层容器色 + 实心 RadioButton。
- 主操作是实心按钮，行内操作是文字按钮，危险操作使用 error 色。

## 2. Design Tokens

一切视觉属性从 token 取用：组件不得内联硬编码色值、字号或圆角；新增色必须先进入 `darkColorScheme`。

### Colors

调色板以青蓝为唯一强调色，黑与石墨灰承担绝大部分面积。完整角色映射见 `docs/design/material-colors.md`。

- **Primary** (#4DD0E1)：主操作、选中态、进度条与关键状态的唯一强调色。
- **Primary Container** (#004E57) / **On Primary Container** (#B4E8F0)：整块青色语义的容器角色。
- **Tertiary** (#66BB6A)：成功反馈色（已安装勾选与文字），不是第二个品牌色，不得扩展成装饰色。
- **Secondary** (#A5B4FC)：section 标题与重要标题文字，淡冷调层次，不作可操作色。
- **Neutral**：`#000000` 窗口背景；`#1C1B1F` 顶层 surface（终端按键栏）；`#211F26` 卡片默认底；`#2B2930` 选中/当前项「被拿起」层级；`#E6E1E5` 主文字；`#CAC4D0` 次要文字与元信息；`#49454F` 分隔线。
- **Error** (#EF5350)：破坏性操作，仅染文字与图标，不整块铺红。
- **Warning** (#FFB74D)：取消/跳过/关闭/暂停/重启等可中断操作；M3 无此槽位，经 `LocalPocketWarning` 下发，组件不得直接引用常量。

**The One Cyan Rule.** 青蓝只用于「可操作」或「已选中」信号；分区标题用中性色或 secondary 保持结构感而不暗示可点击；不做大面积青色背景或纯装饰。

**The Dynamic Fallback Rule.** 所有界面颜色必须从 `MaterialTheme.colorScheme` 取；`#4DD0E1` 只存在于回退色板。Android 12+ 动态取色默认关闭保证品牌一致性，用户开启后壁纸色优先。

### Typography

**Body Font:** Roboto（中文回退 Noto Sans CJK）；终端正文与 SSH 命令用平台等宽字体。

- **Title Large** (22sp/28sp)：TopAppBar 标题、抽屉标题。长标题先省略再跑马灯。
- **Title Medium** (16sp/24sp)：卡片标题、列表主行。
- **Title Small** (14sp/20sp)：Tab 标签。
- **Body Large** (16sp/24sp)：输入框内容、安装源卡主标签。
- **Body Medium** (14sp/20sp)：正文、对话框主体。
- **Body Small** (12sp/16sp)：副标题、说明、元信息、错误提示。
- **Label Large** (14sp/20sp)：分区标题、主要文字按钮。
- **Label Medium** (12sp/16sp)：额外按键、行内动作、字段标签。

**The No Display Type Rule.** 不使用 Display/Headline 字号，不引入衬线或装饰字体；层级靠 Title/Body/Label 与颜色建立。

**The One-Line Title Rule.** 顶栏标题单行：先 `Ellipsis`，再跑马灯展示全文；标题不得换行挤压操作区。

### Spacing & Grid

- 单列边到边结构：`Scaffold` + `CenterAlignedTopAppBar`（标题居中），内容区水平边距 16dp，卡片间距 8dp，分区标题上 8dp / 下 2dp。
- 列表行高不小于 56dp，触控目标不小于 48dp。
- 多级页面共用同一 16dp/8dp 节奏；`LazyColumn` 承担长列表。
- 所有页面 edge-to-edge：状态栏、导航栏、刘海与 IME inset 必须被消费；IME 弹出时收缩内容区而非遮挡输入。

### Shapes

卡片与内容容器 16dp，行内动作与抽屉动作 8dp，终端按键与输入框 4dp，对话框 28dp，按钮为胶囊全圆角。没有切角、斜边、拟物倒角或装饰性边框；卡片默认无边框，选中态经容器色层级表达。

### Elevation & Depth

不使用卡片阴影与任意 drop shadow，深度完全由色调表面层级表达：`background` → `surface` → `surfaceContainer` → `surfaceContainerHigh`。禁止用阴影弥补层级不清。

**The Tonal-Only Rule.** 卡片与列表永远扁平；层级只经 surface 角色表达，不使用描边。弹层（菜单/弹窗/抽屉）沿用 M3 组件自身浮层处理。

Snackbar 是临时浮层：`surfaceSnackbar` 色、12dp 阴影与细描边，以**模态遮罩**承载——点遮罩或返回即收起，倒计时或点操作结束；loading 模式用转圈代替图标，无倒计时与关闭按钮，遮罩与返回均不响应，只能由代码收起。

## 3. 核心交互模式（行为约束）

### 3.1 列表行

- **整行可点击**：行级导航/打开一律以整行为点击目标，行尾 20dp 向右箭头（`KeyboardArrowRight`，`onSurfaceVariant`）指示可点；不得只在行内放局部按钮承担「进入/打开」职责。`ItemCard` 已内置该行为：传 `onClick` 且无 `trailing` 时自动渲染行尾箭头。
- **行内动作**：只承载与整行默认动作**不同**的操作（如行点击展开、按钮只切换状态），用 `TextButton` 动词短词（安装/配置/停止）；未实装占位的动作按钮用 `outline` 深灰。
- **副标题**：`bodySmall` + `onSurfaceVariant`，最多 2 行省略；动态状态（已装列表、运行状态、当前值）放副标题，标题保持稳定名词。
- **长按**：删除/重命名/结束等次级操作放长按上下文菜单，不占可见界面；运行中需先确认再执行。

### 3.2 上下文菜单

- 一律锚定触发点（元素右缘或长按按压点），不用居中列表弹窗；宽度收敛 140–200dp，右缘对齐触发元素，超出窗口时夹回。
- 统一 1dp `outlineVariant` 描边 + 8dp 投影；点击外部或返回关闭，无关闭按钮，另提供「关闭」无障碍动作。
- **条目结构**：主标题（单行省略）+ 可选说明（`bodySmall` 次要色，单行省略）+ 行尾状态。
- **行尾状态语义**：当前项/已选项用 ✓（`Check`）；清单型选择（如安装状态）未选中项可带状态文本（如「未安装」，`bodySmall` 次要色）；✓ 与状态文本互斥，选中态永远优先。
- **危险项**：error 色 + `HorizontalDivider` 与普通项分隔。
- **未实装项**：warning 色并以分隔线分组，点击提示「开发中，敬请期待」。
- **长任务**：菜单动作触发的构建/安装跳转终端或输出弹窗执行，菜单不承担进度显示；执行完成返回原页刷新状态。
- **智能体等前置状态**：检测中/失败/未安装时菜单顶部给状态提示，并提供「重试检测」或「设置」入口。

### 3.3 设置选择与持久化

- 设置类选择（主题/镜像/字体/方案）经 DataStore 持久化，选择后即时生效，不重建页面；主题等外观变化即时换肤。
- 列表类选择统一为锚定上下文菜单；需要自由输入的（如自定义地址）走表单弹窗，输入框显式携带字段名 label。

### 3.4 折叠分组卡

多版本/多子项工具折叠为一张分组卡：默认折叠，标题显示条目数与已安装摘要；展开后逐个显示子卡，操作粒度到子项。普通工具用操作卡（标题行右侧动作 + 描述独立整行），与技能包卡同构。

### 3.5 浮层选型

- **需要等待**：Snackbar loading 模式，不用阻塞式居中弹窗或页内 spinner 占位。
- **纯内容展示（无操作）**：半屏底部弹窗 `BottomSheetDialog`（M3 `ModalBottomSheet` 封装）：初始约半屏，上拉最大 80% 屏高，底对齐贴屏幕底（经 navigationBars inset 避让），下拽把手/点遮罩/返回收起，无文字关闭按钮；执行中的输出弹窗禁止关闭并保留「停止」入口。纯内容不做成独立导航全页。
- **少量列表且仅点击**：锚定上下文菜单；超一屏清单保留独立列表页，点条目再弹详情半屏弹窗。
- **差异与命令输出渲染**：`DiffLogView` 统一配色——`@@` hunk 头 `secondary`、新增行 `tertiary`、删除行 `error`，文件头与提交元信息加粗，差异从顶部阅读。

### 3.6 文案约束

- **单语言自然名**：每种语言的界面只展示本语言的名称，不并列他语言名（中文字体名不夹带英文，英文名不夹带中文）。名称走 string 资源，禁硬编码。
- **菜单说明 ≤12 字**（中文）：条目说明保持可扫读；更多信息放详情或弹窗，不堆进菜单。
- 按钮与菜单项用动词开头的短词；错误文案必须含原因或退出码，不掩盖失败。
- 破坏性操作必须二次确认，确认弹窗复用 `DialogState.Confirm`；破坏项在列表中固定末位并以 error 色标题提示风险。

### 3.7 状态与选色语义

- **8dp 状态圆点**：`tertiary` 就绪/运行中/无变动；`onSurfaceVariant` 中性/未运行；Warning 修改类（修改 M、未跟踪 ?）；`error` 异常/删除/冲突；`secondary` 转移类（重命名/复制）；`outlineVariant` 忽略。文件树状态字母与图标同色渲染。
- **状态表达**：只染文字、图标与圆点，不整块铺色；Selected 用 `surfaceContainerHigh` + 实心 `RadioButton`，不加描边。
- **已安装**：`tertiary` Check 图标 + `labelMedium` 文案；整卡仍是安装/更新入口。

## 4. 组件规范

### Buttons

- 胶囊形、高 40dp、触控目标扩展到 48dp；ripple 与焦点指示用 M3 默认。
- **Primary**：实心 `primary` + `onPrimary`，只用于屏幕级提交（安装/继续/重试）。
- **Text**：行内动作、取消、跳过与配置，默认 `primary` 文字；危险动作用 `error`，可中断动作用 `LocalPocketWarning`；卡片尾部文字按钮 8dp 水平内边距，依赖 Material 最小触控 48dp。
- 工具卡操作统一放标题行右侧与标题垂直居中，描述独立整行置于其下。

### Cards / Containers

16dp 圆角；默认 `surfaceContainer`，选中/当前项 `surfaceContainerHigh`；无阴影、默认无边框；条目卡 16dp/14dp 内边距，内容卡 16dp，内含 RadioButton 的卡用 12dp/6dp（自身留白补偿）。

### Status Chips

`FlowRow` 环境状态条：每 chip 自带全圆角 `surfaceContainer` 背景，超宽换行，chip 间距 8dp；chip 内行首 6dp 状态圆点（`CircleShape`）+ `labelSmall` 文案，圆点色按 3.7 语义，文案统一 `onSurfaceVariant`。

### Inputs / Fields

`OutlinedTextField`：4dp 圆角、1dp outline、透明底；label 常驻走浮动标签，placeholder 只作示例；错误态 `isError` + `bodySmall` error 文案紧贴字段下方 4dp；焦点用 M3 默认主色描边与光标。弹窗 `Input`/`Form`/`Checklist` 必须显式提供字段名 label，不在框外另起小标题。

### Terminal Extra Keys

两行每行八键、行高 48dp、键宽平分、1dp 间隙、4dp 圆角；窄屏或大字号每键保底 48dp 并横向滚动。标签 `labelMedium` 默认 `onSurface`，CTRL/ALT/SHIFT 激活转 `primary`；行背景 `surface`，键盒 `surfaceContainer`（激活 `primaryContainer`），不硬编码终端黑。

### Icons

24dp、Material 图形；操作类用 `Icons.Default.*`（填充），说明类 ⓘ 用 `Icons.Outlined.Info`；图标清单见 `docs/design/material-icons.md`。自带矢量必须 `tint = LocalContentColor.current` 跟随内容色，不得固定内联白色；无引用的旧 drawable 及时删除。

**品牌标例外**：不参与动态取色，固定「深底浅图形 / 浅底深图形」两套反色；暗夜用浅底 `#F4FAFB` + 深图形 `#0A0B0C`，明亮用黑底 + 白图形与品牌青文字（浅底字标加深 `#00666E`）。徽章式 logo 自带与窗口底色反差的圆形徽章底；官网导航/页脚按深浅切换 `logo-inverse.svg` / `logo.svg`；favicon 按 `prefers-color-scheme` 取对应版；启动器固定黑底；闪屏底色跟随内容主题。

## 5. 平台行为约束

- **WebView 主题**：应用内 WebView 背景透明、关闭系统强制深色，配色完全由页面 `data-theme` 决定；应用内深浅经 `?theme=light|dark` 查询参数传递，站内导航保留该参数，外部网站不追加。生命周期只跟初始地址，主题变化仅脚本改 `data-theme`，不销毁或重载页面，保留滚动与页内状态。
- **官网防缓存**：官网域名下页面（首页、隐私政策、用户协议）禁用缓存，更新后应用内立即生效；离开官网恢复默认缓存。无 `?theme=` 的普通浏览器跟随 `prefers-color-scheme`，禁 JS 回退深色。
- **浏览模式顶栏**：返回兼后退，前进紧随（不可前进时禁用）；标题居中，更多菜单留右缘；菜单项文字前带同色图标，禁用项随文字变灰。

## 6. Do's and Don'ts

### Do:

- **Do** 从 `MaterialTheme.colorScheme` 取色；品牌青蓝只作为回退色板中的 `primary`。
- **Do** 复用 `ItemCard`、`ContentCard`、`SectionHeader`、`PageScaffold`，保持 16dp 圆角与 16dp 屏幕边距。
- **Do** 用 `surface` → `surfaceContainer` → `surfaceContainerHigh` 建立层级，选中态用实心 RadioButton 表达。
- **Do** 行级导航整行可点击并以行尾箭头指示；行内按钮只承担不同动作。
- **Do** 保持 48×48dp 最小触控目标；终端按键行固定 48dp。
- **Do** 用 Title/Body/Label 角色排版，正文与说明优先 `bodySmall` + `onSurfaceVariant`。
- **Do** 让顶栏标题单行省略并可跑马灯，操作区永远可见。
- **Do** 新界面先对照第 3 节模式，缺规则先补规则。

### Don't:

- **Don't** 引入浅色主题、玻璃拟态、渐变背景或装饰性阴影。
- **Don't** 在组件里硬编码 `#4DD0E1`、`#1E1E1E` 等颜色；动态取色会把它们变成孤岛。
- **Don't** 使用 Display/Headline 字号、衬线字体或自定义展示字体。
- **Don't** 把行内动作做成整宽实心按钮；实心按钮只留给屏幕级主操作。
- **Don't** 用颜色作为危险操作的唯一信号；保留文字说明与分隔线。
- **Don't** 在菜单里用居中列表弹窗；列表选择一律锚定触发元素。
- **Don't** 在界面文案中并列双语名称（如中文名后括注英文名）；每种语言只展示本语言自然名。
- **Don't** 让菜单条目说明超过 12 字（中文）；更多信息放详情或弹窗。
- **Don't** 依赖 `PocketOk` 等未接入主题的预留色；新增状态色必须先进入 `darkColorScheme`。
