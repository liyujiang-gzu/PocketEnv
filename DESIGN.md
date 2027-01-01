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

<!-- impeccable:design-map -->
Name: PocketEnv
Colors: primary: primary #4DD0E1; tertiary: tertiary #66BB6A; neutral: background #000000; error: error #EF5350; primary: on-primary #001E21; primary: primary-container #004E57 (+9 more in the sidecar)
Fonts: Roboto (title-large, title-medium, title-small, body-large, body-medium, body-small, label-large, label-medium, label-small)
Spacing: screen 16dp, list-gap 8dp, card-padding 16dp, section-card-padding-y 14dp, section-top 8dp, section-bottom 2dp, key-height 48dp
Radius: card 16dp, action 8dp, key 4dp, field 9999dp, dialog 28dp, pill 9999dp
Rules:
- The One Cyan Rule. 青蓝只用于「可操作」或「已选中」信号；分区标题用中性色或 secondary 保持结构感而不暗示可点击；不做大面积青色背景或纯装饰。
- The Contrast Floor Rule. 正文与次要文字对各自承载背景不低于 4.5:1，大字（≥18sp 或 ≥14sp 加粗）不低于 3:1；非文字 UI（图标、状态点、焦点环、控件边界）对承载背景不低于 3:1；填充型 chip/徽标凭内部文字对比...
- The Theme Triplet Rule. 主题为深色/浅色/跟随系统三态，默认跟随系统；选择经本地持久化，切换即时换肤、不重建页面。
- (+6 more)
Don't:
- Don't 只按深色写界面；组件必须双主题自适配，禁止引入玻璃拟态、渐变背景或装饰性阴影。
- Don't 在组件里硬编码 `#4DD0E1`、`#1E1E1E`、`#F4FAFB` 等颜色；动态取色与深浅切换会把它们变成孤岛。
- Don't 使用 Display/Headline 字号、衬线字体或自定义展示字体。
- Don't 把行内动作做成整宽实心按钮；实心按钮只留给屏幕级主操作。
- Don't 用颜色作为危险操作的唯一信号；保留文字说明与分隔线。
- Don't 在菜单里用居中列表弹窗；列表选择一律锚定触发元素。
- Don't 在界面文案中并列双语名称（如中文名后括注英文名）；每种语言只展示本语言自然名。
- Don't 让菜单条目说明超过 12 字（中文）；更多信息放详情或弹窗。
- Don't 依赖未定义进色板的裸色值或预留常量；状态色只能取 `colorScheme` 角色（`PocketOk` 已作为 `tertiary` 接入，禁止直接引用常量）；新增状态色必须同时进入深浅两套色板。
Map: PRODUCT.md
Map: docs/RID.md
Full: .impeccable/design-full.md (read a section when you need its detail)
