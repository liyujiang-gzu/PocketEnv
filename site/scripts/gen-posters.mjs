#!/usr/bin/env node
/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the
 * Mulan PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */

/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
/**
 * PocketEnv 群宣传海报生成：3:4 明亮、1:1 暗夜，配色取自 site。
 *
 * 用法：
 *     node scripts/gen-posters.mjs
 * 产物：site/public/posters/poster-community.jpg（3:4 明亮）、site/public/posters/poster-square.jpg（1:1 暗夜）
 *
 * 依赖 @napi-rs/canvas（已在 site/package.json 的 devDependencies）。
 * 中文字体需要系统安装 Noto Sans CJK（Debian/Ubuntu: fonts-noto-cjk）。
 */
import { existsSync, writeFileSync, chmodSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createCanvas, loadImage, GlobalFonts } from '@napi-rs/canvas'

const __dirname = dirname(fileURLToPath(import.meta.url))
const SITE_ROOT = resolve(__dirname, '..')
const SHOTS = join(SITE_ROOT, 'public/screens')
const OUT = join(SITE_ROOT, 'public/posters')

const SITE = 'pocketenv.qqtheme.cn'

// 取自 site/src/styles/site.css 的浅色 / 暗夜主题
const LIGHT = { bg: '#f4fafb', text: '#161d1e', muted: '#46555a', faint: '#6c7b80', accent: '#00666e', hex: [0, 102, 110, 11] }
// 暗夜版刻意把灰阶抬高：投影到手机上看，官方深灰会糊成一团
const DARK = { bg: '#0a0b0c', text: '#f5f8fa', muted: '#c5cfd7', faint: '#9aa6b1', accent: '#4dd0e1', hex: [77, 208, 225, 9] }

const FONT_DIRS = ['/usr/share/fonts/opentype/noto', '/usr/share/fonts/noto-cjk', '/Library/Fonts', '/System/Library/Fonts']
const CJK = 'Noto Sans CJK SC'

function fontPath(name) {
  for (const d of FONT_DIRS) {
    const p = join(d, name)
    if (existsSync(p)) return p
  }
  throw new Error(`缺少 ${name}：请先安装 Noto Sans CJK（Debian/Ubuntu: fonts-noto-cjk）`)
}

/** 注册中文字体；已注册过（含结构冒烟注入的假字体）则跳过，否则找 Noto CJK 的 ttc。 */
export function ensureFonts() {
  if (GlobalFonts.families.some((f) => f.family === CJK)) return
  GlobalFonts.registerFromPath(fontPath('NotoSansCJK-Bold.ttc'), CJK)
  GlobalFonts.registerFromPath(fontPath('NotoSansCJK-Regular.ttc'), CJK)
}

function fontCss(size, bold) {
  return `${bold ? 'bold ' : ''}${size}px "${CJK}"`
}

/** 文本近似高度（PIL textbbox 高度在 canvas 下的替代，仅用于纵向居中的近似）。 */
function textHeight(ctx, size, bold) {
  ctx.font = fontCss(size, bold)
  const m = ctx.measureText('M')
  return (m.actualBoundingBoxAscent || size * 0.8) + (m.actualBoundingBoxDescent || size * 0.2)
}

function topFont(ctx, size, bold) {
  ctx.font = fontCss(size, bold)
  ctx.textBaseline = 'top'
  ctx.textAlign = 'left'
}

/** 居中绘制带字距的文本（canvas 无 letter-spacing，逐字绘制）。 */
function drawTracked(ctx, text, size, bold, cx, y, fill, tracking = 0) {
  topFont(ctx, size, bold)
  const chars = [...text]
  const widths = chars.map((ch) => ctx.measureText(ch).width)
  const total = widths.reduce((a, b) => a + b, 0) + tracking * (chars.length - 1)
  let x = cx - total / 2
  ctx.fillStyle = fill
  for (let i = 0; i < chars.length; i++) {
    ctx.fillText(chars[i], x, y)
    x += widths[i] + tracking
  }
}

/** 一行多色文本：segments 为 [[text, color], ...]，整体居中。 */
function drawSegments(ctx, segments, size, bold, cx, y, tracking = 0) {
  topFont(ctx, size, bold)
  const items = segments.map(([t, color]) => {
    const chars = [...t]
    const widths = chars.map((ch) => ctx.measureText(ch).width)
    const w = widths.reduce((a, b) => a + b, 0) + tracking * (chars.length - 1)
    return { chars, widths, w, color }
  })
  const total = items.reduce((a, b) => a + b.w, 0)
  let x = cx - total / 2
  for (const it of items) {
    ctx.fillStyle = it.color
    for (let i = 0; i < it.chars.length; i++) {
      ctx.fillText(it.chars[i], x, y)
      x += it.widths[i] + tracking
    }
  }
}

/** 右对齐绘制文本，纵向与 centerY 居中。 */
function drawRight(ctx, text, size, bold, rightX, centerY, fill) {
  ctx.font = fontCss(size, bold)
  ctx.textBaseline = 'middle'
  ctx.textAlign = 'left'
  const w = ctx.measureText(text).width
  ctx.fillStyle = fill
  ctx.fillText(text, rightX - w, centerY)
}

/** 一行「加粗标签 + 说明」，整体居中。 */
function drawLabeled(ctx, label, text, labelSize, labelBold, textSize, textBold, cx, y, labelColor, textColor, gap = 18) {
  topFont(ctx, labelSize, labelBold)
  const lw = ctx.measureText(label).width
  ctx.font = fontCss(textSize, textBold)
  const tw = ctx.measureText(text).width
  const x = cx - (lw + gap + tw) / 2
  ctx.fillStyle = labelColor
  ctx.fillText(label, x, y)
  ctx.fillStyle = textColor
  ctx.fillText(text, x + lw + gap, y)
}

/** 低对比六边形网格水印：呼应 logo 的六边形外框。 */
function hexPattern(ctx, w, h, color, alpha, r = 150, step = 2.6) {
  const dx = (r * Math.sqrt(3) * step) / 2
  const dy = (r * 1.5 * step) / 2
  ctx.save()
  ctx.strokeStyle = `rgba(${color[0]},${color[1]},${color[2]},${alpha / 255})`
  ctx.lineWidth = 2
  let row = 0
  for (let y = -r; y < h + r; y += dy, row++) {
    let x = row % 2 === 0 ? -r : -r + dx
    for (; x < w + r; x += dx * 2) {
      ctx.beginPath()
      for (let i = 0; i < 6; i++) {
        const a = (Math.PI / 180) * (60 * i - 30)
        const px = x + r * Math.cos(a)
        const py = y + r * Math.sin(a)
        if (i === 0) ctx.moveTo(px, py)
        else ctx.lineTo(px, py)
      }
      ctx.closePath()
      ctx.stroke()
    }
  }
  ctx.restore()
}

/** 手绘 logo 兜底：圆角底 + 六边形 + 代码符（SVG 渲染库在 Node 下不可用，等效 PIL 的手绘分支）。 */
export function logoManual(size, dark) {
  const c = createCanvas(size, size)
  const ctx = c.getContext('2d')
  const fill = dark ? 'rgba(244,250,251,1)' : 'rgba(0,0,0,1)'
  const ink = dark ? 'rgba(10,11,12,1)' : 'rgba(255,255,255,1)'
  const k = size / 512
  ctx.fillStyle = fill
  ctx.beginPath()
  ctx.roundRect(0, 0, size - 1, size - 1, 96 * k)
  ctx.fill()
  const p = (x, y) => [x * k, y * k]
  const hexagon = [p(256, 86), p(391.4, 162), p(391.4, 314), p(256, 390), p(120.6, 314), p(120.6, 162)]
  ctx.strokeStyle = ink
  ctx.lineWidth = Math.max(1, 28 * k)
  ctx.lineJoin = 'round'
  ctx.beginPath()
  ctx.moveTo(...hexagon[0])
  for (let i = 1; i < hexagon.length; i++) ctx.lineTo(...hexagon[i])
  ctx.closePath()
  ctx.stroke()
  ctx.fillStyle = ink
  for (const poly of [
    [p(204, 200), p(160, 256), p(204, 312), p(226, 296), p(198, 256), p(226, 216)],
    [p(308, 200), p(352, 256), p(308, 312), p(286, 296), p(314, 256), p(286, 216)],
    [p(268, 184), p(244, 296), p(264, 296), p(288, 184)],
  ]) {
    ctx.beginPath()
    ctx.moveTo(...poly[0])
    for (let i = 1; i < poly.length; i++) ctx.lineTo(...poly[i])
    ctx.closePath()
    ctx.fill()
  }
  return c
}

const logo = logoManual

/** 把截图装进手机外框：圆角屏 + 深色边框 + 柔和投影（暗色底改用青蓝辉光）。 */
async function phone(shot, width, radiusRatio = 0.105, bezelRatio = 0.022, dark = false) {
  const src = await loadImage(join(SHOTS, shot))
  const h = Math.round((width * src.height) / src.width)
  const bezel = Math.max(3, Math.round(width * bezelRatio))
  const r = Math.round(width * radiusRatio)
  const outerW = width + bezel * 2
  const outerH = h + bezel * 2
  const bodyFill = dark ? '#121518' : '#181b1e'
  const outline = dark ? 'rgba(77,208,225,0.47)' : 'rgba(127,205,214,1)'
  const pad = 70
  const c = createCanvas(outerW + pad * 2, outerH + pad * 2)
  const ctx = c.getContext('2d')

  // 柔和投影（@napi-rs/canvas 的 ctx.filter=blur 不生效，用 shadowBlur）
  ctx.save()
  ctx.shadowColor = dark ? 'rgba(77,208,225,0.12)' : 'rgba(22,29,30,0.24)'
  ctx.shadowBlur = dark ? 34 : 26
  ctx.shadowOffsetY = 10
  ctx.fillStyle = bodyFill
  ctx.beginPath()
  ctx.roundRect(pad, pad, outerW, outerH, r + bezel)
  ctx.fill()
  ctx.restore()

  // 机身 + 描边
  ctx.fillStyle = bodyFill
  ctx.beginPath()
  ctx.roundRect(pad, pad, outerW, outerH, r + bezel)
  ctx.fill()
  ctx.strokeStyle = outline
  ctx.lineWidth = 1.5
  ctx.beginPath()
  ctx.roundRect(pad, pad, outerW, outerH, r + bezel)
  ctx.stroke()

  // 屏幕（圆角裁剪 + 贴图）
  ctx.save()
  ctx.beginPath()
  ctx.roundRect(pad + bezel, pad + bezel, width, h, r)
  ctx.clip()
  ctx.drawImage(src, pad + bezel, pad + bezel, width, h)
  ctx.restore()
  return c
}

/** 群公告 / 公众号长图（明亮）：三机并列，主打项目工作台与 人工审查台。 */
export async function poster34() {
  const c = LIGHT
  const W = 1440
  const H = 1920
  const im = createCanvas(W, H)
  const ctx = im.getContext('2d')
  ctx.fillStyle = c.bg
  ctx.fillRect(0, 0, W, H)
  hexPattern(ctx, W, H, c.hex.slice(0, 3), c.hex[3])

  // logo 与右侧两行字标整体居中对齐
  const nameSize = 52
  const subSize = 28
  const top = 96
  const bottom = 160 + textHeight(ctx, subSize, false)
  const rowCenter = (top + bottom) / 2
  ctx.drawImage(logo(96), 108, Math.round(rowCenter - 48))
  topFont(ctx, nameSize, true)
  ctx.fillStyle = c.text
  ctx.fillText('PocketEnv', 228, 96)
  topFont(ctx, subSize, false)
  ctx.fillStyle = c.faint
  ctx.fillText('口袋环境', 230, 160)
  drawRight(ctx, '免费 · 开源', 34, true, W - 108, rowCenter, c.accent)

  drawTracked(ctx, '在手机上真干活', 40, true, W / 2, 312, c.accent, 12)

  drawSegments(
    ctx,
    [['项目工作台', c.text], ['+', c.text], ['人工审查台', c.accent]],
    100,
    true,
    W / 2,
    430,
  )

  // 三张并列：项目工作台、人工审查台、编辑器
  const shotW = 320
  const gap = 16
  const bezel = Math.max(3, Math.round(shotW * 0.022))
  const visible = shotW + bezel * 2
  const step = visible + gap
  const firstX = Math.round((W - (visible * 3 + gap * 2)) / 2) - 70
  const shots = ['2a.jpg', '2b.jpg', '2c.jpg']
  for (let i = 0; i < shots.length; i++) {
    ctx.drawImage(await phone(shots[i], shotW), firstX + i * step, 600)
  }

  // 副文案落在两块功能上，而不是再讲一遍 Ubuntu
  drawLabeled(ctx, '项目管理', '新建 / 克隆 / 运行 / 生成发布包 / 起编程智能体', 34, true, 30, false, W / 2, 1508, c.text, c.muted)
  drawLabeled(ctx, '人工审查', '逐 hunk 标已审 · 只看未审 · 高风险先看', 34, true, 30, false, W / 2, 1572, c.text, c.muted)
  drawTracked(ctx, '审查基线看累计改动 · 结构化 diff 折叠跳转', 30, false, W / 2, 1636, c.muted, 1)
  drawTracked(ctx, '安卓手机跑完整 Ubuntu 24.04 · 免 root · 免 Termux', 26, false, W / 2, 1720, c.faint, 1)
  drawTracked(ctx, SITE, 26, false, W / 2, 1790, c.muted, 1)

  writeFile(OUT, 'poster-community.jpg', await im.encode('jpeg', 92))
  console.log('poster-community.jpg', `${W}x${H}`)
}

/** 群聊缩略图 / 朋友圈九宫格（暗夜）：完整的智能体开发环境，右侧智能体管理页。 */
export async function poster11() {
  const c = DARK
  const W = 1080
  const H = 1080
  const im = createCanvas(W, H)
  const ctx = im.getContext('2d')
  ctx.fillStyle = c.bg
  ctx.fillRect(0, 0, W, H)
  hexPattern(ctx, W, H, c.hex.slice(0, 3), c.hex[3])

  const shot = await phone('3.jpg', 320, 0.105, 0.022, true)
  // 让手机可见右缘距右边 80dp，给左侧清单让出宽度
  const shotX = W - 80 - (shot.width - 70)
  ctx.drawImage(shot, shotX, 115)

  // logo 与右侧两行字标整体居中对齐
  const nameSize = 34
  const subSize = 22
  const top = 62
  const bottom = 104 + textHeight(ctx, subSize, false)
  const rowCenter = (top + bottom) / 2
  ctx.drawImage(logo(64, true), 72, Math.round(rowCenter - 32))
  topFont(ctx, nameSize, true)
  ctx.fillStyle = c.text
  ctx.fillText('PocketEnv', 158, 62)
  topFont(ctx, subSize, false)
  ctx.fillStyle = c.muted
  ctx.fillText('口袋环境', 160, 104)
  drawRight(ctx, '免费 · 开源', 28, true, W - 72, rowCenter, c.accent)

  topFont(ctx, 22, true)
  ctx.fillStyle = c.accent
  ctx.fillText('在手机上真干活', 72, 158)

  const f = 72
  topFont(ctx, f, true)
  ctx.fillStyle = c.text
  ctx.fillText('智能体', 72, 190)
  ctx.fillStyle = c.accent
  ctx.fillText('编程环境', 72 + 3 * f, 190)

  topFont(ctx, 19, false)
  ctx.fillStyle = c.muted
  ctx.fillText('完整的 Ubuntu 24.04 · 免 root · 免 Termux · 约 3 MB', 72, 302)

  // 小字清单：编程智能体 / 运行时 / 数据库 / 客户端开发 / 中间件 / 技能包 / 连接器
  const rows = [
    ['编程智能体', 'OpenCode · Claude Code · Codex · CodeBuddy 等 9 个'],
    ['技能包', 'superpowers-zh · brooks-lint · impeccable · jscpd'],
    ['MCP 连接器', 'Gen Image · Sculta 3D · Playwright'],
    ['语言运行时', 'Node.js · Python · OpenJDK · Go · Rust · PHP · C/C++'],
    ['数据库', 'MySQL · PostgreSQL · Redis'],
    ['构建工具链', 'Android SDK · NDK · Gradle · Maven · GNU Make'],
    ['其他', 'Gitea · NGINX · RustFS · OpenSearch'],
    ['项目开发流程', '已验证 Android(Kotlin)、Vue3(TS)，更多的陆续到来'],
  ]
  const labelSize = 18
  topFont(ctx, labelSize, true)
  const col = Math.max(...rows.map(([l]) => ctx.measureText(l).width)) + 14
  const textRight = shotX + 70 - 16
  let valueSize = 16
  while (valueSize > 14) {
    ctx.font = fontCss(valueSize, false)
    if (rows.every(([, v]) => 72 + col + ctx.measureText(v).width <= textRight)) break
    valueSize -= 1
  }
  topFont(ctx, labelSize, true)
  let y = 368
  for (const [label, value] of rows) {
    ctx.fillStyle = c.text
    ctx.fillText(label, 72, y)
    ctx.font = fontCss(valueSize, false)
    ctx.fillStyle = c.muted
    ctx.fillText(value, 72 + col, y + 2)
    y += 52
  }

  topFont(ctx, 19, false)
  ctx.fillStyle = c.muted
  ctx.fillText('设置页按需安装 · 数据与代码都在本机', 72, 790)
  drawTracked(ctx, SITE, 22, false, W / 2, 966, c.muted, 1)

  writeFile(OUT, 'poster-square.jpg', await im.encode('jpeg', 92))
  console.log('poster-square.jpg', `${W}x${H}`)
}

function writeFile(dir, name, buf) {
  const p = join(dir, name)
  writeFileSync(p, buf)
  chmodSync(p, 0o644)
}

async function main() {
  ensureFonts()
  await poster34()
  await poster11()
}

// 仅作为 CLI 执行时运行（模块可导入供结构冒烟测试）
const isMain = process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)
if (isMain) {
  await main()
}
