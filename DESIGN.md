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
  surface-container-low: "#17161A"
  surface-container: "#211F26"
  surface-container-high: "#2B2930"
  surface-snackbar: "#3A3740"
  on-surface: "#E6E1E5"
  on-surface-variant: "#CAC4D0"
  outline: "#7A737C"
  outline-variant: "#49454F"
  error: "#EF5350"
  on-error: "#FFFFFF"
  error-container: "#8C1D18"
  on-error-container: "#F9DEDC"
  tertiary: "#66BB6A"
  secondary: "#A5B4FC"
  warning: "#FFB74D"
  snackbar-success: "#17421B"
  snackbar-warning: "#3E2A00"
  snackbar-error: "#4A1416"
  brand-mark-figure: "#0A0B0C"
  light-primary: "#00666E"
  light-on-primary: "#FFFFFF"
  light-primary-container: "#9CF1F7"
  light-on-primary-container: "#002023"
  light-background: "#F4FAFB"
  light-surface: "#F4FAFB"
  light-surface-container-low: "#EEF4F5"
  light-surface-container: "#E9EFEF"
  light-surface-container-high: "#E3E9EA"
  light-on-surface: "#161D1E"
  light-on-surface-variant: "#3F4849"
  light-outline: "#6F797A"
  light-outline-variant: "#BFC8C9"
  light-error: "#BA1A1A"
  light-error-container: "#FFDAD6"
  light-on-error-container: "#410002"
  light-tertiary: "#38693C"
  light-secondary: "#44549F"
  light-warning: "#7E5700"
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
  label-small:
    fontFamily: "Roboto, Noto Sans CJK SC, sans-serif"
    fontSize: "11sp"
    fontWeight: 500
    lineHeight: "16sp"
rounded:
  card: "16dp"
  action: "8dp"
  key: "4dp"
  field: "9999dp"
  dialog: "28dp"
  pill: "9999dp"
spacing:
  screen: "16dp"
  list-gap: "8dp"
  card-padding: "16dp"
  section-card-padding-y: "14dp"
  section-top: "8dp"
  section-bottom: "2dp"
  key-height: "48dp"
components:
  card-item:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    typography: "{typography.title-medium}"
    rounded: "{rounded.card}"
    padding: "16dp"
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
    typography: "{typography.body-medium}"
    rounded: "{rounded.field}"
    padding: "4dp 4dp 4dp 12dp"
    height: "44dp"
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
> 它规定「任何界面应该长什么样、如何表现」，不记录页面级功能清单与实现细节（功能行为见 `PRODUCT.md` 与源码，构建命令见 `docs/RID.md`；设计层的具体类名/API 与实现约定见 `docs/RID.md` 的「设计实现约定」）。
> 新增或修改界面时：先查本文的模式与规则；发现规则缺失，先补充规则再写界面。

## 1. Design North Star

**"The Field Kit"** —— PocketEnv 的界面是一套深色优先、模块化的随身工具包：每张卡片是一个独立零件，分区标题是隔层标签，青蓝只在需要动手的地方亮起。密度、扫描速度与可预期的 Material 3 行为优先于表现欲。视觉反参考：不做消费级社交的圆润多彩，不做玻璃拟态、渐变营销页，不做游戏化拟物。

「安静」来自深浅两套色板里背景与卡片色的大层级差，不靠阴影；「明确」来自整卡点击、文字按钮与错误色危险项。用户先看到内容，再看到操作。深色是默认观感与品牌基准；浅色模式是一等公民，由品牌青蓝按 M3 色调规则推导，不是深色的简单反色。

**Key Characteristics:**
- 深色优先，深色/浅色/跟随系统三态主题，深浅双板同槽位一一对应。
- 16dp 卡片圆角与 16dp 屏幕边距构成稳定的工具包网格。
- Material 3 默认字体阶梯，无自定义字体或展示型排版。
- 纯色调分层，无卡片阴影；选中态用高一层容器色 + 实心单选按钮。
- 主操作是实心按钮，行内操作是文字按钮，危险操作使用 error 色。

## 2. Design Tokens

一切视觉属性从 token 取用：组件不得内联硬编码色值、字号或圆角；新增色必须同时进入深浅两套色板。

### Colors

调色板以青蓝为唯一强调色。深色板以纯黑与石墨灰承担绝大部分面积；浅色板由品牌青蓝（hue≈187°）按 M3 色调规则推导。深浅两板的完整角色定义见下方对照表与主题色板（对应实现见 `docs/RID.md` 的「设计实现约定」）。

**深浅对照（核心角色）：**

| 角色 | 深色 | 浅色 |
|---|---|---|
| primary / onPrimary | `#4DD0E1` / `#001E21` | `#00666E` / `#FFFFFF` |
| primaryContainer / on | `#004E57` / `#B4E8F0` | `#9CF1F7` / `#002023` |
| background / surface | `#000000` / `#1C1B1F` | `#F4FAFB` / `#F4FAFB` |
| surfaceContainerLow | `#17161A` | `#EEF4F5` |
| surfaceContainer | `#211F26` | `#E9EFEF` |
| surfaceContainerHigh | `#2B2930` | `#E3E9EA` |
| onSurface / onSurfaceVariant | `#E6E1E5` / `#CAC4D0` | `#161D1E` / `#3F4849` |
| outline / outlineVariant | `#7A737C` / `#49454F` | `#6F797A` / `#BFC8C9` |
| error / onError | `#EF5350` / `#FFFFFF` | `#BA1A1A` / `#FFFFFF` |
| errorContainer / on | `#8C1D18` / `#F9DEDC` | `#FFDAD6` / `#410002` |
| tertiary / secondary | `#66BB6A` / `#A5B4FC` | `#38693C` / `#44549F` |

- **Tertiary**：成功反馈色（已安装勾选与文字），不是第二个品牌色，不得扩展成装饰色。
- **Secondary**：section 标题与重要标题文字，淡冷调层次，不作可操作色。
- **Error**：破坏性操作，仅染文字与图标，不整块铺红；`errorContainer`/`onErrorContainer` 只用于小尺寸状态徽标（如「有新版本」），不用作整卡或整屏底。
- **内嵌只读区**：命令日志、差异视图等只读区块用 `surfaceContainerLow`，比卡片再低一档，避免与页面卡片同色。
- **Warning**：取消/跳过/关闭/暂停/重启等可中断操作；M3 无此槽位，经主题语义色下发，组件不得直接引用常量；下发值按深浅切换（深色 `#FFB74D`、浅色 `#7E5700`）。
- **Snackbar 语义容器**：靠色相区分成功/警告/失败（`#17421B`/`#3E2A00`/`#4A1416`），其上正文用配套浅色高对比文字。

**The One Cyan Rule.** 青蓝只用于「可操作」或「已选中」信号；分区标题用中性色或 secondary 保持结构感而不暗示可点击；不做大面积青色背景或纯装饰。

**The Contrast Floor Rule.** 正文与次要文字对各自承载背景不低于 4.5:1，大字（≥18sp 或 ≥14sp 加粗）不低于 3:1；非文字 UI（图标、状态点、焦点环、控件边界）对承载背景不低于 3:1；填充型 chip/徽标凭内部文字对比度达标即可（PRO 徽标文字 `onPrimaryContainer/primaryContainer` 约 7.1:1）。新增深浅色组合必须按此核查。现行基线（实测，均达标）：深色 `onSurface/surfaceContainer` 12.6:1、`onSurfaceVariant` 9.6:1、Warning 9.4:1；浅色 `onSurface` 14.7:1、`onSurfaceVariant` 8.1:1、`primary/background` 6.4:1、Warning 浅变体 5.6:1；内嵌区与错误容器：深色 `onSurfaceVariant/surfaceContainerLow` 10.6:1、`onErrorContainer/errorContainer` 7.2:1，浅色 8.5:1 与 13.3:1；ANSI 16 色对日志底最低 5.2:1（深）/ 4.6:1（浅）。

**The Theme Triplet Rule.** 主题为深色/浅色/跟随系统三态，默认跟随系统；选择经本地持久化，切换即时换肤、不重建页面。

**The Dual Palette Rule.** 深浅两板槽位一一对应；新增颜色必须同时进入深浅两套色板，只配一套不得合入。

**The Dynamic Fallback Rule.** 所有界面颜色必须从主题色板取；品牌青蓝只存在于回退色板。Android 12+ 动态取色默认关闭保证品牌一致性，用户开启后壁纸色按解析深浅取系统动态取色方案。

**The Resolved-Shade Rule.** 组件颜色不得自行判断系统深浅；需要「与观感一致」的行为（编辑器默认配色、品牌标、系统栏图标）一律用主题下发的解析深浅结果。

### Typography

**Body Font:** Roboto（中文回退 Noto Sans CJK）；终端正文与 SSH 命令用平台等宽字体。

- **Title Large** (22sp/28sp)：TopAppBar 标题、抽屉标题。长标题先省略再跑马灯。
- **Title Medium** (16sp/24sp)：卡片标题、列表主行。
- **Title Small** (14sp/20sp)：Tab 标签。
- **Body Large** (16sp/24sp)：安装源卡主标签。
- **Body Medium** (14sp/20sp)：正文、对话框主体、输入框内容。
- **Body Small** (12sp/16sp)：副标题、说明、元信息、错误提示。
- **Label Large** (14sp/20sp)：分区标题、主要文字按钮。
- **Label Medium** (12sp/16sp)：额外按键、行内动作、字段标签。
- **Label Small** (11sp/16sp)：状态 chip 文案、极小标签。

**The No Display Type Rule.** 不使用 Display/Headline 字号，不引入衬线或装饰字体；层级靠 Title/Body/Label 与颜色建立。

**The One-Line Title Rule.** 顶栏标题单行：先省略号截断，再跑马灯展示全文；标题不得换行挤压操作区。

### Spacing & Grid

- 单列边到边结构：页面脚手架 + 居中顶栏（标题居中），内容区水平边距 16dp，卡片间距 8dp，分区标题上 8dp / 下 2dp。
- 列表行高不小于 56dp，触控目标不小于 48dp。
- 多级页面共用同一 16dp/8dp 节奏；长列表用懒加载虚拟化列表承担。
- 所有页面 edge-to-edge：状态栏、导航栏、刘海与 IME inset 必须被消费；IME 弹出时收缩内容区而非遮挡输入。

**自适应（Adaptivity）约束：**
- 手机单列是唯一布局：产品仅面向 arm64-v8a 手机（见 `PRODUCT.md`），不设平板目标，故单列为有意取舍；横屏、折叠与多窗口只让单列伸缩，网格（16dp/8dp）与组件形态不变，不因宽屏改双栏，也不引入导航栏/双栏布局。
- 紧凑高度（IME 弹出或横屏矮屏）：聚焦输入时收起次级分组与说明区，把空间让给输入与结果；离开焦点恢复。
- 大字号：文本区跟随 sp 缩放并以行数上限省略兜底，不换行撑破卡片；dp 保底的控件（终端按键 48dp）保持固定，必要时横向滚动。
- **不做窗口尺寸适配**：不引入 `WindowWidthSizeClass`、导航轨或双栏；折叠屏展开态与分屏只让单列伸缩，16dp/8dp 节奏与组件形态不变。该取舍以「仅 arm64 手机」定位为前提，未来若支持平板需重做本节。

### Shapes

卡片与内容容器 16dp，行内动作与抽屉动作 8dp，终端按键 4dp，输入框与按钮为胶囊全圆角（CircleShape），对话框 28dp。没有切角、斜边、拟物倒角或装饰性边框；卡片默认无边框，选中态经容器色层级表达。

### Elevation & Depth

不使用卡片阴影与任意 drop shadow，深度完全由色调表面层级表达：页面底为 `background`/`surface`，卡片 `surfaceContainer`，选中/展开 `surfaceContainerHigh`，内嵌只读区（日志、差异）`surfaceContainerLow` 比卡片再低一档。禁止用阴影弥补层级不清。

**The Tonal-Only Rule.** 卡片与列表永远扁平；层级只经 surface 角色表达，不使用描边。弹层（菜单/弹窗/抽屉）沿用 M3 组件自身浮层处理——Snackbar 与上下文菜单等**临时浮层是 Tonal-Only 的显式例外**，允许按浮层语义使用投影与细描边（见下）。

Snackbar 是临时浮层：`surface-snackbar` 色、12dp 阴影与细描边，以**模态遮罩**承载——点遮罩或返回即收起，倒计时或点操作结束；loading 模式用转圈代替图标，无倒计时与关闭按钮，遮罩与返回均不响应，只能由代码收起。

### Motion

- 过渡遵循 Material 3 运动模式：容器变换（container transform）、共享轴（shared-axis）、淡入淡出（fade-through）；时长与缓动用 M3 标准（短 150–200ms、中 250–300ms、标准缓动）。
- **The Reduce Motion Rule.** 系统「移除动画」开启时，一律降级为瞬时切换或 crossfade，不保留位移/缩放/长过渡；Snackbar 与浮层过渡同受此约束。
- 仅用过渡表达层级与状态变化，不做装饰性循环动画或营销式动效；等待一律用转圈（M3 进度指示），不做自定义循环动画。

## 3. 核心交互模式（行为约束）

### 3.1 列表行

- **整行可点击**：行级导航/打开一律以整行为点击目标，行尾 20dp 向右箭头（`KeyboardArrowRight`，`onSurfaceVariant`）指示可点；不得只在行内放局部按钮承担「进入/打开」职责。`ItemCard` 已内置该行为：传入点击回调且无行尾动作时自动渲染行尾箭头。
- **行内动作**：只承载与整行默认动作**不同**的操作（如行点击展开、按钮只切换状态），用文字按钮动词短词（安装/配置/停止）；未实装占位的动作按钮用 warning 语义色（与 3.6 未实装项一致，实测 9.4:1/5.6:1 达标）。
- **副标题**：`bodySmall` + `onSurfaceVariant`，最多 2 行省略；动态状态（已装列表、运行状态、当前值）放副标题，标题保持稳定名词。
- **Pro 专属入口**：行尾 `PRO` 徽标（`primaryContainer` 小号标签），点击弹专业版引导（「专业版专属功能，免费但不开源」+「看专业版」，点击以应用内内置网页打开官网专业版介绍/下载页），不展开上下文菜单；与未实装项的「开发中」提示语义区分。关于页身份卡在版本号之下、检查更新之上水平居中展示「开源版 / 专业版 / 桌面版」三枚版本入口 chip，分别应用内打开官网首页、`professional.html` 与 `desktop.html`（页面为PADE规划页，展示「规划中，敬请期待」）。
- **长按**：删除/重命名/结束等次级操作放长按上下文菜单，不占可见界面；运行中需先确认再执行。

### 3.2 上下文菜单

- 一律锚定触发点（元素右缘或长按按压点），不用居中列表弹窗；宽度收敛 140–200dp，右缘对齐触发元素，超出窗口时夹回。
- 统一 1dp `outlineVariant` 描边 + 8dp 投影；点击外部或返回关闭，无关闭按钮，另提供「关闭」无障碍动作。
- **条目结构**：主标题（单行省略）+ 可选说明（`bodySmall` 次要色，单行省略）+ 行尾状态。
- **行尾状态语义**：当前项/已选项用 ✓（`Check`）；清单型选择（如安装状态）未选中项可带状态文本（如「未安装」，`bodySmall` 次要色）；✓ 与状态文本互斥，选中态永远优先。
- **危险项**：error 色 + 分隔线与普通项分隔。
- **未实装项**：warning 色并以分隔线分组，点击提示「开发中，敬请期待」。
- **长任务**：菜单动作触发的构建/安装跳转终端或输出弹窗执行，菜单不承担进度显示；执行完成返回原页刷新状态。
- **智能体等前置状态**：检测中/失败/未安装时菜单顶部给状态提示，并提供「重试检测」或「设置」入口。

### 3.3 设置选择与持久化

- 设置类选择（主题/镜像/字体/方案）经本地持久化，选择后即时生效，不重建页面；主题等外观变化即时换肤。
- 列表类选择统一为锚定上下文菜单；需要自由输入的（如自定义地址）走表单弹窗，输入框显式携带字段名标签。

### 3.4 折叠分组卡

多版本/多子项工具折叠为一张分组卡：默认折叠，标题显示条目数与已安装摘要；展开后逐个显示子卡，操作粒度到子项。单版本工具（Android NDK、PHP、Go 等）也先收进单成员分组卡，后续追加版本即可共存。普通工具用操作卡（标题行右侧动作 + 描述独立整行），与技能包卡同构。

### 3.5 浮层选型

- **需要等待**：Snackbar loading 模式，不用阻塞式居中弹窗或页内 spinner 占位。
- **纯内容展示（无操作）**：半屏底部弹窗（M3 底部弹窗）：初始约半屏，上拉最大 80% 屏高，底对齐贴屏幕底（经 navigationBars inset 避让），下拽把手/点遮罩/返回收起，无文字关闭按钮；执行中的输出弹窗禁止关闭并保留「停止」入口。纯内容不做成独立导航全页。
- **少量列表且仅点击**：锚定上下文菜单；超一屏清单保留独立列表页，点条目再弹详情半屏弹窗。
- **差异与命令输出渲染**：`DiffLogView` 统一配色——`@@` hunk 头 `secondary`、新增行 `tertiary`、删除行 `error`，文件头与提交元信息加粗，差异从顶部阅读。
- **提示必须被播报**：Snackbar 正文是实时区域——错误用打断级（`Assertive`），其余与等待态用排队级（`Polite`）；瞬时提示不能只有视觉通道，遮罩与倒计时收起前也必须先播报文案。
- **日志内嵌区配色**：CLI 日志/命令输出用 `surfaceContainerLow` 底 + `bodySmall` 等宽正文；ANSI 16 色按深浅各一套（深色按深底调过对比度、浅色取 GitHub Light 方案），两套都必须满足正文 ≥4.5:1，不共用一套调色板。

### 3.6 文案约束

- **单语言自然名**：每种语言的界面只展示本语言的名称，不并列他语言名（中文字体名不夹带英文，英文名不夹带中文）。名称走本地化资源，禁硬编码。
- **菜单说明 ≤12 字**（中文）：条目说明保持可扫读；更多信息放详情或弹窗，不堆进菜单。
- 按钮与菜单项用动词开头的短词；错误文案必须含原因或退出码，不掩盖失败。
- 破坏性操作必须二次确认，确认弹窗复用统一的确认弹窗；破坏项在列表中固定末位并以 error 色标题提示风险。

### 3.7 状态与选色语义

- **8dp 状态圆点**：`tertiary` 就绪/运行中/无变动；`onSurfaceVariant` 中性/未运行；Warning 修改类（修改 M、新增 A、未跟踪 ?）；`error` 异常/删除/冲突（D/U）；`secondary` 转移类（重命名 R/复制 C）；`outline` 忽略 `!`（实测深 3.55:1 / 浅 3.85:1，均达非文字 3:1 且区别于中性）。
- **文件树状态呈现**：目录行的 `M`/`H` 不显示字母，改 8dp 同色圆点（与状态点同径同色）；其余状态（A/D/R/C/U/?/!）与所有文件行仍用字母，字母与图标同色渲染。读屏描述始终保留「状态词 · 路径」完整语义，不因换成圆点而丢失状态。
- **状态表达**：只染文字、图标与圆点，不整块铺色；Selected 用 `surfaceContainerHigh` + 实心单选按钮，不加描边。
- **已安装**：`tertiary` Check 图标 + `labelMedium` 文案；整卡仍是安装/更新入口。

### 3.8 页内搜索与折叠分区

- **分区卡片**：分区头独立成卡，16dp 圆角、`surfaceContainer` 底，展开态用 `surfaceContainerHigh`；卡片头显示「分区名 + 条目数 + 展开箭头」，收起态副标题列出条目名（分隔符连接、单行省略）；整卡可点切换，展开后只留标题与箭头，展开出的条目卡保持现有卡片样式与 8dp 间距。
- **页内手风琴**：环境页与智能页各自最多展开一个分区，展开新分区自动收起同页旧分区；离开设置页清空页内搜索与折叠状态，下次进入回到全收起。环境页「网络服务」（SSH 服务、FTP 服务、基于 nginx 的 HTTP 服务、基于 frp 的内网穿透服务占位壳）位于「语言运行时」之前，与普通分区共用卡片折叠、搜索与手风琴；不再单列 Web 服务器分区，仅保留 nginx 作为 HTTP 服务实现（名称小写 nginx），不提供 Apache/Caddy。
- **搜索固定在滚动区之外**：环境 / 智能页的搜索框放在标签栏下，不随内容滚动；匹配当前语言的条目名、简介、分区名与条目 id，大小写不敏感，空白视为未搜索。
- **搜索态强制展开**：命中分区与多版本分组直接展开，只渲染命中卡片，分区卡按实际渲染的卡片数计数，且此时分区卡不可折叠（不改写折叠集合）；无命中给回显关键词的空态与「清除搜索」；进入与清空搜索都回到顶部。
- **分区卡可访问性**：分区卡最小高度 56dp（触控目标不小于 48dp），读屏经状态描述播报「已展开 / 已收起」，可折叠时暴露按钮角色。

### 3.9 焦点管理与阅读顺序

- 打开弹窗/菜单/表单时，焦点移入首个可交互元素；关闭后焦点回到触发元素，不丢失。
- 模态浮层内焦点循环封闭，不逃逸到下层内容；系统返回或「关闭」动作后按原顺序继续。
- 长列表项按视觉顺序进入读屏焦点；分区行折叠状态经读屏状态描述播报（见 3.8）。

### 3.10 Git 侧边栏（文件树）

- **入口分工**：分组标题栏右侧并排三个图标按钮——图例（ⓘ，弹锚定弹层「文件列表说明」）、刷新状态（循环箭头）、设置（齿轮）。刷新只重读工作区状态；齿轮进入设置页并**预填 Git 工具名作为搜索关键词、展开 Git 卡**，不展开全部分区；两者并存，不互相替代。
- **目录聚合状态**：目录行按子树最强状态聚合（优先级 U > D > M > A > R > C > ?），`M`/`H` 用 8dp 圆点（见 3.7），其余状态保留字母；状态未知时不提供暂存/放弃操作。
- **目录路径压缩**：与变更情况弹窗一致，仅有一个子目录且唯一子项为目录的链合并为 `a/b/c` 复合路径单行展示（唯一子项为文件时不压缩），状态聚合与长按路径沿用最深目录。
- **图例弹层**：沿用 3.2 的锚定弹层规范（1dp `outlineVariant` + 8dp 投影），逐行「字母 + 状态词 + 中文释义」；`H`、`M` 两行行尾追加同色 8dp 圆点与「目录」小字，说明目录按圆点看；末行给长按提示。图例不新增独立分组行，避免弹层超高触发滚动。
- **长按操作**：文件行与目录行长按弹操作菜单（暂存/放弃/重命名/删除），运行中先确认；菜单不承担进度显示。

## 4. 组件规范

### Buttons

- 胶囊形、高 40dp、触控目标扩展到 48dp；ripple 与焦点指示用 M3 默认。
- **Primary**：实心 `primary` + `onPrimary`，只用于屏幕级提交（安装/继续/重试）。
- **Text**：行内动作、取消、跳过与配置，默认 `primary` 文字；危险动作用 `error`，可中断动作用 warning 语义色；卡片尾部文字按钮 8dp 水平内边距，依赖 Material 最小触控 48dp。
- **弹窗底部操作栏**：一律用可点击文本（文字按钮，无背景填充），不用带背景的实心按钮；取消/跳过/稍后用 warning 警告色，不可逆操作（删除/重置/卸载等）用 `error` 危险色，其余主操作用 `primary`。
- 工具卡操作统一放标题行右侧与标题垂直居中，描述独立整行置于其下。

### Cards / Containers

16dp 圆角；默认 `surfaceContainer`，选中/当前项/展开分区卡 `surfaceContainerHigh`；无阴影、默认无边框；条目卡四边 16dp（垂直 16dp 与 24sp 标题行共同保证 56dp 行高），分区头卡 16dp/14dp 且最小高度 56dp，内容卡 16dp，内含单选按钮的卡用 12dp/6dp（自身留白补偿）。内嵌只读区（命令日志、差异视图）用 `surfaceContainerLow`，比卡片再低一档以区分。

### Status Chips

流式换行环境状态条：每 chip 自带全圆角背景，超宽换行，chip 间距 8dp；正常态（Ubuntu 就绪、服务运行中）用 `tertiaryContainer` 浅绿背景，其余维持 `surfaceContainer`。chip 内行首 6dp 状态圆点（圆形）+ 10sp 文案，圆点色按 3.7 语义，文案统一 `onSurfaceVariant`。

### Inputs / Fields

统一输入框 `PocketTextField`：胶囊全圆角（`CircleShape`）、1dp outline、透明底；单行固定 44dp 高，多行最小 44dp 并随内容增高；默认内边距左右 12dp/4dp、上下 4dp。标签常驻走浮动标签，占位文本只作示例；错误态 + `bodySmall` error 文案紧贴字段下方 4dp；焦点用 M3 默认主色描边与光标。弹窗输入/表单必须显式提供字段名标签，不在框外另起小标题。

**可清空输入**：自由文本输入框尾部带清空图标（❌ `Clear`，`onSurfaceVariant`），仅当内容非空时显示，点击清空输入（无障碍描述用「清空输入」）。可编辑下拉框（带下拉箭头）不叠加清空图标，避免与下拉指示拥挤。

### Terminal Extra Keys

两行每行八键、行高 48dp、键宽平分、1dp 间隙、4dp 圆角；窄屏或大字号每键保底 48dp 并横向滚动。标签 `labelMedium` 默认 `onSurface`，CTRL/ALT/SHIFT 激活转 `primary`；行背景 `surface`，键盒 `surfaceContainer`（激活 `primaryContainer`），不硬编码终端黑。终端画布底色跟解析深浅：深色 `#000000`、浅色 `#FFFFFF`；默认前景、背景与 ANSI 16 色同随深浅切换（浅色为 GitHub Light 方案，集中在终端配色，实现见 `docs/RID.md`；命令日志视图共用同一深浅规则，见 3.5）。画布底色必须等于模拟器默认背景色——整块画布由背景呈现，二者不一致会露底。程序运行期若终端改写默认前景/背景，画布仍保持应用主题色，属已知取舍。

### Icons

24dp、Material 图形；操作类用填充图标，说明类 ⓘ 用描边信息图标。自带矢量必须跟随内容色，不得固定内联白色；无引用的旧图形及时删除。

**品牌标例外**：不参与动态取色，也不随界面深浅反色，统一为深青底 `#00666E` + 白色图形与字标；关于页身份卡、官网导航/页脚、站点图标、启动器图标共用同一版。徽章式 logo 自带与窗口底色反差的圆形徽章底；闪屏底色跟随内容主题。

## 5. 平台行为约束

- **系统栏与返回**：edge-to-edge 下状态栏与导航栏一律透明，系统图标随解析深浅翻转——深色浅图标、浅色深图标，主题切换时重复调用刷新；系统 Back 始终可用，配合预测性返回手势，不得劫持或禁用。
- **WebView 主题**：应用内 WebView 背景透明、关闭系统强制深色，配色完全由页面主题属性决定；应用内深浅经主题查询参数传递，站内导航保留该参数，外部网站不追加。生命周期只跟初始地址，主题变化仅改页面主题，不销毁或重载页面，保留滚动与页内状态。
- **官网防缓存**：官网域名下页面（首页、隐私政策、用户协议）禁用缓存，更新后应用内立即生效；离开官网恢复默认缓存。无主题参数的普通浏览器默认浅色配色，禁 JS 回退浅色。
- **浏览模式顶栏**：返回兼后退，前进紧随（不可前进时禁用）；标题居中，更多菜单留右缘；菜单项文字前带同色图标，禁用项随文字变灰。
- **官网响应式（Website Responsive）**：官网以「移动端单列、桌面端居中容器加宽」为基准，不引入多栏营销布局；凡表格类内容必须可横向滚动。宽表（如对比矩阵）契约：① 外层滚动容器 `overflow-x:auto` + 手机惯性滚动（`-webkit-overflow-scrolling:touch`），并带 `aria-label` 提示；② 行标题/维度首列 `position:sticky; left:0`，带底色与右侧阴影，滚动可对照；③ 被强调列（当前产品）紧随粘性首列，用 accent 底色 + 1px `accent-dim` 描边，初始即可见；④ 类别分组行用 `bg-soft` 底 + 次要色小字，随表横向；⑤ 断点：桌面（≥1200px）表格分区容器可加宽（≤1920px/96vw）减滚动，手机（<768px）收敛单元格 padding 10px 与字号 0.85rem；⑥ 手机顶部给「← 横向滑动查看全部 →」提示。手机端不重排为卡片堆叠，保持表格语义与逐维横比，只做滚动 + 粘性适配。

## 6. Do's and Don'ts

### Do:

- **Do** 从主题色板取色；品牌青蓝只作为回退色板中的 `primary`。
- **Do** 复用 `ItemCard`、`ContentCard`、`SectionHeader`、`PageScaffold`，保持 16dp 圆角与 16dp 屏幕边距。
- **Do** 用 `surface` → `surfaceContainer` → `surfaceContainerHigh` 建立层级，选中态用实心单选按钮表达。
- **Do** 行级导航整行可点击并以行尾箭头指示；行内按钮只承担不同动作。
- **Do** 保持 48×48dp 最小触控目标；终端按键行固定 48dp。
- **Do** 用 Title/Body/Label 角色排版，正文与说明优先 `bodySmall` + `onSurfaceVariant`。
- **Do** 让顶栏标题单行省略并可跑马灯，操作区永远可见。
- **Do** 新界面先对照第 3 节模式，缺规则先补规则。

### Don't:

- **Don't** 只按深色写界面；组件必须双主题自适配，禁止引入玻璃拟态、渐变背景或装饰性阴影。
- **Don't** 在组件里硬编码 `#4DD0E1`、`#1E1E1E`、`#F4FAFB` 等颜色；动态取色与深浅切换会把它们变成孤岛。
- **Don't** 使用 Display/Headline 字号、衬线字体或自定义展示字体。
- **Don't** 把行内动作做成整宽实心按钮；实心按钮只留给屏幕级主操作。
- **Don't** 用颜色作为危险操作的唯一信号；保留文字说明与分隔线。
- **Don't** 在菜单里用居中列表弹窗；列表选择一律锚定触发元素。
- **Don't** 在界面文案中并列双语名称（如中文名后括注英文名）；每种语言只展示本语言自然名。
- **Don't** 让菜单条目说明超过 12 字（中文）；更多信息放详情或弹窗。
- **Don't** 依赖未定义进色板的裸色值或预留常量；状态色只能取 `colorScheme` 角色（`PocketOk` 已作为 `tertiary` 接入，禁止直接引用常量）；新增状态色必须同时进入深浅两套色板。
